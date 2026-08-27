package com.gs.lib_base.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

class CommonParamsInterceptor(
    private val params: Map<String, String>
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (params.isEmpty()) {
            return chain.proceed(request)
        }
        val url = request.url.newBuilder().apply {
            params.forEach { (key, value) ->
                if (request.url.queryParameter(key) == null) {
                    addQueryParameter(key, value)
                }
            }
        }.build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}
