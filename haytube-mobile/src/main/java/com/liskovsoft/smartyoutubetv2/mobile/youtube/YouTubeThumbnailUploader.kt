package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.content.ContentResolver
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Uploads an optional custom thumbnail after the video has been created.
 * The access token is held in memory only and is never persisted.
 */
class YouTubeThumbnailUploader(
    private val resolver: ContentResolver,
    private val accessToken: String,
) {
    fun upload(videoId: String, imageUri: Uri) {
        require(videoId.isNotBlank()) { "YouTube video kimliği bulunamadı." }
        require(accessToken.isNotBlank()) { "YouTube erişim izni bulunamadı." }

        val mimeType = resolver.getType(imageUri)
            ?: throw IllegalArgumentException("Küçük resmin dosya türü belirlenemedi.")
        require(mimeType == "image/jpeg" || mimeType == "image/png") {
            "Küçük resim JPG veya PNG biçiminde olmalıdır."
        }

        val bytes = resolver.openInputStream(imageUri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Küçük resim dosyası açılamadı.")
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES) {
            "Küçük resim boş olamaz ve 2 MB boyutunu aşmamalıdır."
        }

        val encodedId = URLEncoder.encode(videoId, "UTF-8")
        val connection = (URL("https://www.googleapis.com/upload/youtube/v3/thumbnails/set?videoId=$encodedId")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 60_000
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", mimeType)
        }

        try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val stream = connection.errorStream ?: connection.inputStream
                val detail = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw IllegalStateException("YouTube küçük resim yükleme hatası (HTTP $code): ${detail.take(400)}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val MAX_BYTES = 2 * 1024 * 1024
    }
}
