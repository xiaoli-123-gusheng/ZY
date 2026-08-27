package com.gs.lib_base.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

class NetworkCacheInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        return if (chain.request().method == "GET" || chain.request().method == "HEAD") {
            response.newBuilder()
                .header("Cache-Control", "public, max-age=60")
                .build()
        } else {
            response
        }
    }
}
