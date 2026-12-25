package com.hrk.myfinance.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.hrk.myfinance.data.local.dao.AccountDao
import com.hrk.myfinance.data.local.dao.CachedPdfDao
import com.hrk.myfinance.data.local.dao.LedgerCacheDao
import com.hrk.myfinance.data.local.dao.LookupDao
import com.hrk.myfinance.data.local.dao.PortfolioDao
import com.hrk.myfinance.data.local.dao.SyncQueueDao
import com.hrk.myfinance.data.local.dao.TransactionDao
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.BankReconcileLineEntity
import com.hrk.myfinance.data.local.entity.CachedPdfEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.CurrencyEntity
import com.hrk.myfinance.data.local.entity.LedgerRowEntity
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.TagEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.local.entity.UnifiedLedgerEntity

@Database(
    entities = [
        AccountEntity::class,
        CurrencyEntity::class,
        CategoryEntity::class,
        TagEntity::class,
        TransactionEntity::class,
        BankReconcileLineEntity::class,
        SyncQueueEntity::class,
        UnifiedLedgerEntity::class,
        LedgerRowEntity::class,
        PortfolioHoldingEntity::class,
        MarketIndexEntity::class,
        CachedPdfEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun lookupDao(): LookupDao
    abstract fun transactionDao(): TransactionDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun ledgerCacheDao(): LedgerCacheDao
    abstract fun portfolioDao(): PortfolioDao
    abstract fun cachedPdfDao(): CachedPdfDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "my_finance_offline.db",
                ).build().also { instance = it }
            }
    }
}
