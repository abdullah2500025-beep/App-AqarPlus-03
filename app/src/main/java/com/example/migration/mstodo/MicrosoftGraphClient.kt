package com.example.migration.mstodo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

import java.io.File
import java.io.FileOutputStream

data class AttachmentDownloadResponse(
    val bytes: ByteArray?,
    val mimeType: String,
    val httpStatus: Int,
    val errorMessage: String = ""
)

data class AttachmentDownloadFileResponse(
    val success: Boolean,
    val sizeBytes: Long,
    val mimeType: String,
    val httpStatus: Int,
    val errorMessage: String = ""
)

interface MicrosoftGraphClient {
    suspend fun fetchMe(accessToken: String? = null): MsGraphUser
    suspend fun fetchAllTaskLists(accessToken: String? = null): List<MsTodoList>
    suspend fun fetchTasksForList(listId: String, accessToken: String? = null): List<MsTodoTask>
    suspend fun fetchAttachmentsForTask(listId: String, taskId: String, accessToken: String? = null): List<MsTaskAttachment>
    suspend fun downloadAttachmentValue(
        listId: String,
        taskId: String,
        attachmentId: String,
        fallbackUrl: String = "",
        accessToken: String? = null
    ): AttachmentDownloadResponse
    suspend fun downloadAttachmentToFile(
        listId: String,
        taskId: String,
        attachmentId: String,
        destFile: File,
        maxBytes: Long = DEFAULT_MAX_ATTACHMENT_BYTES,
        fallbackUrl: String = "",
        accessToken: String? = null
    ): AttachmentDownloadFileResponse {
        val res = downloadAttachmentValue(listId, taskId, attachmentId, fallbackUrl, accessToken)
        val bytes = res.bytes
        return if (bytes != null && bytes.isNotEmpty()) {
            if (bytes.size.toLong() > maxBytes) {
                AttachmentDownloadFileResponse(
                    success = false,
                    sizeBytes = bytes.size.toLong(),
                    mimeType = res.mimeType,
                    httpStatus = res.httpStatus,
                    errorMessage = "Attachment exceeds maximum size limit"
                )
            } else {
                withContext(Dispatchers.IO) {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { it.write(bytes) }
                }
                AttachmentDownloadFileResponse(
                    success = true,
                    sizeBytes = bytes.size.toLong(),
                    mimeType = res.mimeType,
                    httpStatus = res.httpStatus
                )
            }
        } else {
            AttachmentDownloadFileResponse(
                success = false,
                sizeBytes = 0L,
                mimeType = res.mimeType,
                httpStatus = res.httpStatus,
                errorMessage = res.errorMessage
            )
        }
    }
    suspend fun fetchFullSnapshot(onProgress: (String) -> Unit = {}): MsToDoRawSnapshot

    companion object {
        const val DEFAULT_MAX_ATTACHMENT_BYTES = 50L * 1024L * 1024L
    }
}

class MicrosoftGraphException(
    val httpStatus: Int,
    val messageAr: String,
    val messageEn: String
) : Exception(messageEn)

/**
 * Strictly read-only Microsoft Graph v1.0 client.
 * Every Graph request uses HTTP GET exclusively and refuses any non-GET call.
 */
