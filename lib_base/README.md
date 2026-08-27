# lib_base 网络框架

## 初始化

```kotlin
NetworkClient.initialize(
    NetworkConfig(
        baseUrl = "https://api.example.com/",
        cacheDir = cacheDir,
        defaultHeaders = mapOf("App-Version" to "1.0.0"),
        defaultQueryParams = mapOf("platform" to "android"),
        unauthorizedHandler = { /* 跳转登录页 */ }
    )
)
```

## GET

```kotlin
val result = NetworkRequestExecutor.get<ApiResponse<User>>(
    url = "/user/{id}",
    pathParams = mapOf("id" to 1001),
    queryParams = mapOf("detail" to true),
    headers = mapOf("Authorization" to "Bearer token")
)
```

## POST 表单

```kotlin
val result = NetworkRequestExecutor.postForm<ApiResponse<Unit>>(
    url = "/login",
    formParams = mapOf("mobile" to "13800000000", "code" to "123456")
)
```

## POST JSON

```kotlin
val result = NetworkRequestExecutor.postJson<ApiResponse<Unit>>(
    url = "/profile",
    jsonBody = mapOf("name" to "Alice")
)
```

## 单文件上传

```kotlin
val result = NetworkRequestExecutor.uploadSingle<ApiResponse<Unit>>(
    url = "/upload",
    file = File(cacheDir, "avatar.jpg"),
    formName = "file",
    progressListener = ProgressListener { written, total -> }
)
```

## 多文件上传

```kotlin
val result = NetworkRequestExecutor.uploadMultiple<ApiResponse<Unit>>(
    url = "/batch/upload",
    files = listOf(
        UploadFile("files", File(cacheDir, "a.jpg")),
        UploadFile("files", File(cacheDir, "b.jpg"))
    )
)
```

## 下载

```kotlin
val result = NetworkRequestExecutor.download(
    url = "/files/report.pdf",
    saveDir = File(cacheDir, "downloads"),
    progressListener = ProgressListener { written, total -> }
)
```

## 生命周期取消

```kotlin
lifecycleOwner.launchNetworkRequest {
    NetworkRequestExecutor.get<ApiResponse<User>>("/user/me")
}
```
