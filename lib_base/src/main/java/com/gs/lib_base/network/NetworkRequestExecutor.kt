package com.gs.lib_base.network

import com.google.gson.JsonParseException
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer
import okio.source
import java.io.File
import java.io.IOException
import java.lang.reflect.Type
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object NetworkRequestExecutor {

    suspend inline fun <reified T> get(
        url: String,
        pathParams: Map<String, Any?> = emptyMap(),
        queryParams: Map<String, Any?> = emptyMap(),
        headers: Map<String, String> = emptyMap()
    ): NetworkResult<T> = executeRequest(
        request = Request.Builder()
            .url(resolveUrl(url, pathParams, queryParams))
            .get()
            .applyHeaders(headers)
            .build()
    )

    suspend inline fun <reified T> postForm(
        url: String,
        formParams: Map<String, String> = emptyMap(),
        pathParams: Map<String, Any?> = emptyMap(),
        queryParams: Map<String, Any?> = emptyMap(),
        headers: Map<String, String> = emptyMap()
    ): NetworkResult<T> = executeRequest(
        request = Request.Builder()
            .url(resolveUrl(url, pathParams, queryParams))
            .post(FormBody.Builder().apply {
                formParams.forEach { (key, value) -> add(key, value) }
            }.build())
            .applyHeaders(headers)
            .build()
    )

    suspend inline fun <reified T> postJson(
        url: String,
        jsonBody: Any,
        pathParams: Map<String, Any?> = emptyMap(),
        queryParams: Map<String, Any?> = emptyMap(),
        headers: Map<String, String> = emptyMap()
    ): NetworkResult<T> {
        val body = NetworkClient.gson().toJson(jsonBody)
            .toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        return executeRequest(
            request = Request.Builder()
                .url(resolveUrl(url, pathParams, queryParams))
                .post(body)
                .applyHeaders(headers)
                .build()
        )
    }

    suspend inline fun <reified T> uploadSingle(
        url: String,
        file: File,
        formName: String = "file",
        formParams: Map<String, String> = emptyMap(),
        pathParams: Map<String, Any?> = emptyMap(),
        queryParams: Map<String, Any?> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        resumeOffset: Long = 0L,
        progressListener: ProgressListener? = null
    ): NetworkResult<T> {
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
        formParams.forEach { (key, value) -> multipartBuilder.addFormDataPart(key, value) }
        multipartBuilder.addFormDataPart(
            formName,
            file.name,
            ResumeUploadRequestBody(file, resumeOffset, progressListener)
        )
        return executeRequest(
            request = Request.Builder()
                .url(resolveUrl(url, pathParams, queryParams))
                .post(multipartBuilder.build())
                .applyHeaders(headers)
                .build()
        )
    }

    suspend inline fun <reified T> uploadMultiple(
        url: String,
        files: List<UploadFile>,
        formParams: Map<String, String> = emptyMap(),
        pathParams: Map<String, Any?> = emptyMap(),
        queryParams: Map<String, Any?> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        progressListener: ProgressListener? = null
    ): NetworkResult<T> {
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
        formParams.forEach { (key, value) -> multipartBuilder.addFormDataPart(key, value) }

        val totalBytes = files.sumOf { it.file.length() }
        var offsetBytes = 0L

        files.forEach { uploadFile ->
            val fileSize = uploadFile.file.length()
            val fileOffset = offsetBytes
            val requestBody = ProgressRequestBody(
                delegate = uploadFile.file.asRequestBody(uploadFile.mediaType),
                totalBytes = fileSize,
                onProgress = { written, _ ->
                    progressListener?.onProgress(fileOffset + written, totalBytes)
                }
            )
            multipartBuilder.addFormDataPart(
                uploadFile.formName,
                uploadFile.fileName,
                requestBody
            )
            offsetBytes += fileSize
        }

        return executeRequest(
            request = Request.Builder()
                .url(resolveUrl(url, pathParams, queryParams))
                .post(multipartBuilder.build())
                .applyHeaders(headers)
                .build()
        )
    }

    suspend fun download(
        url: String,
        saveDir: File,
        fileName: String? = null,
        pathParams: Map<String, Any?> = emptyMap(),
        queryParams: Map<String, Any?> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        resume: Boolean = true,
        progressListener: ProgressListener? = null
    ): NetworkResult<File> = coroutineScope {
        val scope = this
        suspendCancellableCoroutine { continuation ->
            val targetName = fileName ?: url.substringAfterLast('/').ifBlank { "download.bin" }
            if (!saveDir.exists()) {
                saveDir.mkdirs()
            }
            val targetFile = File(saveDir, targetName)
            val existingLength = if (resume && targetFile.exists()) targetFile.length() else 0L

            val requestBuilder = Request.Builder()
                .url(resolveUrl(url, pathParams, queryParams))
                .get()
                .applyHeaders(headers)

            if (resume && existingLength > 0L) {
                requestBuilder.header("Range", "bytes=$existingLength-")
            }

            val call = NetworkClient.okHttpClient().newCall(requestBuilder.build())
            continuation.invokeOnCancellation { call.cancel() }
            scope.launch(Dispatchers.IO) {
                try {
                    val response = call.execute()
                    response.use {
                        if (!it.isSuccessful) {
                            throw mapHttpException(it)
                        }
                        val body = it.body ?: throw NetworkException.Network("Empty response body")
                        writeResponseBody(
                            responseBody = body,
                            targetFile = targetFile,
                            append = resume && existingLength > 0L && it.code == 206,
                            previousSize = existingLength,
                            progressListener = progressListener
                        )
                        if (continuation.isActive) {
                            continuation.resume(NetworkResult.Success(targetFile, code = it.code))
                        }
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    if (continuation.isActive) {
                        continuation.resume(NetworkResult.Failure(mapThrowable(t)))
                    }
                }
            }
        }
    }

    @PublishedApi
    internal suspend inline fun <reified T> executeRequest(request: Request): NetworkResult<T> {
        return try {
            val rawResponse = awaitString(request)
            val parsed = parseBody<T>(rawResponse.body)
            NetworkResult.Success(parsed, raw = rawResponse.body, code = rawResponse.code)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            NetworkResult.Failure(mapThrowable(t))
        }
    }

    @PublishedApi
    internal suspend fun awaitString(request: Request): RawResponse = suspendCancellableCoroutine { continuation ->
        val call = NetworkClient.okHttpClient().newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try {
                        if (!it.isSuccessful) {
                            throw mapHttpException(it)
                        }
                        val body = it.body?.string().orEmpty()
                        if (continuation.isActive) {
                            continuation.resume(RawResponse(body, it.code))
                        }
                    } catch (t: Throwable) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(t)
                        }
                    }
                }
            }
        })
    }

    private fun writeResponseBody(
        responseBody: ResponseBody,
        targetFile: File,
        append: Boolean,
        previousSize: Long,
        progressListener: ProgressListener?
    ) {
        val total = previousSize + responseBody.contentLength().coerceAtLeast(0L)
        if (append) {
            targetFile.outputStream().buffered().use { output ->
                responseBody.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var bytesRead: Int
                    var written = previousSize
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        written += bytesRead
                        progressListener?.onProgress(written, total)
                    }
                    output.flush()
                }
            }
        } else {
            targetFile.outputStream().buffered().use { output ->
                responseBody.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var bytesRead: Int
                    var written = 0L
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        written += bytesRead
                        progressListener?.onProgress(written, total)
                    }
                    output.flush()
                }
            }
        }
    }

    @PublishedApi
    internal fun resolveUrl(
        url: String,
        pathParams: Map<String, Any?>,
        queryParams: Map<String, Any?>
    ) = buildUrl(url, pathParams, queryParams)

    @PublishedApi
    internal fun buildUrl(
        url: String,
        pathParams: Map<String, Any?>,
        queryParams: Map<String, Any?>
    ): okhttp3.HttpUrl {
        val resolved = resolveTemplate(url, pathParams)
        val directUrl = resolved.toHttpUrlOrNull()
        val baseUrl = directUrl ?: NetworkClient.currentConfig().baseUrl.toHttpUrlOrNull()
            ?: throw IllegalStateException("Invalid baseUrl")

        val builder = if (directUrl != null) {
            baseUrl.newBuilder()
        } else {
            baseUrl.newBuilder().addEncodedPathSegments(resolved.trimStart('/'))
        }

        queryParams.forEach { (key, value) ->
            if (value != null && builder.build().queryParameter(key) == null) {
                builder.addQueryParameter(key, value.toString())
            }
        }
        return builder.build()
    }

    @PublishedApi
    internal fun resolveTemplate(url: String, pathParams: Map<String, Any?>): String {
        var resolved = url
        pathParams.forEach { (key, value) ->
            if (value != null) {
                resolved = resolved.replace("{$key}", value.toString())
            }
        }
        return resolved
    }

    @PublishedApi
    internal fun Request.Builder.applyHeaders(headers: Map<String, String>): Request.Builder = apply {
        headers.forEach { (key, value) ->
            header(key, value)
        }
    }

    @PublishedApi
    internal data class RawResponse(
        val body: String,
        val code: Int
    )

    @PublishedApi
    internal inline fun <reified T> parseBody(json: String): T {
        if (T::class == String::class) {
            @Suppress("UNCHECKED_CAST")
            return json as T
        }
        val type: Type = object : TypeToken<T>() {}.type
        return try {
            NetworkClient.gson().fromJson(json, type)
        } catch (e: JsonSyntaxException) {
            throw NetworkException.Parse("Response parse failed", e)
        } catch (e: JsonParseException) {
            throw NetworkException.Parse("Response parse failed", e)
        } catch (e: IllegalStateException) {
            throw NetworkException.Parse("Response parse failed", e)
        }
    }

    @PublishedApi
    internal fun mapThrowable(t: Throwable): NetworkException {
        return when (t) {
            is NetworkException -> t
            is IOException -> NetworkException.Network(t.message ?: "Network error", t)
            is JsonSyntaxException, is JsonParseException, is IllegalStateException -> {
                NetworkException.Parse(t.message ?: "Parse error", t)
            }
            else -> NetworkException.Unknown(t.message ?: "Unknown error", t)
        }
    }

    @PublishedApi
    internal fun mapHttpException(response: Response): NetworkException {
        val errorBody = response.body?.string().orEmpty()
        if (response.code == 401) {
            return NetworkException.Unauthorized(errorBody.ifBlank { "Unauthorized" })
        }
        return NetworkException.Server(
            code = response.code,
            body = errorBody,
            message = if (errorBody.isBlank()) "HTTP ${response.code}" else errorBody
        )
    }

    @PublishedApi
    internal fun File.asRequestBody(mediaType: okhttp3.MediaType? = null): RequestBody {
        return object : RequestBody() {
            override fun contentType() = mediaType
            override fun contentLength(): Long = length()
            override fun writeTo(sink: BufferedSink) {
                inputStream().source().use { source ->
                    sink.writeAll(source)
                }
            }
        }
    }

    @PublishedApi
    internal class ProgressRequestBody(
        private val delegate: RequestBody,
        private val totalBytes: Long,
        private val onProgress: (written: Long, total: Long) -> Unit
    ) : RequestBody() {
        override fun contentType() = delegate.contentType()
        override fun contentLength(): Long = delegate.contentLength()

        override fun writeTo(sink: BufferedSink) {
            val forwardingSink = object : ForwardingSink(sink) {
                var written = 0L
                override fun write(source: okio.Buffer, byteCount: Long) {
                    super.write(source, byteCount)
                    written += byteCount
                    onProgress(written, totalBytes)
                }
            }
            val bufferedSink = forwardingSink.buffer()
            delegate.writeTo(bufferedSink)
            bufferedSink.flush()
        }
    }

    @PublishedApi
    internal class ResumeUploadRequestBody(
        private val file: File,
        private val resumeOffset: Long,
        private val progressListener: ProgressListener?
    ) : RequestBody() {
        override fun contentType() = "application/octet-stream".toMediaTypeOrNull()
        override fun contentLength(): Long = (file.length() - resumeOffset).coerceAtLeast(0L)
        override fun writeTo(sink: BufferedSink) {
            file.inputStream().use { input ->
                if (resumeOffset > 0L) {
                    input.skip(resumeOffset)
                }
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var bytesRead: Int
                var written = resumeOffset
                val total = file.length()
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    sink.write(buffer, 0, bytesRead)
                    written += bytesRead
                    progressListener?.onProgress(written, total)
                }
            }
        }
    }
}