class OkHttpMicrosoftGraphClient(
    private val tokenStore: MicrosoftTokenStorage,
    private val oauthManager: MicrosoftOAuthManager,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = GRAPH_BASE_URL
) : MicrosoftGraphClient {

    override suspend fun fetchMe(accessToken: String?): MsGraphUser {
        val json = executeGraphGetJson("$baseUrl/me", accessToken)
        val user = MsGraphUser.fromJson(json)
        val currentSession = tokenStore.loadSession()
        if (currentSession != null) {
            tokenStore.saveSession(
                currentSession.copy(
                    accountEmail = user.email.ifBlank { currentSession.accountEmail },
                    accountName = user.displayName.ifBlank { currentSession.accountName }
                )
            )
        }
        return user
    }

    override suspend fun fetchAllTaskLists(accessToken: String?): List<MsTodoList> {
        val all = mutableListOf<MsTodoList>()
        var nextUrl: String? = "$baseUrl/me/todo/lists"
        val visited = mutableSetOf<String>()
        while (!nextUrl.isNullOrBlank()) {
            if (!visited.add(nextUrl)) break
            val json = executeGraphGetJson(nextUrl, accessToken)
            val arr = json.optJSONArray("value") ?: JSONArray()
            for (i in 0 until arr.length()) {
                all.add(MsTodoList.fromJson(arr.getJSONObject(i)))
            }
            nextUrl = json.optString("@odata.nextLink", "").takeIf { it.isNotBlank() }
        }
        return all
    }

    override suspend fun fetchTasksForList(listId: String, accessToken: String?): List<MsTodoTask> {
        val all = mutableListOf<MsTodoTask>()
        var nextUrl: String? = "$baseUrl/me/todo/lists/$listId/tasks"
        val visited = mutableSetOf<String>()
        while (!nextUrl.isNullOrBlank()) {
            if (!visited.add(nextUrl)) break
            val json = executeGraphGetJson(nextUrl, accessToken)
            val arr = json.optJSONArray("value") ?: JSONArray()
            for (i in 0 until arr.length()) {
                all.add(MsTodoTask.fromGraphJson(listId, arr.getJSONObject(i)))
            }
            nextUrl = json.optString("@odata.nextLink", "").takeIf { it.isNotBlank() }
        }
        return all
    }

    override suspend fun fetchAttachmentsForTask(
        listId: String,
        taskId: String,
        accessToken: String?
    ): List<MsTaskAttachment> {
        val all = mutableListOf<MsTaskAttachment>()
        var nextUrl: String? = "$baseUrl/me/todo/lists/$listId/tasks/$taskId/attachments"
        val visited = mutableSetOf<String>()
        while (!nextUrl.isNullOrBlank()) {
            if (!visited.add(nextUrl)) break
            val json = executeGraphGetJson(nextUrl, accessToken)
            val arr = json.optJSONArray("value") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val itemObj = arr.getJSONObject(i)
                // Keep lightweight attachment metadata during snapshot scan; stream binary content lazily on import.
                all.add(MsTaskAttachment.fromJson(itemObj))
            }
            nextUrl = json.optString("@odata.nextLink", "").takeIf { it.isNotBlank() }
        }
        return all
    }

    override suspend fun downloadAttachmentToFile(
        listId: String,
        taskId: String,
        attachmentId: String,
        destFile: File,
        maxBytes: Long,
        fallbackUrl: String,
        accessToken: String?
    ): AttachmentDownloadFileResponse {
        val targetUrl = if (attachmentId.isNotBlank()) {
            "$baseUrl/me/todo/lists/$listId/tasks/$taskId/attachments/$attachmentId/\$value"
        } else {
            fallbackUrl
        }
        if (targetUrl.isBlank()) {
            return AttachmentDownloadFileResponse(
                success = false,
                sizeBytes = 0L,
                mimeType = "application/octet-stream",
                httpStatus = 0,
                errorMessage = "Missing attachment download URL"
            )
        }
        return executeGraphGetToFile(targetUrl, destFile, maxBytes, accessToken)
    }

    override suspend fun downloadAttachmentValue(
        listId: String,
        taskId: String,
        attachmentId: String,
        fallbackUrl: String,
        accessToken: String?
    ): AttachmentDownloadResponse {
        val targetUrl = if (attachmentId.isNotBlank()) {
            "$baseUrl/me/todo/lists/$listId/tasks/$taskId/attachments/$attachmentId/\$value"
        } else {
            fallbackUrl
        }
        if (targetUrl.isBlank()) {
            return AttachmentDownloadResponse(
                bytes = null,
                mimeType = "application/octet-stream",
                httpStatus = 0,
                errorMessage = "Missing attachment download URL"
            )
        }
        return executeGraphGetBinary(targetUrl, accessToken)
    }

    override suspend fun fetchFullSnapshot(onProgress: (String) -> Unit): MsToDoRawSnapshot {
        onProgress("user")
        val user = fetchMe()
        onProgress("lists")
        val lists = fetchAllTaskLists()
        val bundles = mutableListOf<MsToDoRawListBundle>()
        for (list in lists) {
            onProgress(list.displayName)
            val rawTasks = fetchTasksForList(list.id)
            val enrichedTasks = rawTasks.map { task ->
                val atts = if (task.hasAttachments && task.attachments.isEmpty()) {
                    try {
                        fetchAttachmentsForTask(list.id, task.id)
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    task.attachments
                }
                task.copy(attachments = atts)
            }
            bundles.add(MsToDoRawListBundle(list = list, tasks = enrichedTasks))
        }
        return MsToDoRawSnapshot(user = user, lists = bundles)
    }

    private suspend fun resolveValidToken(explicitToken: String?): String {
        if (!explicitToken.isNullOrBlank()) return explicitToken
        val current = tokenStore.loadSession()
            ?: throw MicrosoftGraphException(
                httpStatus = 401,
                messageAr = "يرجى تسجيل الدخول بحساب Microsoft أولاً",
                messageEn = "Please sign in with your Microsoft account first"
            )
        if (!current.isExpiredOrNearExpiry) {
            return current.accessToken
        }
        return when (val refreshed = oauthManager.refreshAccessToken()) {
            is OAuthExchangeResult.Success -> refreshed.session.accessToken
            is OAuthExchangeResult.Error -> throw MicrosoftGraphException(
                httpStatus = 401,
                messageAr = refreshed.messageAr,
                messageEn = refreshed.messageEn
            )
        }
    }

    private suspend fun executeGraphGetJson(url: String, explicitToken: String?): JSONObject =
        withContext(Dispatchers.IO) {
            var token = resolveValidToken(explicitToken)
            var attempt = 0
            while (true) {
                val request = buildStrictGetRequest(url, token)
                try {
                    httpClient.newCall(request).execute().use { response ->
                        if (response.code == 401 && attempt == 0 && explicitToken.isNullOrBlank()) {
                            attempt++
                            when (val refreshed = oauthManager.refreshAccessToken()) {
                                is OAuthExchangeResult.Success -> {
                                    token = refreshed.session.accessToken
                                    return@use
                                }
                                is OAuthExchangeResult.Error -> throw MicrosoftGraphException(
                                    httpStatus = 401,
                                    messageAr = refreshed.messageAr,
                                    messageEn = refreshed.messageEn
                                )
                            }
                        } else {
                            val body = response.body?.string().orEmpty()
                            if (!response.isSuccessful) {
                                throw MicrosoftGraphException(
                                    httpStatus = response.code,
                                    messageAr = "خطأ من Microsoft Graph (${response.code}): ${extractGraphError(body)}",
                                    messageEn = "Microsoft Graph error (${response.code}): ${extractGraphError(body)}"
                                )
                            }
                            return@withContext JSONObject(body)
                        }
                    }
                } catch (e: MicrosoftGraphException) {
                    throw e
                } catch (e: Exception) {
                    throw MicrosoftGraphException(
                        httpStatus = 0,
                        messageAr = "تعذر الاتصال بـ Microsoft Graph: ${e.localizedMessage ?: "خطأ شبكة"}",
                        messageEn = "Unable to connect to Microsoft Graph: ${e.localizedMessage ?: "Network error"}"
                    )
                }
            }
            @Suppress("UNREACHABLE_CODE")
            JSONObject()
        }

    private suspend fun executeGraphGetToFile(
        url: String,
        destFile: File,
        maxBytes: Long,
        explicitToken: String?
    ): AttachmentDownloadFileResponse = withContext(Dispatchers.IO) {
        var token = try {
            resolveValidToken(explicitToken)
        } catch (e: MicrosoftGraphException) {
            return@withContext AttachmentDownloadFileResponse(
                success = false,
                sizeBytes = 0L,
                mimeType = "application/octet-stream",
                httpStatus = e.httpStatus,
                errorMessage = e.messageEn
            )
        }
        var attempt = 0
        while (true) {
            val request = buildStrictGetRequest(url, token)
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (response.code == 401 && attempt == 0 && explicitToken.isNullOrBlank()) {
                        attempt++
                        when (val refreshed = oauthManager.refreshAccessToken()) {
                            is OAuthExchangeResult.Success -> {
                                token = refreshed.session.accessToken
                                return@use
                            }
                            is OAuthExchangeResult.Error -> {
                                return@withContext AttachmentDownloadFileResponse(
                                    success = false,
                                    sizeBytes = 0L,
                                    mimeType = "application/octet-stream",
                                    httpStatus = 401,
                                    errorMessage = refreshed.messageEn
                                )
                            }
                        }
                    } else {
                        val contentType = response.header("Content-Type")
                            ?.substringBefore(';')
                            ?.trim()
                            .orEmpty()
                            .ifBlank { "application/octet-stream" }
                        if (!response.isSuccessful) {
                            return@withContext AttachmentDownloadFileResponse(
                                success = false,
                                sizeBytes = 0L,
                                mimeType = contentType,
                                httpStatus = response.code,
                                errorMessage = "HTTP ${response.code}"
                            )
                        }
                        val body = response.body ?: return@withContext AttachmentDownloadFileResponse(
                            success = false,
                            sizeBytes = 0L,
                            mimeType = contentType,
                            httpStatus = response.code,
                            errorMessage = "Empty attachment response"
                        )
                        val declaredLength = body.contentLength()
                        if (declaredLength > maxBytes) {
                            return@withContext AttachmentDownloadFileResponse(
                                success = false,
                                sizeBytes = declaredLength,
                                mimeType = contentType,
                                httpStatus = response.code,
                                errorMessage = "حجم المرفق يتجاوز الحد المسموح (${maxBytes / (1024 * 1024)} MB)"
                            )
                        }
                        destFile.parentFile?.mkdirs()
                        var totalWritten = 0L
                        val buffer = ByteArray(8192)
                        body.byteStream().use { input ->
                            FileOutputStream(destFile).use { output ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    totalWritten += read
                                    if (totalWritten > maxBytes) {
                                        destFile.delete()
                                        return@withContext AttachmentDownloadFileResponse(
                                            success = false,
                                            sizeBytes = totalWritten,
                                            mimeType = contentType,
                                            httpStatus = response.code,
                                            errorMessage = "حجم المرفق يتجاوز الحد المسموح (${maxBytes / (1024 * 1024)} MB)"
                                        )
                                    }
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                        if (totalWritten <= 0L) {
                            destFile.delete()
                            return@withContext AttachmentDownloadFileResponse(
                                success = false,
                                sizeBytes = 0L,
                                mimeType = contentType,
                                httpStatus = response.code,
                                errorMessage = "الملف فارغ (0 بايت)"
                            )
                        }
                        return@withContext AttachmentDownloadFileResponse(
                            success = true,
                            sizeBytes = totalWritten,
                            mimeType = contentType,
                            httpStatus = response.code
                        )
                    }
                }
            } catch (e: Exception) {
                destFile.delete()
                return@withContext AttachmentDownloadFileResponse(
                    success = false,
                    sizeBytes = 0L,
                    mimeType = "application/octet-stream",
                    httpStatus = 0,
                    errorMessage = e.localizedMessage ?: "Network error"
                )
            }
        }
        @Suppress("UNREACHABLE_CODE")
        AttachmentDownloadFileResponse(false, 0L, "application/octet-stream", 0, "Unreachable")
    }

    private suspend fun executeGraphGetBinary(url: String, explicitToken: String?): AttachmentDownloadResponse =
        withContext(Dispatchers.IO) {
            var token = try {
                resolveValidToken(explicitToken)
            } catch (e: MicrosoftGraphException) {
                return@withContext AttachmentDownloadResponse(
                    bytes = null,
                    mimeType = "application/octet-stream",
                    httpStatus = e.httpStatus,
                    errorMessage = e.messageEn
                )
            }
            var attempt = 0
            while (true) {
                val request = buildStrictGetRequest(url, token)
                try {
                    httpClient.newCall(request).execute().use { response ->
                        if (response.code == 401 && attempt == 0 && explicitToken.isNullOrBlank()) {
                            attempt++
                            when (val refreshed = oauthManager.refreshAccessToken()) {
                                is OAuthExchangeResult.Success -> {
                                    token = refreshed.session.accessToken
                                    return@use
                                }
                                is OAuthExchangeResult.Error -> {
                                    return@withContext AttachmentDownloadResponse(
                                        bytes = null,
                                        mimeType = "application/octet-stream",
                                        httpStatus = 401,
                                        errorMessage = refreshed.messageEn
                                    )
                                }
                            }
                        } else {
                            val contentType = response.header("Content-Type")
                                ?.substringBefore(';')
                                ?.trim()
                                .orEmpty()
                                .ifBlank { "application/octet-stream" }
                            if (!response.isSuccessful) {
                                return@withContext AttachmentDownloadResponse(
                                    bytes = null,
                                    mimeType = contentType,
                                    httpStatus = response.code,
                                    errorMessage = "HTTP ${response.code}"
                                )
                            }
                            val body = response.body
                            val declaredLength = body?.contentLength() ?: -1L
                            if (declaredLength > MicrosoftGraphClient.DEFAULT_MAX_ATTACHMENT_BYTES) {
                                return@withContext AttachmentDownloadResponse(
                                    bytes = null,
                                    mimeType = contentType,
                                    httpStatus = response.code,
                                    errorMessage = "Attachment exceeds size limit"
                                )
                            }
                            val bytes = body?.bytes()
                            return@withContext AttachmentDownloadResponse(
                                bytes = bytes,
                                mimeType = contentType,
                                httpStatus = response.code
                            )
                        }
                    }
                } catch (e: Exception) {
                    return@withContext AttachmentDownloadResponse(
                        bytes = null,
                        mimeType = "application/octet-stream",
                        httpStatus = 0,
                        errorMessage = e.localizedMessage ?: "Network error"
                    )
                }
            }
            @Suppress("UNREACHABLE_CODE")
            AttachmentDownloadResponse(null, "application/octet-stream", 0, "Unreachable")
        }

    internal fun buildStrictGetRequest(url: String, accessToken: String): Request {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .build()
        check(request.method.equals("GET", ignoreCase = true)) {
            "Read-only violation: Microsoft Graph client permits HTTP GET only, attempted ${request.method}"
        }
        return request
    }

    private fun extractGraphError(rawBody: String): String {
        return try {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message", rawBody.take(120)).orEmpty()
        } catch (_: Exception) {
            rawBody.take(120)
        }
    }

    companion object {
        const val GRAPH_BASE_URL = "https://graph.microsoft.com/v1.0"
    }
}
