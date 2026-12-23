package com.fossnotes.core.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DriveFileMeta(
    val id: String,
    val name: String,
    val modifiedTimeMs: Long,
    val sizeBytes: Long,
    val appProperties: Map<String, String> = emptyMap(),
) {
    val fossnotesNoteId: String?
        get() = appProperties["fossnotesNoteId"]?.takeIf { it.isNotBlank() }
            ?: name.takeIf { it.endsWith(".fossnote") }?.removeSuffix(".fossnote")

    val fossnotesModifiedAtMs: Long
        get() = appProperties["fossnotesModifiedAt"]?.toLongOrNull() ?: modifiedTimeMs
}

class GoogleDriveUnauthorizedException(message: String) : IOException(message)

class GoogleDriveApiException(val statusCode: Int, message: String) : IOException(message)

/**
 * Pure OkHttp Google Drive REST API v3 client supporting folder lookup/creation,
 * paginated listing, media download, and multipart upload/in-place PATCH update.
 */
class GoogleDriveApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build(),
    private val apiBaseUrl: String = "https://www.googleapis.com/drive/v3",
    private val uploadBaseUrl: String = "https://www.googleapis.com/upload/drive/v3",
) {
    companion object {
        const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        const val DEFAULT_FOLDER_NAME = "FossNotes"
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun fetchUserEmail(accessToken: String): String? {
        val url = "$apiBaseUrl/about".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "user(emailAddress,displayName)")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            checkResponse(resp.code, body, "Verify Google Drive account")
            val root = json.parseToJsonElement(body).jsonObject
            val user = root["user"]?.jsonObject ?: return null
            return user["emailAddress"]?.jsonPrimitive?.content
                ?: user["displayName"]?.jsonPrimitive?.content
        }
    }

    fun findOrCreateFolder(
        accessToken: String,
        folderName: String = DEFAULT_FOLDER_NAME,
        cachedFolderId: String = "",
    ): String {
        if (cachedFolderId.isNotBlank()) {
            val verifyUrl = "$apiBaseUrl/files/$cachedFolderId".toHttpUrl().newBuilder()
                .addQueryParameter("fields", "id,name,trashed,mimeType")
                .build()
            val verifyReq = Request.Builder()
                .url(verifyUrl)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(verifyReq).execute().use { resp ->
                if (resp.code == 401) throw GoogleDriveUnauthorizedException("Google Drive session expired")
                if (resp.isSuccessful) {
                    val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val trashed = obj["trashed"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    val mime = obj["mimeType"]?.jsonPrimitive?.content.orEmpty()
                    if (!trashed && mime == FOLDER_MIME_TYPE) {
                        return cachedFolderId
                    }
                }
            }
        }

        val escapedName = folderName.replace("'", "\\'")
        val query = "mimeType='$FOLDER_MIME_TYPE' and name='$escapedName' and trashed=false"
        val searchUrl = "$apiBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "10")
            .build()
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(searchReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            checkResponse(resp.code, body, "Search FossNotes Drive folder")
            val files = json.parseToJsonElement(body).jsonObject["files"]?.jsonArray
            val existingId = files?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
            if (!existingId.isNullOrBlank()) return existingId
        }

        val createMeta = buildJsonObject {
            put("name", folderName)
            put("mimeType", FOLDER_MIME_TYPE)
        }.toString()
        val createReq = Request.Builder()
            .url("$apiBaseUrl/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(createMeta.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            checkResponse(resp.code, body, "Create FossNotes Drive folder")
            return json.parseToJsonElement(body).jsonObject["id"]?.jsonPrimitive?.content
                ?: throw GoogleDriveApiException(resp.code, "Drive did not return folder ID")
        }
    }

    fun listFilesInFolder(accessToken: String, folderId: String): List<DriveFileMeta> {
        val all = ArrayList<DriveFileMeta>()
        var pageToken: String? = null
        do {
            val urlBuilder = "$apiBaseUrl/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", "'$folderId' in parents and trashed=false")
                .addQueryParameter("spaces", "drive")
                .addQueryParameter("fields", "nextPageToken,files(id,name,modifiedTime,size,appProperties)")
                .addQueryParameter("pageSize", "200")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                checkResponse(resp.code, body, "List Drive files")
                val root = json.parseToJsonElement(body).jsonObject
                pageToken = root["nextPageToken"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                val filesArr = root["files"]?.jsonArray
                if (filesArr != null) {
                    for (el in filesArr) {
                        val obj = el.jsonObject
                        val id = obj["id"]?.jsonPrimitive?.content ?: continue
                        val name = obj["name"]?.jsonPrimitive?.content ?: continue
                        val modStr = obj["modifiedTime"]?.jsonPrimitive?.content.orEmpty()
                        val modMs = parseRfc3339Millis(modStr)
                        val sizeBytes = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        val props = obj["appProperties"]?.jsonObject?.let { extractStringMap(it) }.orEmpty()
                        all.add(DriveFileMeta(id, name, modMs, sizeBytes, props))
                    }
                }
            }
        } while (!pageToken.isNullOrBlank())
        return all
    }

    fun downloadFile(accessToken: String, fileId: String): ByteArray {
        val url = "$apiBaseUrl/files/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("alt", "media")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                checkResponse(resp.code, errBody, "Download Drive file")
            }
            return resp.body?.bytes() ?: ByteArray(0)
        }
    }

    /**
     * Uploads a new file (POST) or overwrites an existing Drive file in place (PATCH)
     * using Google Drive v3 `uploadType=multipart`.
     */
    fun uploadOrUpdateFile(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        fileName: String,
        mimeType: String,
        contentBytes: ByteArray,
        appProperties: Map<String, String> = emptyMap(),
    ): DriveFileMeta {
        val isUpdate = !existingFileId.isNullOrBlank()
        val metaJson = buildJsonObject {
            put("name", fileName)
            if (!isUpdate) {
                put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(folderId)) })
            }
            if (appProperties.isNotEmpty()) {
                put(
                    "appProperties",
                    buildJsonObject {
                        for ((k, v) in appProperties) put(k, v)
                    },
                )
            }
        }.toString()

        val boundary = "fossnotes_boundary_${UUID.randomUUID().toString().replace("-", "")}"
        val bodyBytes = buildMultipartRelatedBody(
            boundary = boundary,
            metadataJson = metaJson,
            contentMimeType = mimeType,
            contentBytes = contentBytes,
        )
        val requestBody = bodyBytes.toRequestBody("multipart/related; boundary=$boundary".toMediaType())

        val url = if (isUpdate) {
            "$uploadBaseUrl/files/$existingFileId".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,size,appProperties")
                .build()
        } else {
            "$uploadBaseUrl/files".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,size,appProperties")
                .build()
        }

        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
        if (isUpdate) {
            builder.patch(requestBody)
        } else {
            builder.post(requestBody)
        }

        httpClient.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            checkResponse(resp.code, body, if (isUpdate) "Update Drive file $fileName" else "Upload Drive file $fileName")
            val obj = json.parseToJsonElement(body).jsonObject
            return DriveFileMeta(
                id = obj["id"]?.jsonPrimitive?.content ?: existingFileId.orEmpty(),
                name = obj["name"]?.jsonPrimitive?.content ?: fileName,
                modifiedTimeMs = parseRfc3339Millis(obj["modifiedTime"]?.jsonPrimitive?.content.orEmpty()),
                sizeBytes = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: contentBytes.size.toLong(),
                appProperties = obj["appProperties"]?.jsonObject?.let { extractStringMap(it) } ?: appProperties,
            )
        }
    }

    private fun buildMultipartRelatedBody(
        boundary: String,
        metadataJson: String,
        contentMimeType: String,
        contentBytes: ByteArray,
    ): ByteArray {
        val baos = ByteArrayOutputStream(metadataJson.length + contentBytes.size + 256)
        baos.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
        baos.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
        baos.write(metadataJson.toByteArray(Charsets.UTF_8))
        baos.write("\r\n--$boundary\r\n".toByteArray(Charsets.UTF_8))
        baos.write("Content-Type: $contentMimeType\r\n\r\n".toByteArray(Charsets.UTF_8))
        baos.write(contentBytes)
        baos.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        return baos.toByteArray()
    }

    private fun extractStringMap(obj: JsonObject): Map<String, String> =
        obj.mapValues { (_, v) -> v.jsonPrimitive.content }

    private fun parseRfc3339Millis(raw: String): Long =
        if (raw.isBlank()) 0L else runCatching { Instant.parse(raw).toEpochMilli() }.getOrDefault(0L)

    private fun checkResponse(code: Int, body: String, action: String) {
        if (code in 200..299) return
        val extracted = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull()
        val msg = extracted ?: body.take(200).ifBlank { "HTTP $code" }
        if (code == 401) {
            throw GoogleDriveUnauthorizedException("Google Drive authorization expired: $msg")
        }
        throw GoogleDriveApiException(code, "$action failed ($code): $msg")
    }
}
