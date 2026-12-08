package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount
import com.liskovsoft.youtubeapi.service.YouTubeSignInService
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Requests the narrow YouTube Data API permission only when the user starts an upload.
 *
 * The access token is intentionally returned to the caller and is never persisted.
 * Background upload workers reacquire it from the same selected account when required.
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

    /**
     * Refreshes the short-lived access token without opening an Activity.
     * A background worker cannot complete an interactive consent screen, so
     * callers must report that the user needs to reopen the app if resolution
     * is required.
     */
    /** Returns the stable Google account handle only when the selected YouTube channel
     * is backed by the external Google/GmsCore provider. The handle is not a secret.
     */
    fun selectedExternalAccountId(): String? {
        val selected = MediaServiceManager.instance().getSelectedAccount() as? YouTubeAccount
            ?: return null
        return if (selected.usesExternalOAuth()) selected.externalAccountId else null
    }

    /**
     * Counts the locally imported YouTube channel profiles belonging to the selected
     * external Google account. YouTube Data API uploads are account-authorized and do
     * not accept HayTube's internal pageIdToken as a channel selector.
     */
    fun selectedExternalAccountChannelCount(): Int {
        val selected = MediaServiceManager.instance().getSelectedAccount() as? YouTubeAccount
            ?: return 0
        if (!selected.usesExternalOAuth()) return 0

        var count = 0
        MediaServiceManager.instance().loadAccounts { accounts ->
            count = accounts.count { account ->
                account is YouTubeAccount &&
                    account.usesExternalOAuth() &&
                    account.externalAccountId == selected.externalAccountId
            }
        }
        return count
    }

    /** Returns the selected channel's page ID from HayTube's account identity. */
    fun selectedExternalAccountChannelId(): String? {
        val selected = MediaServiceManager.instance().getSelectedAccount() as? YouTubeAccount ?: return null
        if (!selected.usesExternalOAuth()) return null
        return runCatching { selected.pageIdToken?.takeIf { it.isNotBlank() } }.getOrNull()
    }

    /** Confirms that the actual upload token resolves to HayTube's selected channel. */
    fun verifyExternalUploadChannel(accessToken: String, expectedChannelId: String) {
        require(accessToken.isNotBlank()) { "YouTube erişim izni bulunamadı." }
        require(expectedChannelId.isNotBlank()) { "Seçili YouTube kanal kimliği doğrulanamadı." }
        val connection = (URL("https://www.googleapis.com/youtube/v3/channels?part=id&mine=true").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("YouTube kanal doğrulaması başarısız (HTTP $code): ${body.take(300)}")
            val items = JSONObject(body).optJSONArray("items") ?: throw IllegalStateException("YouTube API kanal bilgisi döndürmedi.")
            if (items.length() != 1) throw IllegalStateException("Google yetkilendirmesi tek ve kesin bir YouTube kanalı göstermiyor. Yanlış kanala yükleme önlendi.")
            val actualChannelId = items.optJSONObject(0)?.optString("id").orEmpty()
            if (actualChannelId != expectedChannelId) throw IllegalStateException("Google yetkilendirmesindeki YouTube kanalı HayTube'da seçili kanalla eşleşmiyor. Yanlış kanala yükleme önlendi.")
        } finally {
            connection.disconnect()
        }
    }
    /** Obtain the upload token for the exact Google account selected inside HayTube. */
    fun acquireTokenForWorker(context: Context, externalAccountId: String?): String {
        if (!externalAccountId.isNullOrBlank()) {
            val provider = YouTubeSignInService.instance().getExternalOAuthTokenProvider()
                ?: throw IllegalStateException("Google hesap sağlayıcısı kullanılamıyor. HayTube'yu yeniden açın.")
            return provider.requestToken(
                externalAccountId,
                YouTubeSignInService.instance().getExternalOAuthScopes(),
            ).blockingGet().accessToken
        }
        return acquireTokenForWorker(context)
    }

    fun acquireTokenForWorker(context: Context): String {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(UPLOAD_SCOPE)))
            .build()
        val result = Tasks.await(Identity.getAuthorizationClient(context).authorize(request))
        if (result.hasResolution()) {
            throw IllegalStateException("YouTube izni yenilenmeli. HayTube'yu açıp YouTube hesabını yeniden yetkilendir.")
        }
        return result.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("YouTube erişim anahtarı yenilenemedi. Hesabını yeniden yetkilendir.")
    }

    /** Call from the StartIntentSenderForResult launcher callback after user consent. */
    fun readAuthorizationResult(context: Context, data: Intent?): String {
        val result = Identity.getAuthorizationClient(context)
            .getAuthorizationResultFromIntent(data)
        return result.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("YouTube yükleme izni verilmedi veya erişim anahtarı alınamadı.")
    }
}
