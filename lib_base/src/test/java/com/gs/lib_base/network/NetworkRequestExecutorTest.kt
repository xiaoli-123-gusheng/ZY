package com.gs.lib_base.network

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class NetworkRequestExecutorTest {

    private val server = MockWebServer()
    private lateinit var cacheDir: File

    data class User(val name: String)

    @Before
    fun setUp() {
        cacheDir = Files.createTempDirectory("lib_base_test").toFile()
        server.start()
        NetworkClient.initialize(
            NetworkConfig(
                baseUrl = server.url("/").toString(),
                cacheDir = cacheDir,
                enableLogging = false
            )
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        cacheDir.deleteRecursively()
    }

    @Test
    fun get_should_parse_json_and_append_query() = kotlinx.coroutines.runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"name":"Alice"}""")
        )
        val result = NetworkRequestExecutor.get<User>(
            url = "/user/{id}",
            pathParams = mapOf("id" to 1),
            queryParams = mapOf("detail" to "true")
        )
        assertTrue(result is NetworkResult.Success)
        val success = result as NetworkResult.Success
        assertEquals("Alice", success.data.name)
        assertEquals("/user/1?detail=true", server.takeRequest().path)
    }

    @Test
    fun postJson_should_send_body() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"name":"Bob"}"""))
        val result = NetworkRequestExecutor.postJson<User>(
            url = "/user",
            jsonBody = mapOf("name" to "Bob")
        )
        assertTrue(result is NetworkResult.Success)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("""{"name":"Bob"}""", request.body.readUtf8())
    }

    @Test
    fun download_should_write_file() = kotlinx.coroutines.runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("hello download")
        )
        val result = NetworkRequestExecutor.download(
            url = "/download/file.txt",
            saveDir = cacheDir
        )
        assertTrue(result is NetworkResult.Success)
        val file = (result as NetworkResult.Success).data
        assertEquals("hello download", file.readText())
    }

    @Test
    fun upload_should_send_multipart() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        val tempFile = File(cacheDir, "upload.txt").apply { writeText("upload-content") }
        val result = NetworkRequestExecutor.uploadSingle<Map<String, Any>>(
            url = "/upload",
            file = tempFile,
            formName = "file",
            formParams = mapOf("scene" to "avatar")
        )
        assertTrue(result is NetworkResult.Success)
        val request = server.takeRequest()
        assertTrue(request.headers["Content-Type"]!!.contains("multipart/form-data"))
        assertTrue(request.body.readUtf8().contains("upload-content"))
    }
}
