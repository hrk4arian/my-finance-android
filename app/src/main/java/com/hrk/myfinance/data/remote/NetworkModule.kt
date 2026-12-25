package com.hrk.myfinance.data.remote

import com.hrk.myfinance.BuildConfig
import com.hrk.myfinance.data.preferences.AppSettings
import com.hrk.myfinance.data.preferences.SettingsDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Rewrites each request's scheme/host/port to the user's configured active server URL
 * (LAN or Tailscale alternate) without rebuilding Retrofit.
 */
class BaseUrlInterceptor(
    private val activeBaseUrlRef: AtomicReference<String>,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val targetBase = activeBaseUrlRef.get().toHttpUrlOrNull()
        if (targetBase == null) {
            return chain.proceed(original)
        }
        val newUrl = original.url.newBuilder()
            .scheme(targetBase.scheme)
            .host(targetBase.host)
            .port(targetBase.port)
            .build()
        return chain.proceed(original.newBuilder().url(newUrl).build())
    }
}

/**
 * Injects X-Device-Key (if configured and not already set) and X-Database-Name
 * ONLY as a fallback when the Retrofit call didn't explicitly supply X-Database-Name.
 * This prevents background SyncWorker jobs from sending the UI's activeDb when
 * syncing a queued item targeting a different database.
 */
class AuthDbInterceptor(
    private val activeDbRef: AtomicReference<String>,
    private val deviceKeyRef: AtomicReference<String>,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()

        if (original.header("X-Database-Name").isNullOrBlank()) {
            val db = activeDbRef.get().ifBlank { AppSettings.DEFAULT_DB }
            builder.header("X-Database-Name", db)
        }

        if (original.header("X-Device-Key").isNullOrBlank()) {
            val key = deviceKeyRef.get()
            if (key.isNotBlank()) {
                builder.header("X-Device-Key", key)
            }
        }

        return chain.proceed(builder.build())
    }
}

object NetworkModule {
    fun createMoshi(): Moshi =
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

    fun createOkHttpClient(
        activeBaseUrlRef: AtomicReference<String>,
        activeDbRef: AtomicReference<String>,
        deviceKeyRef: AtomicReference<String>,
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            redactHeader("X-Device-Key")
            redactHeader("Authorization")
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        return OkHttpClient.Builder()
            .addInterceptor(BaseUrlInterceptor(activeBaseUrlRef))
            .addInterceptor(AuthDbInterceptor(activeDbRef, deviceKeyRef))
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun createApiService(
        settingsDataStore: SettingsDataStore,
        activeBaseUrlRef: AtomicReference<String>,
        activeDbRef: AtomicReference<String>,
        deviceKeyRef: AtomicReference<String>,
        moshi: Moshi,
    ): FinanceApiService {
        // Seed refs synchronously once at startup so first request uses persisted URL/DB/key.
        runBlocking {
            val initial = settingsDataStore.current()
            activeBaseUrlRef.set(initial.activeBaseUrl)
            activeDbRef.set(initial.activeDb)
            deviceKeyRef.set(initial.deviceKey)
        }

        val client = createOkHttpClient(activeBaseUrlRef, activeDbRef, deviceKeyRef)
        return Retrofit.Builder()
            .baseUrl(AppSettings.DEFAULT_LAN_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FinanceApiService::class.java)
    }
}
