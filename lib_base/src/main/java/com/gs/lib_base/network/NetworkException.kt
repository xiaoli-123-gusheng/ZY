package com.gs.lib_base.network

import java.io.IOException

sealed class NetworkException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause) {

    class Network(message: String, cause: Throwable? = null) : NetworkException(message, cause)

    class Server(
        val code: Int,
        val body: String,
        message: String = "Server error: $code"
    ) : NetworkException(message)

    class Parse(message: String, cause: Throwable? = null) : NetworkException(message, cause)

    class Unauthorized(message: String = "Unauthorized", cause: Throwable? = null) : NetworkException(message, cause)

    class Unknown(message: String, cause: Throwable? = null) : NetworkException(message, cause)
}
