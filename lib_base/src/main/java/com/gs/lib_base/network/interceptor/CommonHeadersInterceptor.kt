package com.gs.lib_base.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

class CommonHeadersInterceptor(
    private val headers: Map<String, String>
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val builder = request.newBuilder()
        headers.forEach { (key, value) ->
            if (request.header(key) == null) {
                builder.header(key, value)
            }
        }
        return chain.proceed(builder.build())
    }
}
