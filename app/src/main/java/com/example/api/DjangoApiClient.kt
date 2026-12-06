package com.example.api

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object DjangoApiClient {
    /**
     * Default backend URL — read from BuildConfig at compile time.
     *
     * Debug and release builds use the deployed backend by default.
     * Override with NETGUARD_DEBUG_URL or NETGUARD_PROD_URL for local development.
     *
     * Override at runtime via SharedPreferences "django_url" key (set in registration screen).
     * This allows field technicians / QA team to point to staging without a new APK build.
     */
    var baseUrl: String = BuildConfig.NETGUARD_BACKEND_URL
        private set

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        // Never print Firebase ID tokens or Django JWT response bodies to Logcat.
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private var retrofitService: DjangoApiService? = null

    fun getService(customBaseUrl: String? = null): DjangoApiService {
        val cleanUrl = customBaseUrl?.trim()
        val targetUrl = if (!cleanUrl.isNullOrBlank()) {
            if (cleanUrl.endsWith("/")) cleanUrl else "$cleanUrl/"
        } else baseUrl

        if (retrofitService == null || targetUrl != baseUrl) {
            baseUrl = targetUrl
            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(okHttpClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
            retrofitService = retrofit.create(DjangoApiService::class.java)
        }
        return retrofitService!!
    }

    private fun String.isNullBlinkOrEmpty(): Boolean = this.trim().isEmpty()
}
