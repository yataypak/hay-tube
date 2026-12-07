package com.liskovsoft.smartyoutubetv2.mobile.prefs

import android.content.Context
import android.net.Uri
import com.liskovsoft.smartyoutubetv2.mobile.R
import com.liskovsoft.smartyoutubetv2.mobile.channelgroups.ChannelGroupFormats
import com.liskovsoft.smartyoutubetv2.mobile.channelgroups.ChannelGroupsStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Export / import of HayTube data (favorites, channel groups and mobile settings) as a JSON file chosen by the user.
 * SmartTube's own settings keep their backup in Settings > Backup/restore.
 */
object BackupManager {
    private const val FORMAT = "haytube-backup"
    private const val LEGACY_FORMAT = "supertube-backup"

    fun export(context: Context, uri: Uri) {
        val json = JSONObject().apply {
            put("format", FORMAT)
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("favorites", FavoritesStore.instance(context).exportJson())
            put("settings", MobilePrefs.instance(context).exportJson())
            // Same layout as the channel groups export (GrayJay compatible)
            put("channelGroups", JSONArray(ChannelGroupsStore.instance(context).exportJson()))
        }
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toString(2).toByteArray()) }
    }

    /** Returns the number of favorites added, or -1 when the file isn't a HayTube backup */
    fun import(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: return -1
        val json = try { JSONObject(text) } catch (e: Exception) { return -1 }
        if (json.optString("format") != FORMAT && json.optString("format") != LEGACY_FORMAT) return -1
        json.optJSONObject("settings")?.let { MobilePrefs.instance(context).importJson(it) }
        if (json.has("channelGroups")) {
            ChannelGroupFormats.parseJson(text, context.getString(R.string.mobile_groups_newpipe))?.let { ChannelGroupsStore.instance(context).merge(it) }
        }
        return json.optJSONArray("favorites")?.let { FavoritesStore.instance(context).importJson(it) } ?: 0
    }
}
