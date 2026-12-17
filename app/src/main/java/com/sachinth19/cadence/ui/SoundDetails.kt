package com.sachinth19.cadence.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

/** Where the sound is going. */
private class Output(val name: String, val isBluetooth: Boolean)

private val bluetooth = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER,
)

// Added in Android 12.
private const val TYPE_BLE_HEADSET = 26
private const val TYPE_BLE_SPEAKER = 27

private fun currentOutput(context: Context): Output? {
    val manager = context.getSystemService(AudioManager::class.java)
    val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val music = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        manager.getAudioDevicesForAttributes(music)
    } else {
        manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
    }
    // Older versions list everything; what is plugged in or connected comes before the phone's speaker.
    val device = devices.maxByOrNull {
        when (it.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 1
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_TELEPHONY -> 0
            else -> 2
        }
    } ?: return null
    val name = device.productName?.toString().orEmpty()
    return when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> Output("Phone speaker", false)
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> Output("Wired headphones", false)
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> Output("USB: $name", false)
        in bluetooth -> Output("Bluetooth: $name", true)
        else -> Output(name.ifEmpty { "Other" }, false)
    }
}

private fun fileSize(context: Context, track: Track): Long = runCatching {
    context.contentResolver.openAssetFileDescriptor(Uri.parse(track.uri), "r")?.use { it.length }
}.getOrNull()?.takeIf { it > 0 } ?: 0L

private fun khz(rate: Int) = if (rate % 1000 == 0) "${rate / 1000} kHz" else String.format(Locale.US, "%.1f kHz", rate / 1000f)

/** What is in the file, what happens to it, and where it goes. */
@Composable
fun SoundDetailsSheet(onDismiss: () -> Unit) {
    val player = LocalPlayer.current
    val equalizer = LocalEqualizer.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val track = player.current
    val size by produceState(0L, track?.id) {
        value = track?.let { withContext(Dispatchers.IO) { fileSize(context, it) } } ?: 0L
    }
    val output by produceState<Output?>(null) {
        while (true) {
            value = currentOutput(context)
            delay(2000)
        }
    }
    val phoneRate = remember {
        context.getSystemService(AudioManager::class.java).getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0
    }

    MenuSheet("Sound Details", onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (track == null) {
                Text("Play a song to see its details.", style = pal.list, color = pal.secondaryText)
            } else {
                val stream = player.stream
                Section(if (player.isLive) "Station" else "File") {
                    Fact("Format", track.format + (player.quality?.let { "  ·  ${it.title}" } ?: if (track.isLossless) "  ·  Lossless" else ""))
                    if (stream != null && stream.sampleRate > 0) Fact("Sample rate", khz(stream.sampleRate))
                    if (stream != null && stream.bits > 0) Fact("Bit depth", "${stream.bits} bit")
                    val bitrate = when {
                        stream != null && stream.bitrate > 0 -> stream.bitrate / 1000
                        size > 0 && track.duration > 0 -> (size * 8 / track.duration / 1000).roundToInt()
                        else -> 0
                    }
                    if (bitrate > 0) Fact("Bit rate", "$bitrate kbps")
                    if (stream != null && stream.channels > 0) {
                        Fact("Channels", when (stream.channels) { 1 -> "Mono"; 2 -> "Stereo"; else -> "${stream.channels}" })
                    }
                    if (size > 0) Fact("Size", String.format(Locale.US, "%.1f MB", size / 1e6))
                    player.analysis?.lufs?.let { Fact("Loudness", String.format(Locale.US, "%.1f LUFS", it)) }
                }
            }
            Section("Cadence") {
                if (player.bitPerfect) {
                    Fact("Bit-perfect", "On, nothing is changed")
                } else {
                    Fact("Equalizer", if (equalizer.isEnabled) equalizer.presetName else "Off")
                    if (equalizer.isEnabled && equalizer.effectivePreamp != 0f) {
                        Fact("Preamp", String.format(Locale.US, "%+.1f dB", equalizer.effectivePreamp))
                    }
                    Fact("Limiter", if (player.limiterEnabled) "On" else "Off")
                    if (player.balance != 0f) Fact("Balance", if (player.balance < 0) "Left" else "Right")
                    if (player.rate != 1f) Fact("Speed", speedLabel(player.rate))
                    if (player.evenVolume) {
                        val gain = player.analysis?.evenGain ?: 1f
                        Fact("Even volume", if (gain < 1f) String.format(Locale.US, "%.1f dB", 20 * log10(gain)) else "On, no change")
                    }
                }
                if (player.crossfade > 0) Fact("Crossfade", "${player.crossfade} s")
                if (player.skipSilence) Fact("Skip silence", "On")
                Fact("Sent to Android as", "32-bit float" + (player.stream?.takeIf { it.sampleRate > 0 }?.let { ", ${khz(it.sampleRate)}" } ?: ""))
            }
            Section("Phone") {
                Fact("Playing on", output?.name ?: "Unknown")
                if (phoneRate > 0) Fact("Phone's usual rate", khz(phoneRate))
                val rate = player.stream?.sampleRate ?: 0
                val note = when {
                    output?.isBluetooth == true -> "Bluetooth usually compresses the sound again."
                    rate > 0 && phoneRate > 0 && rate != phoneRate -> "Android may convert this song to its own rate."
                    else -> null
                }
                if (note != null) Text(note, style = pal.caption, color = pal.secondaryText)
            }
        }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(name, style = pal.list, color = pal.secondaryText)
        Text(value, Modifier.weight(1f), style = pal.list, color = pal.text, textAlign = TextAlign.End)
    }
}
