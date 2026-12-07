package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.IOException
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
     * Runs synchronously. Call from WorkManager or another background executor.
     * Reopens the document for each acknowledged chunk so a partial server
     * acknowledgement can safely resume from the server's authoritative offset.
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

        val total = resolveVideoLength(videoUri)
        require(total > 0L) {
            "Video dosyasının gerçek boyutu okunamadı. Dosyayı cihazın yerel depolamasına kaydedip yeniden seçin."
        }

        val sessionUrl = existingSessionUrl ?: createSession(total, mimeType, metadata)
        validateSessionUrl(sessionUrl)
        onSessionReady(sessionUrl)

        var uploaded = if (existingSessionUrl != null) queryUploadedBytes(sessionUrl, total) else 0L
        onProgress(uploaded, total)
        val chunkSize = 8 * 1024 * 1024
        var consecutiveRetries = 0

        while (uploaded < total) {
            check(!isCancelled) { "Yükleme kullanıcı tarafından iptal edildi." }

            val chunk = resolver.openInputStream(videoUri)?.use { input ->
                skipFully(input, uploaded)
                readChunk(input, min(chunkSize.toLong(), total - uploaded).toInt())
            } ?: throw IllegalArgumentException("Video dosyası açılamadı.")

            if (chunk.isEmpty()) {
                throw IllegalStateException("Video okunurken dosya beklenmedik şekilde sona erdi.")
            }

            val start = uploaded
            val end = start + chunk.size - 1L
            val response = try {
                putChunk(sessionUrl, chunk, start, end, total, mimeType)
            } catch (error: IOException) {
                if (++consecutiveRetries > MAX_RETRIES) throw error
                uploaded = queryUploadedBytes(sessionUrl, total)
                onProgress(uploaded, total)
                backoff(consecutiveRetries)
                continue
            }

            when (response.code) {
                HttpURLConnection.HTTP_CREATED, HttpURLConnection.HTTP_OK -> {
                    val id = JSONObject(response.body).optString("id")
                    if (id.isBlank()) throw IllegalStateException("YouTube video kimliği döndürmedi.")
                    onProgress(total, total)
                    return Result(id, sessionUrl)
                }
                308 -> {
                    val accepted = parseRangeEnd(response.rangeHeader)?.plus(1L) ?: 0L
                    if (accepted !in 0L..total) {
                        throw IllegalStateException("YouTube geçersiz yükleme konumu bildirdi.")
                    }
                    if (accepted <= uploaded) {
                        if (++consecutiveRetries > MAX_RETRIES) {
                            throw IllegalStateException("YouTube yüklemeyi ilerletmedi. Daha sonra tekrar deneyin.")
                        }
                        backoff(consecutiveRetries)
                    } else {
                        consecutiveRetries = 0
                    }
                    uploaded = accepted
                    onProgress(uploaded, total)
                }
                in 500..599 -> {
                    if (++consecutiveRetries > MAX_RETRIES) {
                        throw IllegalStateException("YouTube sunucusu geçici olarak yanıt vermiyor (HTTP ${response.code}).")
                    }
                    uploaded = queryUploadedBytes(sessionUrl, total)
                    onProgress(uploaded, total)
                    backoff(consecutiveRetries)
                }
                HttpURLConnection.HTTP_UNAUTHORIZED ->
                    throw IllegalStateException("YouTube oturumunun yetkisi sona erdi. Hesabını yeniden yetkilendirip yüklemeyi sürdür.")
                HttpURLConnection.HTTP_NOT_FOUND ->
                    throw IllegalStateException("YouTube yükleme oturumunun süresi dolmuş. Yüklemeyi yeniden başlatın.")
                else ->
                    throw IllegalStateException("YouTube yükleme hatası (HTTP ${response.code}): ${response.body.take(500)}")
            }
        }

        // A completed session is normally returned by the final PUT. Query once
        // to handle a lost final response without creating a duplicate upload.
        val finalState = queryCompletion(sessionUrl, total)
        if (finalState != null) {
            val id = JSONObject(finalState).optString("id")
            if (id.isNotBlank()) {
                onProgress(total, total)
                return Result(id, sessionUrl)
            }
        }
        throw IllegalStateException("Yükleme tamamlandı ancak YouTube video kimliğini döndürmedi.")
    }

    /**
     * Some cloud/photo document providers return UNKNOWN_LENGTH (-1) from
     * AssetFileDescriptor. Fall back to OpenableColumns.SIZE before refusing
     * the upload; the resumable protocol requires an exact Content-Length.
     */
    private fun resolveVideoLength(uri: Uri): Long {
        val descriptorLength = try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        if (descriptorLength > 0L) return descriptorLength

        val reportedSize = try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (column >= 0 && !cursor.isNull(column)) cursor.getLong(column) else -1L
                } else {
                    -1L
                }
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        return reportedSize.takeIf { it > 0L } ?: -1L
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
                308 -> {
                    val accepted = parseRangeEnd(connection.getHeaderField("Range"))?.plus(1L) ?: 0L
                    if (accepted !in 0L..total) {
                        throw IllegalStateException("YouTube geçersiz yükleme konumu bildirdi.")
                    }
                    accepted
                }
                HttpURLConnection.HTTP_CREATED, HttpURLConnection.HTTP_OK -> total
                HttpURLConnection.HTTP_UNAUTHORIZED ->
                    throw IllegalStateException("YouTube oturumunun yetkisi sona erdi. Yeniden yetkilendirme gerekiyor.")
                404 -> throw IllegalStateException("YouTube yükleme oturumunun süresi dolmuş. Yüklemeyi yeniden başlatın.")
                else -> throw IllegalStateException("Yükleme durumu alınamadı (HTTP $code): ${readResponse(connection).take(500)}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun queryCompletion(sessionUrl: String, total: Long): String? {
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
            return when (connection.responseCode) {
                HttpURLConnection.HTTP_CREATED, HttpURLConnection.HTTP_OK -> readResponse(connection)
                308 -> null
                404 -> throw IllegalStateException("YouTube yükleme oturumunun süresi dolmuş. Yüklemeyi yeniden başlatın.")
                else -> null
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun validateSessionUrl(sessionUrl: String) {
        val parsed = URL(sessionUrl)
        require(parsed.protocol == "https" && (parsed.host == "googleapis.com" || parsed.host.endsWith(".googleapis.com"))) {
            "Güvenli olmayan YouTube yükleme oturumu adresi."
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

    private fun backoff(attempt: Int) {
        check(!isCancelled) { "Yükleme kullanıcı tarafından iptal edildi." }
        try {
            Thread.sleep(min(30_000L, 1_000L shl (attempt - 1).coerceAtMost(5)))
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Yükleme işlemi durduruldu.", interrupted)
        }
    }

    private companion object {
        const val MAX_RETRIES = 5
    }
}
