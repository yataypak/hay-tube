package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.content.ContentResolver
import android.net.Uri
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.min

/**
 * Native YouTube Data API v3 resumable uploader.
 *
 * The caller owns persistence of sessionUrl and must obtain a fresh access token
 * through YouTubeUploadAuthorization when needed. Never persist OAuth access tokens.
 */
class YouTubeResumableUploader(
    private val resolver: ContentResolver,
    private val accessToken: String,
    private val onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit,
    private val onSessionReady: (sessionUrl: String) -> Unit = {},
) {
    data class Metadata(
        val title: String,
        val description: String = "",
        val tags: List<String> = emptyList(),
        val categoryId: String = "22",
        val privacyStatus: String = "private",
        val madeForKids: Boolean = false,
    )

    data class Result(val videoId: String, val sessionUrl: String)

    @Volatile
    var isCancelled: Boolean = false
        private set

    fun cancel() {
        isCancelled = true
    }

    /**
     * Starts a new session, or resumes an existing session URL.
     * Upload runs synchronously; call it from WorkManager or another background executor.
     */
    fun upload(
        videoUri: Uri,
        mimeType: String,
        metadata: Metadata,
        existingSessionUrl: String? = null,
    ): Result {
        require(accessToken.isNotBlank()) { "YouTube erişim izni bulunamadı." }
        require(mimeType.startsWith("video/") || mimeType == "application/octet-stream") {
            "Seçilen dosya bir video değil."
        }
        require(metadata.title.isNotBlank()) { "Video başlığı boş olamaz." }
        require(metadata.privacyStatus in setOf("private", "unlisted", "public")) {
            "Geçersiz gizlilik seçeneği."
        }

        val total = resolver.openAssetFileDescriptor(videoUri, "r")?.use { it.length }
            ?: throw IllegalArgumentException("Video dosyasının boyutu okunamadı.")
        require(total > 0L) { "Video dosyası boş." }

        val sessionUrl = existingSessionUrl ?: createSession(total, mimeType, metadata)
        onSessionReady(sessionUrl)
        var uploaded = if (existingSessionUrl != null) queryUploadedBytes(sessionUrl, total) else 0L
        val chunkSize = 8L * 1024L * 1024L // 8 MiB, multiple of YouTube's 256 KiB alignment.

        resolver.openInputStream(videoUri).use { input ->
            requireNotNull(input) { "Video dosyası açılamadı." }
            skipFully(input, uploaded)
            while (uploaded < total) {
                check(!isCancelled) { "Yükleme kullanıcı tarafından iptal edildi." }
                val wanted = min(chunkSize, total - uploaded).toInt()
                val chunk = readChunk(input, wanted)
                if (chunk.isEmpty()) throw IllegalStateException("Video okunurken dosya beklenmedik şekilde sona erdi.")

                val start = uploaded
                val end = start + chunk.size - 1
                val response = putChunk(sessionUrl, chunk, start, end, total, mimeType)

                when (response.code) {
                    HttpURLConnection.HTTP_CREATED, HttpURLConnection.HTTP_OK -> {
                        val body = response.body
                        val id = JSONObject(body).optString("id")
                        if (id.isBlank()) throw IllegalStateException("YouTube video kimliği döndürmedi.")
                        uploaded = total
                        onProgress(uploaded, total)
                        return Result(id, sessionUrl)
                    }
                    308 -> {
                        val acceptedEnd = parseRangeEnd(response.rangeHeader)
                        uploaded = if (acceptedEnd == null) 0L else acceptedEnd + 1L
                        onProgress(uploaded, total)
                        // Re-open and seek because the server may have accepted fewer bytes than sent.
                        if (uploaded != end + 1L) {
                            return upload(videoUri, mimeType, metadata, sessionUrl)
                        }
                    }
                    in 500..599 -> {
                        // Ask the server for its authoritative offset before retrying.
                        uploaded = queryUploadedBytes(sessionUrl, total)
                        return upload(videoUri, mimeType, metadata, sessionUrl)
                    }
                    else -> throw IllegalStateException("YouTube yükleme hatası (HTTP ${response.code}): ${response.body.take(500)}")
                }
            }
        }
        throw IllegalStateException("Yükleme tamamlandı ancak YouTube yanıtı alınamadı.")
    }

    private fun createSession(total: Long, mimeType: String, metadata: Metadata): String {
        val snippet = JSONObject()
            .put("title", metadata.title)
            .put("description", metadata.description)
            .put("categoryId", metadata.categoryId)
        if (metadata.tags.isNotEmpty()) {
            val tags = org.json.JSONArray()
            metadata.tags.forEach(tags::put)
            snippet.put("tags", tags)
        }
        val status = JSONObject()
            .put("privacyStatus", metadata.privacyStatus)
            .put("selfDeclaredMadeForKids", metadata.madeForKids)
        val body = JSONObject()
            .put("snippet", snippet)
            .put("status", status)
            .toString()

        val url = URL("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Length", total.toString())
            setRequestProperty("X-Upload-Content-Type", mimeType)
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Yükleme oturumu açılamadı (HTTP $code): ${readResponse(connection).take(500)}")
            }
            return connection.getHeaderField("Location")
                ?: throw IllegalStateException("YouTube yükleme oturumu adresi döndürmedi.")
        } finally {
            connection.disconnect()
        }
    }

    private data class UploadResponse(val code: Int, val rangeHeader: String?, val body: String)

    private fun putChunk(
        sessionUrl: String,
        bytes: ByteArray,
        start: Long,
        end: Long,
        total: Long,
        mimeType: String,
    ): UploadResponse {
        val connection = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 120_000
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", mimeType)
            setRequestProperty("Content-Range", "bytes $start-$end/$total")
        }
        try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            return UploadResponse(code, connection.getHeaderField("Range"), readResponse(connection))
        } finally {
            connection.disconnect()
        }
    }

    private fun queryUploadedBytes(sessionUrl: String, total: Long): Long {
        val connection = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 60_000
            setFixedLengthStreamingMode(0)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Length", "0")
            setRequestProperty("Content-Range", "bytes */$total")
        }
        try {
            connection.outputStream.use { }
            return when (val code = connection.responseCode) {
                308 -> (parseRangeEnd(connection.getHeaderField("Range"))?.plus(1L)) ?: 0L
                HttpURLConnection.HTTP_CREATED, HttpURLConnection.HTTP_OK -> total
                404 -> throw IllegalStateException("YouTube yükleme oturumunun süresi dolmuş. Yüklemeyi yeniden başlatın.")
                else -> throw IllegalStateException("Yükleme durumu alınamadı (HTTP $code): ${readResponse(connection).take(500)}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRangeEnd(range: String?): Long? =
        range?.substringAfterLast('-')?.toLongOrNull()

    private fun readResponse(connection: HttpURLConnection): String {
        val stream = if (connection.responseCode >= 400) connection.errorStream else connection.inputStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun readChunk(input: InputStream, size: Int): ByteArray {
        val buffer = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = input.read(buffer, offset, size - offset)
            if (count < 0) break
            offset += count
        }
        return if (offset == size) buffer else buffer.copyOf(offset)
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (input.read() == -1) throw IllegalStateException("Video dosyasında kaldığı yer bulunamadı.")
                remaining--
            }
        }
    }
}
