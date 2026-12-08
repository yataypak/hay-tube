package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.concurrent.TimeUnit
import java.util.UUID
import org.json.JSONArray
import java.util.concurrent.atomic.AtomicReference

private val privacyOptions = listOf(
    "Özel" to "private",
    "Liste dışı" to "unlisted",
    "Herkese açık" to "public",
)

/**
 * Native video upload UI. WorkManager keeps uploads alive outside this screen;
 * OAuth access tokens are reacquired from the selected account; resumable session URLs and
 * upload state are stored in encrypted app storage.
 */
@Composable
fun YouTubeUploadDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoUriPersisted by remember { mutableStateOf(false) }
    var queued by remember { mutableStateOf(false) }
    var thumbnailUri by remember { mutableStateOf<Uri?>(null) }
    var thumbnailName by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var mimeType by remember { mutableStateOf("video/mp4") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("private") }
    var privacyMenu by remember { mutableStateOf(false) }
    var madeForKids by remember { mutableStateOf(false) }
    var progressLabel by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    val pendingUpload = remember { AtomicReference<Triple<Uri, String, YouTubeResumableUploader.Metadata>?>(null) }

    fun startUpload(externalAccountId: String? = null, expectedChannelId: String? = null) {
        val pending = pendingUpload.get() ?: return
        val selectedVideo = videoUri ?: return
        val jobId = UUID.randomUUID().toString()
        try {
            val tagArray = JSONArray()
            pending.third.tags.forEach(tagArray::put)
            val input = androidx.work.Data.Builder()
                .putString(YouTubeUploadWorker.KEY_JOB_ID, jobId)
                .putString(YouTubeUploadWorker.KEY_EXTERNAL_ACCOUNT_ID, externalAccountId)
                .putString(YouTubeUploadWorker.KEY_EXPECTED_CHANNEL_ID, expectedChannelId)
                .putString(YouTubeUploadWorker.KEY_VIDEO_URI, selectedVideo.toString())
                .putString(YouTubeUploadWorker.KEY_THUMBNAIL_URI, thumbnailUri?.toString())
                .putString(YouTubeUploadWorker.KEY_MIME_TYPE, pending.second)
                .putString(YouTubeUploadWorker.KEY_TITLE, pending.third.title)
                .putString(YouTubeUploadWorker.KEY_DESCRIPTION, pending.third.description)
                .putString(YouTubeUploadWorker.KEY_TAGS, tagArray.toString())
                .putString(YouTubeUploadWorker.KEY_PRIVACY, pending.third.privacyStatus)
                .putBoolean(YouTubeUploadWorker.KEY_KIDS, pending.third.madeForKids)
                .build()
            val request = OneTimeWorkRequestBuilder<YouTubeUploadWorker>()
                .setInputData(input)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag("haytube-youtube-upload")
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "haytube-youtube-upload-$jobId", ExistingWorkPolicy.KEEP, request,
            )
            uploading = false
            queued = true
            progressLabel = "Yükleme arka planda başladı. İlerlemeyi bildirimlerden takip edebilirsin."
            error = null
        } catch (failure: Exception) {
            uploading = false
            error = failure.message ?: "Arka plan yüklemesi başlatılamadı."
        }
    }
    val authorizationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            try {
                YouTubeUploadAuthorization.readAuthorizationResult(context, result.data)
                startUpload()
            } catch (failure: Exception) {
                uploading = false
                error = failure.message ?: "YouTube yetkilendirmesi tamamlanamadı."
            }
        } else {
            uploading = false
            error = "YouTube yükleme izni verilmedi."
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            videoUriPersisted = false
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                videoUriPersisted = true
            } catch (_: SecurityException) {
                videoUriPersisted = false
                videoUri = null
                error = "Bu dosya sağlayıcısı kalıcı erişim izni vermedi. Videoyu cihazın yerel galerisine kaydedip yeniden seç."
                return@rememberLauncherForActivityResult
            }
            mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
                }.orEmpty()
            if (title.isBlank()) title = fileName.substringBeforeLast('.', fileName)
            error = null
        }
    }

    val thumbnailPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            thumbnailUri = uri
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                thumbnailUri = null
                thumbnailName = ""
                error = "Küçük resim için kalıcı dosya erişimi alınamadı. İstersen küçük resimsiz devam edebilirsin."
                return@rememberLauncherForActivityResult
            }
            thumbnailName = uri.lastPathSegment?.substringAfterLast('/') ?: "Küçük resim seçildi"
            error = null
        }
    }

    AlertDialog(
        onDismissRequest = { if (!uploading) onDismiss() },
        title = { Text("YouTube'a video yükle") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { if (!uploading) filePicker.launch(arrayOf("video/*")) },
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (fileName.isBlank()) "Galeriden video seç" else fileName)
                }
                OutlinedButton(
                    onClick = { if (!uploading) thumbnailPicker.launch(arrayOf("image/jpeg", "image/png")) },
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (thumbnailName.isBlank()) "İsteğe bağlı küçük resim seç (JPG/PNG)" else "Küçük resim: $thumbnailName")
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Video başlığı") },
                    enabled = !uploading,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Açıklama") },
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Etiketler (virgülle ayır)") },
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Column {
                    OutlinedButton(onClick = { privacyMenu = true }, enabled = !uploading) {
                        Text("Gizlilik: ${privacyOptions.first { it.second == privacy }.first}")
                    }
                    DropdownMenu(expanded = privacyMenu, onDismissRequest = { privacyMenu = false }) {
                        privacyOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.first) },
                                onClick = { privacy = option.second; privacyMenu = false },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = madeForKids, onCheckedChange = { madeForKids = it }, enabled = !uploading)
                    Text("Çocuklara özel içerik")
                }
                if (uploading || queued || completed) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(progressLabel, style = MaterialTheme.typography.bodySmall)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (completed) Text("Yükleme tamamlandı.", color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            if (queued || completed) {
                TextButton(onClick = onDismiss) { Text("Kapat") }
            } else if (uploading) {
                TextButton(onClick = onDismiss) { Text("Arka planda sürdür") }
            } else {
                Button(
                    enabled = videoUri != null && videoUriPersisted && title.isNotBlank() && activity != null,
                    onClick = {
                        val uri = videoUri ?: return@Button
                        val metadata = YouTubeResumableUploader.Metadata(
                            title = title.trim(),
                            description = description,
                            tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                            privacyStatus = privacy,
                            madeForKids = madeForKids,
                        )
                        pendingUpload.set(Triple(uri, mimeType, metadata))
                        uploading = true
                        error = null
                        val host = activity
                        if (host == null) {
                            uploading = false
                            error = "Bu ekranda Google yetkilendirmesi başlatılamadı."
                        } else {
                            // External Google/GmsCore sessions carry a stable account handle.
                            // Pass that handle to WorkManager so the background upload cannot
                            // silently switch to a different Google account.
                            val externalAccountId = YouTubeUploadAuthorization.selectedExternalAccountId()
                            if (!externalAccountId.isNullOrBlank()) {
                                val expectedChannelId = YouTubeUploadAuthorization.selectedExternalAccountChannelId()
                                if (expectedChannelId.isNullOrBlank()) {
                                    uploading = false
                                    error = "Google hesabı girişin hazır; ancak YouTube'un yükleme API'si için gerçek kanal kimliği henüz güvenilir biçimde eşleştirilemiyor. Yanlış kanala video göndermemek için bu hesapla yükleme şimdilik kapalı. Mevcut cihaz koduyla giriş yapan hesaplarda yükleme kullanılabilir."
                                } else {
                                    // Worker verifies its actual upload token against this exact channel.
                                    startUpload(externalAccountId, expectedChannelId)
                                }
                            } else {
                                // Preserve the existing authorization path for legacy
                                // YouTube device-code accounts.
                                YouTubeUploadAuthorization.request(
                                    host,
                                    authorizationLauncher,
                                    onAuthorized = { startUpload() },
                                    onError = { failure ->
                                        uploading = false
                                        error = failure.message ?: "YouTube yetkilendirmesi başarısız."
                                    },
                                )
                            }
                        }
                    },
                ) { Text("YouTube'a yükle") }
            }
        },
        dismissButton = {
            if (!uploading && !queued && !completed) TextButton(onClick = onDismiss) { Text("Vazgeç") }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
