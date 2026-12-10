package com.mycollections.app.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DriveFileMeta(
    val id: String,
    val name: String,
    val modifiedTime: String?
)

class DriveAuthExpiredException : IOException("Google Drive token expired (401)")
class DriveApiException(val code: Int, message: String) : IOException(message)

/**
 * Lightweight Google Drive REST API v3 client using OkHttp.
 * Stores files in the VISIBLE folder `My Drive/MyCollections/` (`collections.json` & `collections.csv`),
 * never in hidden `appDataFolder`.
 */
class GoogleDriveApi(
    private val httpClient: OkHttpClient = defaultClient()
) {
    companion object {
        const val FOLDER_NAME = "MyCollections"
        const val JSON_FILE_NAME = "collections.json"
        const val CSV_FILE_NAME = "collections.csv"

        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val JSON_MIME = "application/json; charset=utf-8"

        private val json = Json { ignoreUnknownKeys = true }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    @Serializable
    private data class FileListResponse(
        val files: List<FileItemDto> = emptyList()
    )

    @Serializable
    private data class FileItemDto(
        val id: String = "",
        val name: String = "",
        val modifiedTime: String? = null
    )

    suspend fun findOrCreateMyCollectionsFolder(accessToken: String): String = withContext(Dispatchers.IO) {
        val query = "name = '$FOLDER_NAME' and mimeType = '$FOLDER_MIME' and 'root' in parents and trashed = false"
        val existing = queryFiles(accessToken, query).firstOrNull()
        if (existing != null) {
            return@withContext existing.id
        }

        val metadata = buildJsonObject {
            put("name", FOLDER_NAME)
            put("mimeType", FOLDER_MIME)
            putJsonArray("parents") { add(kotlinx.serialization.json.JsonPrimitive("root")) }
        }.toString()

        val request = Request.Builder()
            .url("$DRIVE_FILES_URL?fields=id,name,modifiedTime")
            .header("Authorization", "Bearer $accessToken")
            .post(metadata.toRequestBody(JSON_MIME.toMediaType()))
            .build()

        executeForMeta(request).id
    }

    suspend fun findFileInFolder(
        accessToken: String,
        folderId: String,
        fileName: String
    ): DriveFileMeta? = withContext(Dispatchers.IO) {
        val safeName = fileName.replace("'", "\\'")
        val query = "name = '$safeName' and '$folderId' in parents and trashed = false"
        queryFiles(accessToken, query).firstOrNull()
    }

    suspend fun downloadFileText(accessToken: String, fileId: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$DRIVE_FILES_URL/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            checkResponseCode(response.code, response.body?.string()) { bodyText ->
                return@withContext bodyText
            }
        }
    }

    suspend fun uploadTextFile(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        fileName: String,
        mimeType: String,
        content: String
    ): DriveFileMeta = withContext(Dispatchers.IO) {
        if (!existingFileId.isNullOrBlank()) {
            val request = Request.Builder()
                .url("$DRIVE_UPLOAD_URL/$existingFileId?uploadType=media&fields=id,name,modifiedTime")
                .header("Authorization", "Bearer $accessToken")
                .patch(content.toRequestBody(mimeType.toMediaType()))
                .build()
            return@withContext executeForMeta(request)
        }

        val boundary = "mycollections_${UUID.randomUUID().toString().replace("-", "")}"
        val metadataJson = buildJsonObject {
            put("name", fileName)
            put("mimeType", mimeType.substringBefore(';'))
            putJsonArray("parents") { add(kotlinx.serialization.json.JsonPrimitive(folderId)) }
        }.toString()

        val multipartPayload = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadataJson).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(mimeType).append("\r\n\r\n")
            append(content).append("\r\n")
            append("--").append(boundary).append("--")
        }

        val request = Request.Builder()
            .url("$DRIVE_UPLOAD_URL?uploadType=multipart&fields=id,name,modifiedTime")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartPayload.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()

        executeForMeta(request)
    }

    private fun queryFiles(accessToken: String, query: String): List<DriveFileMeta> {
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name,modifiedTime)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "10")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            checkResponseCode(response.code, body) {
                val parsed = json.decodeFromString<FileListResponse>(body)
                return parsed.files.map { DriveFileMeta(it.id, it.name, it.modifiedTime) }
            }
        }
    }

    private fun executeForMeta(request: Request): DriveFileMeta {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            checkResponseCode(response.code, body) {
                val dto = json.decodeFromString<FileItemDto>(body)
                return DriveFileMeta(dto.id, dto.name, dto.modifiedTime)
            }
        }
    }

    private inline fun <T> checkResponseCode(code: Int, body: String?, onSuccess: (String) -> T): T {
        if (code == 401) {
            throw DriveAuthExpiredException()
        }
        if (code !in 200..299) {
            throw DriveApiException(code, "Google Drive API 錯誤 ($code)：${body?.take(240).orEmpty()}")
        }
        return onSuccess(body.orEmpty())
    }
}
