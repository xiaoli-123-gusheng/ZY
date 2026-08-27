package com.gs.lib_base.network

data class ApiResponse<T>(
    val code: Int = 0,
    val message: String = "",
    val data: T? = null,
    val success: Boolean = code in 200..299
)
