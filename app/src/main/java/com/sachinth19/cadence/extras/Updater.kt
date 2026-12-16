package com.sachinth19.cadence.extras

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Release(val version: String, val notes: String, val url: String, val bytes: Long)

/** Compares versions such as "0.10.0" and "0.9.1" number by number. */
fun isNewer(version: String, than: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(version)
    val b = parts(than)
    for (i in 0 until maxOf(a.size, b.size)) {
        val order = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
        if (order != 0) return order > 0
    }
    return false
}

/** Checks GitHub Releases for a newer version and installs it through Android. */
class Updater(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
) {
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Downloading(val progress: Float) : State
        data class Failed(val message: String) : State
    }

    val installed: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    var state by mutableStateOf<State>(State.Idle)
        private set

    /** A release newer than this app. */
    var available by mutableStateOf<Release?>(null)
        private set

    /** Whether to show the update dialog. */
    var showDialog by mutableStateOf(false)
        private set
    var automatic by mutableStateOf(prefs.getBoolean("update.automatic", true))
        private set
    private var download: Job? = null

    fun changeAutomatic(on: Boolean) {
        automatic = on
        prefs.edit().putBoolean("update.automatic", on).apply()
    }

    /** At most once a day. Says nothing if the check fails or the version was declined. */
    fun checkIfDue() {
        val now = System.currentTimeMillis()
        if (!automatic || now < prefs.getLong("update.next", 0)) return
        prefs.edit().putLong("update.next", now + DAY).apply()
        scope.launch {
            val release = runCatching { latest() }.getOrNull() ?: return@launch
            if (!isNewer(release.version, installed)) return@launch
            available = release
            if (release.version != prefs.getString("update.skipped", null)) showDialog = true
        }
    }

    fun checkNow() {
        if (state is State.Checking || state is State.Downloading) return
        state = State.Checking
        scope.launch {
            try {
                val release = latest()
                if (release != null && isNewer(release.version, installed)) {
                    available = release
                    showDialog = true
                    state = State.Idle
                } else {
                    state = State.UpToDate
                }
            } catch (e: Exception) {
                state = State.Failed("Couldn't reach GitHub. Check your connection.")
            }
        }
    }

    fun remindLater() {
        prefs.edit().putLong("update.next", System.currentTimeMillis() + DAY).apply()
        showDialog = false
    }

    /** Doesn't offer this version again; Settings still can. */
    fun skip() {
        prefs.edit().putString("update.skipped", available?.version).apply()
        showDialog = false
    }

    fun cancelDownload() {
        download?.cancel()
        state = State.Idle
        showDialog = false
    }

    /** Downloads the new version, then hands it to Android's installer. */
    fun update() {
        val release = available ?: return
        if (state is State.Downloading) return
        state = State.Downloading(0f)
        download = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { fetch(release) }
                state = State.Idle
                showDialog = false
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = State.Failed("The download didn't finish. Try again.")
            }
        }
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Cadence-Android")
        return connection
    }

    private suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val connection = open("https://api.github.com/repos/$REPOSITORY/releases/latest")
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (connection.responseCode == 404) return@withContext null
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val json = JSONObject(connection.inputStream.use { it.readBytes() }.decodeToString())
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map(assets::getJSONObject)
                .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@withContext null
            Release(
                version = json.getString("tag_name").removePrefix("v"),
                notes = json.optString("body"),
                url = apk.getString("browser_download_url"),
                bytes = apk.getLong("size"),
            )
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun fetch(release: Release): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val file = File(dir, "Cadence.apk")
        val connection = open(release.url)
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            var done = 0L
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        val progress = (done.toFloat() / release.bytes.coerceAtLeast(1)).coerceAtMost(1f)
                        withContext(Dispatchers.Main) { state = State.Downloading(progress) }
                    }
                }
            }
            if (done != release.bytes) throw IOException("Incomplete download")
            file
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val REPOSITORY = "sachinth19/Cadence-Android"
        private const val DAY = 86_400_000L
    }
}
