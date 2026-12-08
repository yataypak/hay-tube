package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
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
import java.util.concurrent.atomic.AtomicReference

private val privacyOptions = listOf(
    "Özel" to "private",
    "Liste dışı" to "unlisted",
    "Herkese açık" to "public",
)

/**
 * Native video upload UI. Upload work runs off the main thread; OAuth tokens
 * remain in memory only and are never written to preferences or disk.
 */
@Composable
fun YouTubeUploadDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var videoUri by remember { mutableStateOf<Uri?>(null) }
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
    var progress by remember { mutableStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    val uploaderRef = remember { AtomicReference<YouTubeResumableUploader?>(null) }
    val thumbnailRef = remember { AtomicReference<Uri?>(null) }
    val pendingUpload = remember { AtomicReference<Triple<Uri, String, YouTubeResumableUploader.Metadata>?>(null) }

    fun startUpload(token: String) {
        val pending = pendingUpload.get() ?: return
        val uploader = YouTubeResumableUploader(
            resolver = context.contentResolver,
            accessToken = token,
            onProgress = { sent, total ->
                mainHandler.post {
                    progress = (sent.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                    progressLabel = "${(progress * 100).toInt()}% yüklendi"
                }
            },
        )
        uploaderRef.set(uploader)
        Thread({
            try {
                val result = uploader.upload(pending.first, pending.second, pending.third)
                val selectedThumbnail = thumbnailRef.get()
                if (selectedThumbnail != null) {
                    mainHandler.post { progressLabel = "Video yüklendi, küçük resim gönderiliyor…" }
                    try {
                        YouTubeThumbnailUploader(context.contentResolver, token).upload(result.videoId, selectedThumbnail)
                    } catch (thumbnailFailure: Exception) {
                        throw IllegalStateException(
                            "Video yüklendi (kimlik: ${result.videoId}) ancak küçük resim yüklenemedi: ${thumbnailFailure.message}",
                            thumbnailFailure,
                        )
                    }
                }
                mainHandler.post {
                    uploading = false
                    cancelling = false
                    completed = true
                    progress = 1f
                    progressLabel = if (selectedThumbnail != null) {
                        "Video ve küçük resim yüklendi. Video kimliği: ${result.videoId}"
                    } else {
                        "Video yüklendi. Video kimliği: ${result.videoId}"
                    }
                }
            } catch (failure: Exception) {
                mainHandler.post {
                    uploading = false
                    cancelling = false
                    error = failure.message ?: "Video yüklenirken bilinmeyen bir hata oluştu."
                }
            }
        }, "HayTube-YouTube-Upload").start()
    }

    val authorizationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            try {
                val token = YouTubeUploadAuthorization.readAuthorizationResult(context, result.data)
                startUpload(token)
            } catch (failure: Exception) {
                uploading = false
                cancelling = false
                error = failure.message ?: "YouTube yetkilendirmesi tamamlanamadı."
            }
        } else {
            uploading = false
            cancelling = false
            error = "YouTube yükleme izni verilmedi."
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Some document providers grant a temporary but still usable URI.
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
                // Temporary read grants remain usable for this upload.
            }
            thumbnailName = uri.lastPathSegment?.substringAfterLast('/') ?: "Küçük resim seçildi"
            thumbnailRef.set(uri)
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
                if (uploading || completed) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(progressLabel, style = MaterialTheme.typography.bodySmall)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (completed) Text("Yükleme tamamlandı.", color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            if (completed) {
                TextButton(onClick = onDismiss) { Text("Kapat") }
            } else if (uploading) {
                TextButton(onClick = {
                    if (!cancelling) {
                        cancelling = true
                        uploaderRef.get()?.cancel()
                        error = "Yükleme durduruluyor; devam eden ağ isteğinin güvenle bitmesi bekleniyor."
                    }
                }, enabled = !cancelling) { Text(if (cancelling) "İptal ediliyor…" else "İptal et") }
            } else {
                Button(
                    enabled = videoUri != null && title.isNotBlank() && activity != null,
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
                        thumbnailRef.set(thumbnailUri)
                        uploading = true
                        error = null
                        val host = activity
                        if (host == null) {
                            uploading = false
                            cancelling = false
                            error = "Bu ekranda Google yetkilendirmesi başlatılamadı."
                        } else {
                            YouTubeUploadAuthorization.request(
                                host,
                                authorizationLauncher,
                                onAuthorized = ::startUpload,
                                onError = { failure ->
                                    uploading = false
                                    cancelling = false
                                    error = failure.message ?: "YouTube yetkilendirmesi başarısız."
                                },
                            )
                        }
                    },
                ) { Text("YouTube'a yükle") }
            }
        },
        dismissButton = {
            if (!uploading && !completed) TextButton(onClick = onDismiss) { Text("Vazgeç") }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
