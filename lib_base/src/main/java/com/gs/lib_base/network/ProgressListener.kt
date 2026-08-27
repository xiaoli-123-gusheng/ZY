package com.gs.lib_base.network

fun interface ProgressListener {
    fun onProgress(written: Long, total: Long)
}
