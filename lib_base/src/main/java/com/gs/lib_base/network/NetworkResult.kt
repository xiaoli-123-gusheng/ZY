package com.gs.lib_base.network

sealed class NetworkResult<out T> {
    data class Success<T>(
        val data: T,
        val raw: String = "",
        val code: Int = 200
    ) : NetworkResult<T>()

    data class Failure(
        val exception: NetworkException
    ) : NetworkResult<Nothing>()

    inline fun onSuccess(block: (T) -> Unit): NetworkResult<T> {
        if (this is Success) block(data)
        return this
    }

    inline fun onFailure(block: (NetworkException) -> Unit): NetworkResult<T> {
        if (this is Failure) block(exception)
        return this
    }
}
