package com.hrk.myfinance.data.repository

import androidx.room.withTransaction
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.dto.AttachmentDto
import com.hrk.myfinance.data.remote.dto.InvestmentCreateRequest
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.data.remote.dto.TransactionCreateRequest
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException

sealed class SyncBatchOutcome {
    data object AllDone : SyncBatchOutcome()
    data object RetryLater : SyncBatchOutcome()
    data object BlockedNeedsAuth : SyncBatchOutcome()
}

class SyncRepository(
    private val db: AppDatabase,
    private val api: FinanceApiService,
    private val moshi: Moshi,
    private val portfolioRepository: PortfolioRepository? = null,
    private val receiptRepository: ReceiptRepository? = null,
) {
    private val queueDao = db.syncQueueDao()
    private val txnDao = db.transactionDao()
    private val payloadAdapter = moshi.adapter(QueuedTransactionPayload::class.java)
    private val investmentPayloadAdapter = moshi.adapter(InvestmentCreateRequest::class.java)
    private val attachmentListAdapter = moshi.adapter<List<AttachmentDto>>(
        Types.newParameterizedType(List::class.java, AttachmentDto::class.java),
    )

    fun observeQueue(): Flow<List<SyncQueueEntity>> = queueDao.observeAll()
    fun observeActiveCount(): Flow<Int> = queueDao.observeActiveCount()

    suspend fun retryItem(id: Long) {
        val item = queueDao.getById(id) ?: return
        queueDao.resetToPending(id)
        txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.PENDING, null)
    }

    suspend fun retryAllFailed() {
        val items = queueDao.getPendingFifo() // also reset non-pending retryables
        queueDao.resetAllRetryableToPending()
        items.forEach { txnDao.updateSyncStateByClientUuid(it.clientUuid, SyncStatus.PENDING, null) }
    }

    suspend fun discardItem(id: Long) {
        val item = queueDao.getById(id) ?: return
        if (item.operationType == SyncOpType.UPLOAD_BHAVCOPY) {
            val payload = runCatching { payloadAdapter.fromJson(item.payloadJson) }.getOrNull()
            payload?.localBhavcopyPath?.let { path -> runCatching { File(path).delete() } }
        }
        queueDao.deleteById(id)
        if (item.operationType != SyncOpType.UPLOAD_RECEIPT && item.operationType != SyncOpType.UPLOAD_BHAVCOPY) {
            txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.FAILED, "Discarded from sync queue")
        }
    }

    /**
     * Drain SyncQueue strictly FIFO (ORDER BY id ASC).
     * Each item targets its own SyncQueueEntity.targetDb via @Header("X-Database-Name").
     */
    suspend fun processQueueFifo(): SyncBatchOutcome {
        val pending = queueDao.getPendingFifo()
        if (pending.isEmpty()) return SyncBatchOutcome.AllDone

        var shouldRetry = false
        val syncedDbs = linkedSetOf<String>()
        for (item in pending) {
            queueDao.updateStatus(item.id, SyncStatus.SYNCING, item.retryCount, null, null)
            txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.SYNCING, null)

            val result = processSingleItem(item)
            when (result) {
                ItemResult.Success -> {
                    queueDao.deleteById(item.id)
                    syncedDbs.add(item.targetDb)
                }
                is ItemResult.AuthRequired -> {
                    queueDao.updateStatus(
                        id = item.id,
                        status = SyncStatus.NEEDS_AUTH,
                        retryCount = item.retryCount,
                        lastError = result.message,
                        httpStatus = result.httpCode,
                    )
                    txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.NEEDS_AUTH, result.message)
                    return SyncBatchOutcome.BlockedNeedsAuth
                }
                is ItemResult.NeedsVerify -> {
                    queueDao.updateStatus(
                        id = item.id,
                        status = SyncStatus.NEEDS_VERIFY,
                        retryCount = item.retryCount + 1,
                        lastError = result.message,
                        httpStatus = null,
                    )
                    txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.NEEDS_VERIFY, result.message)
                }
                is ItemResult.PermanentFailure -> {
                    queueDao.updateStatus(
                        id = item.id,
                        status = SyncStatus.FAILED,
                        retryCount = item.retryCount + 1,
                        lastError = result.message,
                        httpStatus = result.httpCode,
                    )
                    txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.FAILED, result.message)
                }
                ItemResult.Deferred -> {
                    // Parent transaction is still unsynced/blocked; leave UPLOAD_RECEIPT PENDING without burning retries.
                    queueDao.updateStatus(
                        id = item.id,
                        status = SyncStatus.PENDING,
                        retryCount = item.retryCount,
                        lastError = null,
                        httpStatus = null,
                    )
                }
                is ItemResult.TransientFailure -> {
                    queueDao.updateStatus(
                        id = item.id,
                        status = SyncStatus.PENDING,
                        retryCount = item.retryCount + 1,
                        lastError = result.message,
                        httpStatus = result.httpCode,
                    )
                    txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.PENDING, result.message)
                    shouldRetry = true
                    // Preserve strict FIFO ordering: stop processing later items until this head item succeeds.
                    break
                }
            }
        }

        syncedDbs.forEach { dbName ->
            runCatching {
                val accRes = api.getAccounts(dbName)
                if (accRes.isSuccessful) {
                    val freshAccounts = accRes.body().orEmpty().map { dto ->
                        com.hrk.myfinance.data.local.entity.AccountEntity(
                            dbName = dbName,
                            id = dto.id,
                            name = dto.name,
                            type = dto.type,
                            balance = dto.balance,
                            currencyId = dto.currencyId,
                            currencyCode = dto.currencyCode ?: "INR",
                            currencySymbol = dto.currencySymbol ?: "₹",
                            exchangeRate = dto.exchangeRate ?: 1.0,
                            description = dto.description.orEmpty(),
                            member = dto.member.orEmpty(),
                            openingBalance = dto.openingBalance ?: 0.0,
                            openingDate = dto.openingDate,
                            hideInSidebar = dto.hideInSidebar == true,
                            excludeFromNetWorth = dto.excludeFromNetWorth == true,
                            isClosed = dto.isClosed == true,
                        )
                    }
                    db.accountDao().replaceForDb(dbName, freshAccounts)
                }
            }
        }

        return if (shouldRetry) SyncBatchOutcome.RetryLater else SyncBatchOutcome.AllDone
    }

    private sealed class ItemResult {
        data object Success : ItemResult()
        data object Deferred : ItemResult()
        data class TransientFailure(val message: String, val httpCode: Int? = null) : ItemResult()
        data class PermanentFailure(val message: String, val httpCode: Int? = null) : ItemResult()
        data class AuthRequired(val message: String, val httpCode: Int) : ItemResult()
        data class NeedsVerify(val message: String) : ItemResult()
    }

    private suspend fun processSingleItem(item: SyncQueueEntity): ItemResult {
        val isNonIdempotentCreate = item.operationType == SyncOpType.CREATE_SINGLE ||
            item.operationType == SyncOpType.CREATE_SPLIT_GROUP ||
            item.operationType == SyncOpType.CREATE_INVESTMENT ||
            item.operationType == SyncOpType.UPLOAD_BHAVCOPY

        if (item.operationType == SyncOpType.CREATE_INVESTMENT) {
            val invReq = investmentPayloadAdapter.fromJson(item.payloadJson)
                ?: return ItemResult.PermanentFailure("Corrupt investment queue payload")
            return try {
                val res = api.createInvestment(item.targetDb, invReq)
                if (!res.isSuccessful) {
                    classifyHttpError(res.code(), res.errorBody()?.string())
                } else {
                    txnDao.deleteByClientUuid(item.clientUuid)
                    portfolioRepository?.refreshPortfolio(item.targetDb)
                    ItemResult.Success
                }
            } catch (ste: SocketTimeoutException) {
                ItemResult.NeedsVerify(
                    "Request timed out after send (${ste.message ?: "SocketTimeoutException"}). Verify on server before retrying to prevent duplicates.",
                )
            } catch (ioe: IOException) {
                ItemResult.TransientFailure("Network error: ${ioe.message ?: ioe.javaClass.simpleName}")
            } catch (t: Throwable) {
                ItemResult.PermanentFailure("Unexpected error: ${t.message ?: t.javaClass.simpleName}")
            }
        }

        val payload = payloadAdapter.fromJson(item.payloadJson)
            ?: return ItemResult.PermanentFailure("Corrupt queue payload")

        return try {
            when (item.operationType) {
                SyncOpType.CREATE_SINGLE -> syncCreateSingle(item, payload)
                SyncOpType.UPDATE_SINGLE -> syncUpdateSingle(item, payload)
                SyncOpType.DELETE_SINGLE -> syncDeleteSingle(item, payload)
                SyncOpType.CREATE_SPLIT_GROUP,
                SyncOpType.UPDATE_SPLIT_GROUP -> syncSplitGroup(item, payload)
                SyncOpType.DELETE_SPLIT_GROUP -> syncDeleteSplitGroup(item, payload)
                SyncOpType.UPLOAD_RECEIPT -> syncUploadReceipt(item, payload)
                SyncOpType.UPLOAD_BHAVCOPY -> syncUploadBhavcopy(item, payload)
                else -> ItemResult.PermanentFailure("Unknown operation: ${item.operationType}")
            }
        } catch (ste: SocketTimeoutException) {
            if (isNonIdempotentCreate) {
                ItemResult.NeedsVerify(
                    "Request timed out after send (${ste.message ?: "SocketTimeoutException"}). Verify on server before retrying to prevent duplicates.",
                )
            } else {
                ItemResult.TransientFailure("Timeout: ${ste.message ?: "SocketTimeoutException"}")
            }
        } catch (ioe: IOException) {
            ItemResult.TransientFailure("Network error: ${ioe.message ?: ioe.javaClass.simpleName}")
        } catch (t: Throwable) {
            ItemResult.PermanentFailure("Unexpected error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private suspend fun syncCreateSingle(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        val req = TransactionCreateRequest(
            accountId = payload.accountId,
            date = payload.date,
            payee = payload.payee,
            category = if (payload.isTransfer && !payload.targetAccountName.isNullOrBlank()) {
                "[${payload.targetAccountName.trim()}]"
            } else {
                payload.category
            },
            tag = payload.tag,
            memo = payload.memo,
            parentMemo = payload.parentMemo,
            amount = payload.amount,
        )
        val res = api.createTransaction(item.targetDb, req)
        if (!res.isSuccessful) {
            return classifyHttpError(res.code(), res.errorBody()?.string())
        }
        val createdId = res.body()?.id

        if (payload.isTransfer && payload.targetAccountId != null) {
            val partnerReq = TransactionCreateRequest(
                accountId = payload.targetAccountId,
                date = payload.date,
                payee = payload.payee,
                category = "[${payload.accountName.trim()}]",
                tag = payload.tag,
                memo = payload.memo,
                parentMemo = payload.parentMemo,
                amount = -payload.amount,
            )
            val partnerRes = api.createTransaction(item.targetDb, partnerReq)
            if (!partnerRes.isSuccessful) {
                // Roll back the first leg so transfers never orphan a single leg.
                if (createdId != null) {
                    runCatching { api.deleteTransaction(item.targetDb, createdId) }
                }
                return classifyHttpError(partnerRes.code(), partnerRes.errorBody()?.string())
            }
        }

        db.withTransaction {
            val localRows = txnDao.getByClientUuid(item.clientUuid)
            localRows.forEach { row ->
                if (row.syncStatus != SyncStatus.SYNCED) {
                    db.accountDao().adjustBalance(item.targetDb, row.accountId, row.amount)
                }
            }
            val updated = localRows.map {
                it.copy(
                    serverId = if (it.accountId == payload.accountId) (createdId ?: it.serverId) else it.serverId,
                    syncStatus = SyncStatus.SYNCED,
                    syncError = null,
                    localUpdatedAt = System.currentTimeMillis(),
                )
            }
            if (updated.isNotEmpty()) txnDao.upsertAll(updated)
        }
        return ItemResult.Success
    }

    private suspend fun syncUpdateSingle(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        val serverId = payload.serverId
            ?: return ItemResult.PermanentFailure("Missing serverId for UPDATE_SINGLE")

        val req = TransactionCreateRequest(
            accountId = payload.accountId,
            date = payload.date,
            payee = payload.payee,
            category = payload.category,
            tag = payload.tag,
            memo = payload.memo,
            parentMemo = payload.parentMemo,
            amount = payload.amount,
        )
        val res = api.updateTransaction(item.targetDb, serverId, req)
        if (!res.isSuccessful) {
            return classifyHttpError(res.code(), res.errorBody()?.string())
        }
        txnDao.updateSyncStateByClientUuid(item.clientUuid, SyncStatus.SYNCED, null)
        return ItemResult.Success
    }

    private suspend fun syncDeleteSingle(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        val serverId = payload.serverId
        if (serverId != null) {
            val res = api.deleteTransaction(item.targetDb, serverId)
            if (!res.isSuccessful && res.code() != 404) {
                return classifyHttpError(res.code(), res.errorBody()?.string())
            }
        }
        txnDao.deleteByClientUuid(item.clientUuid)
        return ItemResult.Success
    }

    private suspend fun syncSplitGroup(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        val createdServerIds = mutableListOf<Long>()
        val lineIdMap = mutableMapOf<String, Long>()

        for (line in payload.splitLines) {
            val formattedMemo = if (!payload.splitGroupCode.isNullOrBlank()) {
                val clean = com.hrk.myfinance.domain.SplitMath.cleanMemo(line.memo)
                if (clean.isNotEmpty()) "[${payload.splitGroupCode}] $clean" else "[${payload.splitGroupCode}]"
            } else {
                line.memo
            }
            val req = TransactionCreateRequest(
                accountId = payload.accountId,
                date = payload.date,
                payee = payload.payee,
                category = if (line.isTransfer && !line.targetAccountName.isNullOrBlank()) {
                    "[${line.targetAccountName.trim()}]"
                } else {
                    line.category
                },
                tag = line.tag.ifBlank { payload.tag },
                memo = formattedMemo,
                parentMemo = payload.parentMemo,
                amount = line.amount,
            )

            if (line.serverId != null) {
                val res = api.updateTransaction(item.targetDb, line.serverId, req)
                if (!res.isSuccessful) {
                    rollbackCreatedLines(item.targetDb, createdServerIds)
                    return classifyHttpError(res.code(), res.errorBody()?.string())
                }
                lineIdMap[line.localId] = line.serverId
            } else {
                val res = api.createTransaction(item.targetDb, req)
                if (!res.isSuccessful) {
                    rollbackCreatedLines(item.targetDb, createdServerIds)
                    return classifyHttpError(res.code(), res.errorBody()?.string())
                }
                val newId = res.body()?.id
                if (newId != null) {
                    createdServerIds.add(newId)
                    lineIdMap[line.localId] = newId
                }
            }

            if (line.isTransfer && line.targetAccountId != null) {
                val partnerReq = TransactionCreateRequest(
                    accountId = line.targetAccountId,
                    date = payload.date,
                    payee = payload.payee,
                    category = "[${payload.accountName.trim()}]",
                    tag = line.tag.ifBlank { payload.tag },
                    memo = line.memo,
                    parentMemo = payload.parentMemo,
                    amount = -line.amount,
                )
                val partnerRes = api.createTransaction(item.targetDb, partnerReq)
                if (!partnerRes.isSuccessful) {
                    rollbackCreatedLines(item.targetDb, createdServerIds)
                    return classifyHttpError(partnerRes.code(), partnerRes.errorBody()?.string())
                }
                partnerRes.body()?.id?.let { createdServerIds.add(it) }
            }
        }

        for (removedId in payload.removedServerIds) {
            val delRes = api.deleteTransaction(item.targetDb, removedId)
            if (!delRes.isSuccessful && delRes.code() != 404) {
                return classifyHttpError(delRes.code(), delRes.errorBody()?.string())
            }
        }

        db.withTransaction {
            val existingRows = txnDao.getByClientUuid(item.clientUuid)
            val updated = existingRows.map { row ->
                row.copy(
                    serverId = lineIdMap[row.localId] ?: row.serverId,
                    syncStatus = SyncStatus.SYNCED,
                    syncError = null,
                    localUpdatedAt = System.currentTimeMillis(),
                )
            }
            if (updated.isNotEmpty()) txnDao.upsertAll(updated)
        }
        return ItemResult.Success
    }

    private suspend fun syncDeleteSplitGroup(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        for (sid in payload.removedServerIds) {
            val res = api.deleteTransaction(item.targetDb, sid)
            if (!res.isSuccessful && res.code() != 404) {
                return classifyHttpError(res.code(), res.errorBody()?.string())
            }
        }
        txnDao.deleteByClientUuid(item.clientUuid)
        return ItemResult.Success
    }

    private suspend fun syncUploadReceipt(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        val localPath = payload.localReceiptPath
            ?: return ItemResult.PermanentFailure("Missing localReceiptPath")
        val file = File(localPath)
        if (!file.exists() || file.length() <= 0L) {
            if (file.exists()) file.delete()
            return ItemResult.PermanentFailure("Staged receipt file missing or empty (0 bytes): ${file.name}")
        }

        val targetRows = if (!item.splitGroupCode.isNullOrBlank()) {
            txnDao.getSplitGroupRows(item.targetDb, item.accountId, item.splitGroupCode)
        } else {
            listOfNotNull(payload.localTransactionId?.let { txnDao.getByLocalId(it) })
        }
        if (targetRows.isEmpty()) {
            return ItemResult.PermanentFailure("Parent transaction not found for receipt upload")
        }

        val blocked = targetRows.any {
            it.serverId == null ||
                it.syncStatus == SyncStatus.FAILED ||
                it.syncStatus == SyncStatus.NEEDS_VERIFY ||
                it.syncStatus == SyncStatus.NEEDS_AUTH
        }
        if (blocked) {
            return ItemResult.Deferred
        }

        val serverIds = targetRows.mapNotNull { it.serverId }.distinct()
        val mime = payload.receiptMimeType ?: "application/octet-stream"
        val origName = payload.receiptOriginalName ?: file.name
        val reqBody = file.asRequestBody(mime.toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("document", origName, reqBody)

        val res = if (serverIds.size > 1) {
            val idsBody = serverIds.joinToString(",").toRequestBody("text/plain".toMediaTypeOrNull())
            api.attachFileBatch(item.targetDb, idsBody, part)
        } else {
            api.attachFile(item.targetDb, serverIds.first(), part)
        }

        if (!res.isSuccessful) {
            return classifyHttpError(res.code(), res.errorBody()?.string())
        }

        val serverFile = res.body()?.file
        serverFile?.filename?.takeIf { it.isNotBlank() }?.let { srvName ->
            receiptRepository?.clearStoredEtag(item.targetDb, srvName)
        }
        receiptRepository?.clearStoredEtag(item.targetDb, file.name)
        db.withTransaction {
            val freshRows = if (!item.splitGroupCode.isNullOrBlank()) {
                txnDao.getSplitGroupRows(item.targetDb, item.accountId, item.splitGroupCode)
            } else {
                listOfNotNull(payload.localTransactionId?.let { txnDao.getByLocalId(it) })
            }
            val updated = freshRows.map { row ->
                val list = runCatching { attachmentListAdapter.fromJson(row.attachmentsJson).orEmpty() }.getOrDefault(emptyList())
                val reconciled = list.map { att ->
                    if (att.clientUuid == item.clientUuid || att.localPath == localPath) {
                        att.copy(
                            filename = serverFile?.filename ?: att.filename,
                            path = serverFile?.path ?: att.path,
                            uploadedAt = serverFile?.uploadedAt ?: att.uploadedAt,
                            pendingUpload = false,
                        )
                    } else {
                        att
                    }
                }
                row.copy(attachmentsJson = attachmentListAdapter.toJson(reconciled))
            }
            if (updated.isNotEmpty()) txnDao.upsertAll(updated)
        }
        return ItemResult.Success
    }

    private suspend fun syncUploadBhavcopy(
        item: SyncQueueEntity,
        payload: QueuedTransactionPayload,
    ): ItemResult {
        val localPath = payload.localBhavcopyPath
            ?: return ItemResult.PermanentFailure("Missing localBhavcopyPath")
        val file = File(localPath)
        if (!file.exists()) {
            return ItemResult.PermanentFailure("Staged bhavcopy file missing: ${file.name}")
        }

        val mime = payload.bhavcopyMimeType ?: "text/csv"
        val origName = payload.bhavcopyFileName ?: file.name
        val reqBody = file.asRequestBody(mime.toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("file", origName, reqBody)

        val res = api.uploadBhavcopy(item.targetDb, part)
        if (!res.isSuccessful) {
            return classifyHttpError(res.code(), res.errorBody()?.string())
        }
        val body = res.body()
        if (body?.success != true) {
            return ItemResult.PermanentFailure(body?.message ?: body?.error ?: "Bhavcopy upload rejected by server")
        }

        runCatching { portfolioRepository?.refreshPortfolio(item.targetDb) }
        runCatching { file.delete() }
        return ItemResult.Success
    }

    private suspend fun rollbackCreatedLines(targetDb: String, createdIds: List<Long>) {
        for (id in createdIds) {
            runCatching { api.deleteTransaction(targetDb, id) }
        }
    }

    private fun classifyHttpError(code: Int, rawBody: String?): ItemResult {
        val msg = "HTTP $code${rawBody?.take(180)?.let { ": $it" }.orEmpty()}"
        return when {
            code == 401 || code == 403 -> ItemResult.AuthRequired(msg, code)
            code in 400..499 -> ItemResult.PermanentFailure(msg, code)
            else -> ItemResult.TransientFailure(msg, code)
        }
    }
}
