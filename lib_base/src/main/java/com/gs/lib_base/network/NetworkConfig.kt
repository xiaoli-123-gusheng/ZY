package com.gs.lib_base.network

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Converter
import java.io.File

data class NetworkConfig(
    val baseUrl: String,
    val cacheDir: File? = null,
    val connectTimeoutSeconds: Long = 5,
    val readTimeoutSeconds: Long = 10,
    val writeTimeoutSeconds: Long = 10,
    val cacheSizeBytes: Long = 10L * 1024L * 1024L,
    val defaultHeaders: Map<String, String> = emptyMap(),
    val defaultQueryParams: Map<String, String> = emptyMap(),
    val logLevel: HttpLoggingInterceptor.Level = HttpLoggingInterceptor.Level.BODY,
    val enableLogging: Boolean = true,
    val unauthorizedHandler: (() -> Unit)? = null,
    val converterFactories: List<Converter.Factory> = emptyList(),
    val gson: Gson = GsonBuilder().serializeNulls().create()
)
