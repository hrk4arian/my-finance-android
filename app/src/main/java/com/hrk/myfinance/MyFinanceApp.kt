package com.hrk.myfinance

import android.app.Application
import coil.ImageLoader
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.preferences.AppSettings
import com.hrk.myfinance.data.preferences.SettingsDataStore
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.NetworkModule
import com.hrk.myfinance.data.repository.BhavcopyRepository
import com.hrk.myfinance.data.repository.FinanceRepository
import com.hrk.myfinance.data.repository.PdfCacheRepository
import com.hrk.myfinance.data.repository.PortfolioRepository
import com.hrk.myfinance.data.repository.ReceiptRepository
import com.hrk.myfinance.data.repository.SyncRepository
import com.hrk.myfinance.sync.ConnectivityObserver
import com.hrk.myfinance.sync.SyncScheduler
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.util.concurrent.atomic.AtomicReference

class AppContainer(application: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsDataStore = SettingsDataStore(application)
    val database: AppDatabase = AppDatabase.getInstance(application)
    val moshi: Moshi = NetworkModule.createMoshi()

    val activeBaseUrlRef = AtomicReference(AppSettings.DEFAULT_LAN_URL)
    val activeDbRef = AtomicReference(AppSettings.DEFAULT_DB)
    val deviceKeyRef = AtomicReference("")

    val apiService: FinanceApiService = NetworkModule.createApiService(
        settingsDataStore = settingsDataStore,
        activeBaseUrlRef = activeBaseUrlRef,
        activeDbRef = activeDbRef,
        deviceKeyRef = deviceKeyRef,
        moshi = moshi,
    )

    val financeRepository = FinanceRepository(database, apiService, moshi)
    val pdfCacheRepository = PdfCacheRepository(application, database, apiService)
    val portfolioRepository = PortfolioRepository(database, apiService, settingsDataStore, application, moshi)
    val bhavcopyRepository = BhavcopyRepository(application, database, apiService, moshi, portfolioRepository)
    val receiptRepository = ReceiptRepository(application, database, moshi)
    val syncRepository = SyncRepository(database, apiService, moshi, portfolioRepository, receiptRepository)
    val imageLoader: ImageLoader = ImageLoader.Builder(application)
        .okHttpClient { NetworkModule.createOkHttpClient(activeBaseUrlRef, activeDbRef, deviceKeyRef) }
        .build()
    val connectivityObserver = ConnectivityObserver(application)

    init {
        settingsDataStore.settingsFlow
            .onEach { s ->
                activeBaseUrlRef.set(s.activeBaseUrl)
                activeDbRef.set(s.activeDb)
                deviceKeyRef.set(s.deviceKey)
            }
            .launchIn(scope)

        connectivityObserver.start {
            SyncScheduler.enqueueSync(application)
        }
    }
}

class MyFinanceApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
