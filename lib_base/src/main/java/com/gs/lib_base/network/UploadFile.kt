package com.gs.lib_base.network

import okhttp3.MediaType
import java.io.File

data class UploadFile(
    val formName: String,
    val file: File,
    val fileName: String = file.name,
    val mediaType: MediaType? = null
)
