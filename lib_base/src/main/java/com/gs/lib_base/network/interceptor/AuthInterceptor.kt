package com.gs.lib_base.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import android.os.Handler
import android.os.Looper

class AuthInterceptor(
    private val unauthorizedHandler: (() -> Unit)?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code == 401) {
            unauthorizedHandler?.let { handler ->
                Handler(Looper.getMainLooper()).post(handler)
            }
        }
        return response
    }
}
