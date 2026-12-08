package com.liskovsoft.smartyoutubetv2.mobile.youtube

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Small encrypted store for resumable upload state.
 * OAuth tokens and resumable session URLs are never placed in WorkManager Data
 * or ordinary SharedPreferences.
 */
internal object YouTubeUploadVault {
    private const val PREFS = "haytube_secure_upload_state"

    private fun prefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS,
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun put(context: Context, key: String, value: String) {
        prefs(context).edit().putString(key, value).apply()
    }

    fun get(context: Context, key: String): String? = prefs(context).getString(key, null)

    fun remove(context: Context, key: String) {
        prefs(context).edit().remove(key).apply()
    }

    fun clearJob(context: Context, jobId: String) {
        prefs(context).edit()
            .remove(tokenKey(jobId))
            .remove(sessionKey(jobId))
            .remove(videoKey(jobId))
            .apply()
    }

    fun tokenKey(jobId: String) = "token_$jobId"
    fun sessionKey(jobId: String) = "session_$jobId"
    fun videoKey(jobId: String) = "video_$jobId"
}
