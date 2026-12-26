package com.hrk.myfinance.data.repository

import android.content.Context
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.preferences.SettingsDataStore
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.dto.InvestmentHistoryDto
import com.hrk.myfinance.domain.HoldingTransactionItem
import com.hrk.myfinance.domain.PortfolioCalculator
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class PortfolioRepository(
    private val db: AppDatabase,
    private val api: FinanceApiService,
    private val settings: SettingsDataStore,
    private val context: Context? = null,
    private val moshi: Moshi? = null,
) {
    private val portfolioDao = db.portfolioDao()
    private val memoryHistoryCache = ConcurrentHashMap<String, List<InvestmentHistoryDto>>()
    private val historyAdapter by lazy {
        moshi?.adapter<List<InvestmentHistoryDto>>(
            Types.newParameterizedType(List::class.java, InvestmentHistoryDto::class.java),
        )
    }

    fun observeHoldings(dbName: String): Flow<List<PortfolioHoldingEntity>> =
        portfolioDao.observeHoldings(dbName)

    fun observeIndices(dbName: String): Flow<List<MarketIndexEntity>> =
        portfolioDao.observeIndices(dbName)

    fun observeLastSyncAt(dbName: String): Flow<Long?> =
        settings.observePortfolioSyncAt(dbName)

    fun observePortfolioXirr(dbName: String): Flow<Double?> =
        settings.observePortfolioXirr(dbName)

    suspend fun refreshPortfolio(dbName: String): Result<Unit> = runCatching {
        val consolidatedRes = api.getConsolidatedPortfolio(dbName)
        if (!consolidatedRes.isSuccessful) error("Portfolio HTTP ${consolidatedRes.code()}")
        val body = consolidatedRes.body() ?: error("Empty portfolio response")

        val livePrices = runCatching {
            val lp = api.getLivePrices(dbName)
            if (lp.isSuccessful) lp.body().orEmpty() else emptyMap()
        }.getOrDefault(emptyMap())

        val now = System.currentTimeMillis()
        val entities = body.holdings.map { h ->
            val symKey = (h.symbol ?: h.security).trim()
            val live = livePrices[symKey]
            val cmp = live?.currentPrice?.takeIf { it > 0.0 } ?: h.cmp
            val prevClose = live?.previousClose?.takeIf { it > 0.0 } ?: h.prevClose
            val mktVal = if (h.shares > 0.0 && cmp > 0.0) {
                BigDecimal.valueOf(h.shares)
                    .multiply(BigDecimal.valueOf(cmp))
                    .setScale(2, RoundingMode.HALF_UP)
                    .toDouble()
            } else {
                h.marketValue
            }
            var yieldPct = live?.dividendYieldPct ?: h.dividendYield ?: 0.0
            if (yieldPct > 20.0) yieldPct /= 100.0

            PortfolioHoldingEntity(
                dbName = dbName,
                symbol = symKey.ifBlank { h.security },
                accountId = h.accountId,
                accountName = h.accountName,
                accountType = h.accountType,
                member = h.member.orEmpty(),
                security = h.security,
                shortName = h.shortName.orEmpty(),
                classification = h.classification ?: "Other Investments",
                shares = h.shares,
                avgPrice = h.avgCost,
                totalCost = h.totalCost,
                cmp = cmp,
                prevClose = prevClose,
                marketValue = mktVal,
                xirr = h.xirr,
                cagr = h.cagr,
                dividendYield = yieldPct,
                updatedAt = now,
            )
        }
        portfolioDao.replaceHoldings(dbName, entities)
        settings.setPortfolioSyncMeta(dbName, now, body.portfolioXirr)

        runCatching {
            val idxRes = api.getMarketIndices(dbName)
            if (idxRes.isSuccessful) {
                val idxBody = idxRes.body()
                val idxList = listOfNotNull(
                    idxBody?.nifty?.let { MarketIndexEntity(dbName, "NIFTY 50", it.value, if (it.stalePrevClose == true) null else it.change, it.prevClose, now) },
                    idxBody?.sensex?.let { MarketIndexEntity(dbName, "SENSEX", it.value, if (it.stalePrevClose == true) null else it.change, it.prevClose, now) },
                    idxBody?.midcap?.let { MarketIndexEntity(dbName, "NIFTY MIDCAP 100", it.value, if (it.stalePrevClose == true) null else it.change, it.prevClose, now) },
                    idxBody?.smallcap?.let { MarketIndexEntity(dbName, "NIFTY SMALLCAP 100", it.value, if (it.stalePrevClose == true) null else it.change, it.prevClose, now) },
                )
                portfolioDao.replaceIndices(dbName, idxList)
            }
        }
    }

    suspend fun triggerLivePriceRefresh(dbName: String): Result<Unit> = runCatching {
        coroutineScope {
            val yahoo = async { runCatching { api.refreshYahooPrices(dbName) } }
            val amfi = async { runCatching { api.refreshAmfiPrices(dbName) } }
            yahoo.await()
            amfi.await()
        }
        refreshPortfolio(dbName).getOrThrow()
    }

    /** Refreshes NSE equity prices via finance-api's POST /market-prices/sync-screener (services.nse_mcp_client + active X-Database-Name). */
    suspend fun refreshEquityNseMcp(dbName: String): Result<Unit> = runCatching {
        val syncRes = api.syncScreenerNseMcp(dbName)
        if (!syncRes.isSuccessful) error("NSE Live MCP HTTP ${syncRes.code()}")
        refreshPortfolio(dbName).getOrThrow()
    }

    suspend fun getSecurityHistory(
        dbName: String,
        security: String,
        accountId: Long?,
        isOnline: Boolean,
    ): List<HoldingTransactionItem> = withContext(Dispatchers.IO) {
        val cacheKey = "${dbName}|${security.trim().lowercase()}|${accountId ?: "all"}"
        val dtos: List<InvestmentHistoryDto> = if (isOnline) {
            val remote = runCatching {
                val res = api.getSecurityHistory(dbName, security.trim(), accountId)
                if (res.isSuccessful) res.body() else null
            }.getOrNull()
            if (remote != null) {
                memoryHistoryCache[cacheKey] = remote
                writeHistoryCache(dbName, cacheKey, remote)
                remote
            } else {
                memoryHistoryCache[cacheKey] ?: readHistoryCache(dbName, cacheKey).orEmpty()
            }
        } else {
            memoryHistoryCache[cacheKey] ?: readHistoryCache(dbName, cacheKey).orEmpty()
        }

        dtos.map { dto ->
            val resolvedPrice = if (dto.price > 0.0) {
                dto.price
            } else if (dto.shares > 0.0 && dto.amount != 0.0) {
                BigDecimal.valueOf(kotlin.math.abs(dto.amount))
                    .divide(BigDecimal.valueOf(dto.shares), 2, RoundingMode.HALF_UP)
                    .toDouble()
            } else {
                kotlin.math.abs(dto.amount)
            }
            val parts = dto.date.trim().split("-")
            val formattedDate = if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dto.date
            HoldingTransactionItem(
                id = "inv_${dto.id}",
                isoDate = dto.date,
                formattedDate = formattedDate,
                action = dto.action.ifBlank { if (dto.amount > 0) "Sell" else "Buy" },
                qtyText = if (dto.shares > 0.0) PortfolioCalculator.formatQuantity(dto.shares) else "—",
                priceText = PortfolioCalculator.formatIndianInr(resolvedPrice, withDecimals = true),
            )
        }
    }

    suspend fun getAccountInvestments(
        dbName: String,
        accountId: Long,
        isOnline: Boolean,
    ): Result<List<InvestmentHistoryDto>> = withContext(Dispatchers.IO) {
        val cacheKey = "${dbName}|acc_investments|$accountId"
        if (isOnline) {
            val res = runCatching { api.getAccountInvestments(dbName, accountId) }
            val body = res.getOrNull()?.takeIf { it.isSuccessful }?.body()
            if (body != null) {
                memoryHistoryCache[cacheKey] = body
                writeHistoryCache(dbName, cacheKey, body)
                return@withContext Result.success(body)
            }
            val cached = memoryHistoryCache[cacheKey] ?: readHistoryCache(dbName, cacheKey)
            if (cached != null) return@withContext Result.success(cached)
            val err = res.exceptionOrNull() ?: IllegalStateException("Investments HTTP ${res.getOrNull()?.code()}")
            Result.failure(err)
        } else {
            val cached = memoryHistoryCache[cacheKey] ?: readHistoryCache(dbName, cacheKey).orEmpty()
            Result.success(cached)
        }
    }

    private fun historyCacheFile(dbName: String, cacheKey: String): File? {
        val ctx = context ?: return null
        val safeDb = dbName.replace(Regex("""[^a-zA-Z0-9_\-]"""), "_")
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(cacheKey.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        val dir = File(ctx.filesDir, "investment_history/$safeDb").apply { mkdirs() }
        return File(dir, "$hash.json")
    }

    private fun writeHistoryCache(dbName: String, cacheKey: String, items: List<InvestmentHistoryDto>) {
        val adapter = historyAdapter ?: return
        val file = historyCacheFile(dbName, cacheKey) ?: return
        runCatching { file.writeText(adapter.toJson(items)) }
    }

    private fun readHistoryCache(dbName: String, cacheKey: String): List<InvestmentHistoryDto>? {
        val adapter = historyAdapter ?: return null
        val file = historyCacheFile(dbName, cacheKey) ?: return null
        if (!file.exists()) return null
        return runCatching { adapter.fromJson(file.readText()) }.getOrNull()
    }
}
