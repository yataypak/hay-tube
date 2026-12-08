package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.json.JSONArray
import java.io.IOException

/**
 * Process-death-safe upload worker. WorkManager owns scheduling and retries;
 * OAuth access tokens are reacquired from the bound account; resumable session URLs and
 * upload state stay in the encrypted vault.
 */
class YouTubeUploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {

    @Volatile private var activeUploader: YouTubeResumableUploader? = null

    override fun onStopped() {
        activeUploader?.cancel()
        super.onStopped()
    }

    override fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        // Never fall back to a previously cached short-lived access token.
        // If the system authenticator cannot refresh it, stop and ask the user
        // to reopen HayTube and complete authorization instead of retrying stale credentials.
        val externalAccountId = inputData.getString(KEY_EXTERNAL_ACCOUNT_ID)
        var token = runCatching { acquireUploadToken(externalAccountId) }.getOrElse { error ->
            return fail(error.message ?: "YouTube izni yenilenemedi. HayTube'yu açıp yeniden yetkilendirin.")
        }        if (!externalAccountId.isNullOrBlank()) {
            val expectedChannelId = inputData.getString(KEY_EXPECTED_CHANNEL_ID)
                ?: return fail("HayTube'da seçili YouTube kanalı doğrulanamadı. Yükleme durduruldu.")
            try {
                // Validate the same fresh token that will be used by videos.insert.
                YouTubeUploadAuthorization.verifyExternalUploadChannel(token, expectedChannelId)
            } catch (error: Exception) {
                return fail(error.message ?: "YouTube kanalı doğrulanamadı. Yükleme durduruldu.")
            }
        }
        val videoUri = inputData.getString(KEY_VIDEO_URI)?.let(Uri::parse)
            ?: return Result.failure()
        val mimeType = inputData.getString(KEY_MIME_TYPE) ?: "video/mp4"
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val description = inputData.getString(KEY_DESCRIPTION).orEmpty()
        val tags = runCatching {
            val array = JSONArray(inputData.getString(KEY_TAGS) ?: "[]")
            (0 until array.length()).map { array.getString(it) }
        }.getOrDefault(emptyList())
        val privacy = inputData.getString(KEY_PRIVACY) ?: "private"
        val madeForKids = inputData.getBoolean(KEY_KIDS, false)
        val thumbnailUri = inputData.getString(KEY_THUMBNAIL_URI)?.let(Uri::parse)

