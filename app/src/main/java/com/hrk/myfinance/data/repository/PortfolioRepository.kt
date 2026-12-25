package com.hrk.myfinance.data.repository

import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.preferences.SettingsDataStore
import com.hrk.myfinance.data.remote.FinanceApiService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow

class PortfolioRepository(
    private val db: AppDatabase,
    private val api: FinanceApiService,
    private val settings: SettingsDataStore,
) {
    private val portfolioDao = db.portfolioDao()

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
            val cmp = live?.currentPrice ?: h.cmp
            val prevClose = live?.previousClose ?: h.prevClose
            val mktVal = if (h.shares > 0.0 && cmp > 0.0) h.shares * cmp else h.marketValue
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
                    idxBody?.sensex?.let { MarketIndexEntity(dbName, "SENSEX", it.value, if (it.stalePrevClose == true) null else it.change, it.prevClose, now) },
                    idxBody?.nifty?.let { MarketIndexEntity(dbName, "NIFTY 50", it.value, if (it.stalePrevClose == true) null else it.change, it.prevClose, now) },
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
}
