package com.sachinth19.cadence.extras

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.sachinth19.cadence.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Saves playlists, play counts, song details and settings to one file, and brings them back. */
class Backup(private val context: Context, private val prefs: SharedPreferences, private val library: Library) {

    suspend fun save(uri: Uri): Boolean = runCatching {
        val settings = JSONObject()
        for ((key, value) in prefs.all) {
            if (isLocal(key)) continue
            val type = when (value) {
                is Boolean -> "b"
                is Int -> "i"
                is Long -> "l"
                is Float -> "f"
                is String -> "s"
                else -> continue
            }
            settings.put(key, type + value)
        }
        val json = library.export().put("app", "Cadence").put("settings", settings)
        withContext(Dispatchers.IO) {
            val stream = requireNotNull(context.contentResolver.openOutputStream(uri, "wt"))
            stream.use { it.write(json.toString().toByteArray()) }
        }
    }.isSuccess

    /** The caller reloads the settings afterwards. */
    suspend fun restore(uri: Uri): Boolean = runCatching {
        val json = withContext(Dispatchers.IO) {
            val stream = requireNotNull(context.contentResolver.openInputStream(uri))
            JSONObject(stream.use { it.readBytes() }.decodeToString())
        }
        library.restore(json)
        val settings = json.optJSONObject("settings") ?: JSONObject()
        val edit = prefs.edit()
        for (key in settings.keys()) {
            if (isLocal(key)) continue
            val text = settings.getString(key)
            val value = text.drop(1)
            when (text.firstOrNull()) {
                'b' -> edit.putBoolean(key, value.toBoolean())
                'i' -> value.toIntOrNull()?.let { edit.putInt(key, it) }
                'l' -> value.toLongOrNull()?.let { edit.putLong(key, it) }
                'f' -> value.toFloatOrNull()?.let { edit.putFloat(key, it) }
                's' -> edit.putString(key, value)
            }
        }
        edit.apply()
    }.isSuccess

    /** Settings that only make sense on the phone they were made on. */
    private fun isLocal(key: String) =
        key.startsWith("session.") || key.startsWith("update.") || key == "askedForNotifications"
}