        return try {
            setForegroundAsync(createForegroundInfo(0, "Yükleme hazırlanıyor…")).get()
            var videoId = YouTubeUploadVault.get(applicationContext, YouTubeUploadVault.videoKey(jobId))
            if (videoId.isNullOrBlank()) {
                var result: YouTubeResumableUploader.Result? = null
                var sessionUrl = YouTubeUploadVault.get(
                    applicationContext,
                    YouTubeUploadVault.sessionKey(jobId),
                )
                var authRefreshAttempted = false
                while (result == null) {
                    val uploader = YouTubeResumableUploader(
                        resolver = applicationContext.contentResolver,
                        accessToken = token,
                        onProgress = { sent, total ->
                            val percent = if (total > 0) (sent * 100 / total).toInt() else 0
                            setProgressAsync(workDataOf(KEY_PROGRESS to percent))
                            setForegroundAsync(createForegroundInfo(percent, "Video yükleniyor…"))
                        },
                        onSessionReady = { session ->
                            sessionUrl = session
                            YouTubeUploadVault.put(
                                applicationContext,
                                YouTubeUploadVault.sessionKey(jobId),
                                session,
                            )
                        },
                    )
                    activeUploader = uploader
                    try {
                        result = uploader.upload(
                            videoUri = videoUri,
                            mimeType = mimeType,
                            metadata = YouTubeResumableUploader.Metadata(
                                title = title,
                                description = description,
                                tags = tags,
                                privacyStatus = privacy,
                                madeForKids = madeForKids,
                            ),
                            existingSessionUrl = sessionUrl,
                        )
                    } catch (error: IllegalStateException) {
                        if (authRefreshAttempted || !isAuthorizationExpired(error)) throw error
                        // Keep the same resumable session and the original Google account.
                        // The uploader queries YouTube's acknowledged byte range on resume.
                        authRefreshAttempted = true
                        token = acquireUploadToken(externalAccountId)
                    } finally {
                        activeUploader = null
                    }
                }
                videoId = result!!.videoId
                YouTubeUploadVault.put(applicationContext, YouTubeUploadVault.videoKey(jobId), videoId)
            }

            if (thumbnailUri != null) {
                setForegroundAsync(createForegroundInfo(100, "Küçük resim yükleniyor…")).get()
                try {
                    YouTubeThumbnailUploader(applicationContext.contentResolver, token)
                        .upload(videoId!!, thumbnailUri)
                } catch (error: IllegalStateException) {
                    if (!isAuthorizationExpired(error)) throw error
                    // The video is already created; refresh the same account's token
                    // and retry only the thumbnail operation once.
                    token = acquireUploadToken(externalAccountId)
                    YouTubeThumbnailUploader(applicationContext.contentResolver, token)
                        .upload(videoId!!, thumbnailUri)
                }
            }

            YouTubeUploadVault.clearJob(applicationContext, jobId)
            postResultNotification("Video yüklendi", "YouTube video kimliği: $videoId")
            Result.success(workDataOf(KEY_VIDEO_ID to videoId))
        } catch (error: SecurityException) {
            fail(error.message ?: "Video dosyasına erişim izni kayboldu.")
        } catch (error: IllegalStateException) {
            // Auth/session failures need user action. Preserve the resumable session.
            fail(error.message ?: "Yükleme tamamlanamadı.")
        } catch (error: IOException) {
            if (runAttemptCount < MAX_RETRIES) Result.retry()
            else fail(error.message ?: "Ağ bağlantısı kurulamadı.")
        } catch (error: Exception) {
            fail(error.message ?: "Video yüklenemedi.")
        }
    }

    private fun acquireUploadToken(externalAccountId: String?): String =
        YouTubeUploadAuthorization.acquireTokenForWorker(applicationContext, externalAccountId)

    private fun isAuthorizationExpired(error: IllegalStateException): Boolean {
        val message = error.message.orEmpty().lowercase()
        return message.contains("yetkisi sona erdi") ||
            message.contains("yeniden yetkilendirme") ||
            message.contains("http 401") ||
            message.contains("unauthorized") ||
            message.contains("authorization expired") ||
            message.contains("invalid credentials")
    }

    private fun fail(message: String): Result {
        postResultNotification("YouTube yüklemesi durdu", message)
        return Result.failure(workDataOf(KEY_ERROR to message))
    }

    private fun postResultNotification(title: String, message: String) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "HayTube video yüklemeleri", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        manager.notify(NOTIFICATION_ID + 1, notification)
    }

    private fun createForegroundInfo(progress: Int, message: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "HayTube video yüklemeleri", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("HayTube · YouTube yüklemesi")
            .setContentText(message)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_EXTERNAL_ACCOUNT_ID = "external_account_id"
        const val KEY_EXPECTED_CHANNEL_ID = "expected_channel_id"
        const val KEY_VIDEO_URI = "video_uri"
        const val KEY_THUMBNAIL_URI = "thumbnail_uri"
        const val KEY_MIME_TYPE = "mime_type"
        const val KEY_TITLE = "title"
        const val KEY_DESCRIPTION = "description"
        const val KEY_TAGS = "tags"
        const val KEY_PRIVACY = "privacy"
        const val KEY_KIDS = "kids"
        const val KEY_PROGRESS = "progress"
        const val KEY_VIDEO_ID = "video_id"
        const val KEY_ERROR = "error"
        const val CHANNEL_ID = "haytube_uploads"
        const val NOTIFICATION_ID = 7412
        const val MAX_RETRIES = 5
    }
}
