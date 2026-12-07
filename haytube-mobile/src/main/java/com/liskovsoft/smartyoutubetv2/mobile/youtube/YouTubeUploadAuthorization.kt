package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

/**
 * Requests the narrow YouTube Data API permission only when the user starts an upload.
 *
 * The access token is intentionally returned to the caller and is not persisted here.
 * Callers must keep it in memory and reacquire it through [request] when it expires.
 */
object YouTubeUploadAuthorization {
    const val UPLOAD_SCOPE = "https://www.googleapis.com/auth/youtube.upload"

    fun request(
        activity: Activity,
        resolutionLauncher: ActivityResultLauncher<IntentSenderRequest>,
        onAuthorized: (String) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(UPLOAD_SCOPE)))
            .build()

        Identity.getAuthorizationClient(activity)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent == null) {
                        onError(IllegalStateException("Google yetkilendirme isteği tamamlanamadı."))
                    } else {
                        resolutionLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    }
                } else {
                    val token = result.accessToken
                    if (token.isNullOrBlank()) {
                        onError(IllegalStateException("YouTube yükleme yetkisi için erişim anahtarı alınamadı."))
                    } else {
                        onAuthorized(token)
                    }
                }
            }
            .addOnFailureListener { error ->
                onError(error)
            }
    }

    /** Call from the StartIntentSenderForResult launcher callback after user consent. */
    fun readAuthorizationResult(context: Context, data: Intent?): String {
        val result = Identity.getAuthorizationClient(context)
            .getAuthorizationResultFromIntent(data)
        return result.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("YouTube yükleme izni verilmedi veya erişim anahtarı alınamadı.")
    }
}
