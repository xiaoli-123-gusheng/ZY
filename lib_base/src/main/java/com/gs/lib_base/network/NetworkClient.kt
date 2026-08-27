package com.gs.lib_base.network

import com.gs.lib_base.network.interceptor.AuthInterceptor
import com.gs.lib_base.network.interceptor.CommonHeadersInterceptor
import com.gs.lib_base.network.interceptor.CommonParamsInterceptor
import com.gs.lib_base.network.interceptor.NetworkCacheInterceptor
import com.google.gson.Gson
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

object NetworkClient {

    private val lock = Any()

    @Volatile
    private var config: NetworkConfig? = null

    @Volatile
    private var okHttpClient: OkHttpClient? = null

    @Volatile
    private var retrofit: Retrofit? = null

    fun initialize(config: NetworkConfig) {
        synchronized(lock) {
            this.config = config
            okHttpClient = null
            retrofit = null
        }
    }

    fun updateBaseUrl(baseUrl: String) {
        val current = requireNotNull(config) { "NetworkClient is not initialized" }
        initialize(current.copy(baseUrl = baseUrl))
    }

    fun currentConfig(): NetworkConfig = requireNotNull(config) { "NetworkClient is not initialized" }

    fun gson(): Gson = currentConfig().gson

    fun okHttpClient(): OkHttpClient {
        synchronized(lock) {
            okHttpClient?.let { return it }
            val current = currentConfig()
            val builder = OkHttpClient.Builder()
                .connectTimeout(current.connectTimeoutSeconds, TimeUnit.SECONDS)
                .readTimeout(current.readTimeoutSeconds, TimeUnit.SECONDS)
                .writeTimeout(current.writeTimeoutSeconds, TimeUnit.SECONDS)
                .addInterceptor(CommonHeadersInterceptor(current.defaultHeaders))
                .addInterceptor(CommonParamsInterceptor(current.defaultQueryParams))
                .addInterceptor(NetworkCacheInterceptor())
                .addInterceptor(AuthInterceptor(current.unauthorizedHandler))

            if (current.enableLogging) {
                builder.addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = current.logLevel
                    }
                )
            }

            current.cacheDir?.let { cacheDir: File ->
                builder.cache(Cache(File(cacheDir, "http_cache"), current.cacheSizeBytes))
            }

            return builder.build().also { okHttpClient = it }
        }
    }

    fun retrofit(): Retrofit {
        synchronized(lock) {
            retrofit?.let { return it }
            val current = currentConfig()
            val builder = Retrofit.Builder()
                .baseUrl(normalizeBaseUrl(current.baseUrl))
                .client(okHttpClient())
            current.converterFactories.forEach(builder::addConverterFactory)
            builder.addConverterFactory(GsonConverterFactory.create(current.gson))
            return builder.build().also { retrofit = it }
        }
    }

    fun <T> create(service: Class<T>): T = retrofit().create(service)

    private fun normalizeBaseUrl(baseUrl: String): String {
        return if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    }
}
