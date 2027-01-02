package com.ytmusic.rust.playback

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow

enum class AudioOutputKind {
    SPEAKER,
    BLUETOOTH_HEADSET,
    BLUETOOTH_SPEAKER,
    WIRED_HEADSET,
    USB_AUDIO,
    OTHER
}

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val kind: AudioOutputKind,
    val isExternal: Boolean
)

object AudioOutputManager {
    private val _selectedDeviceId = MutableStateFlow<Int?>(null)
    val selectedDeviceId: StateFlow<Int?> = _selectedDeviceId.asStateFlow()

    fun setSelectedDeviceId(deviceId: Int?) {
        _selectedDeviceId.value = deviceId
    }

    fun getAvailableOutputDevices(context: Context): List<AudioOutputDevice> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        val raw = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val result = mutableListOf<AudioOutputDevice>()
        val seenKeys = HashSet<String>()

        var hasSpeaker = false
        for (dev in raw) {
            val type = dev.type
            val productName = dev.productName?.toString()?.trim().orEmpty()
            val mapped = when (type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> {
                    val lower = productName.lowercase()
                    val kind = if (
                        lower.contains("speaker") ||
                        lower.contains("jbl") ||
                        lower.contains("bose") ||
                        lower.contains("boom") ||
                        lower.contains("soundbar") ||
                        lower.contains("flip") ||
                        lower.contains("charge") ||
                        lower.contains("parlante") ||
                        lower.contains("altavoz")
                    ) {
                        AudioOutputKind.BLUETOOTH_SPEAKER
                    } else {
                        AudioOutputKind.BLUETOOTH_HEADSET
                    }
                    Triple(
                        productName.ifBlank { "Dispositivo Bluetooth" },
                        kind,
                        true
                    )
                }
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_BROADCAST -> {
                    val kind = if (type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
                        AudioOutputKind.BLUETOOTH_SPEAKER
                    } else {
                        AudioOutputKind.BLUETOOTH_HEADSET
                    }
                    Triple(productName.ifBlank { "Bluetooth LE Audio" }, kind, true)
                }
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> {
                    Triple(productName.ifBlank { "Audífonos con cable" }, AudioOutputKind.WIRED_HEADSET, true)
                }
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE -> {
                    Triple(productName.ifBlank { "Audio USB" }, AudioOutputKind.USB_AUDIO, true)
                }
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> {
                    if (hasSpeaker) null else {
                        hasSpeaker = true
                        Triple("Altavoz del teléfono", AudioOutputKind.SPEAKER, false)
                    }
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && type == AudioDeviceInfo.TYPE_HEARING_AID) {
                        Triple(productName.ifBlank { "Audífono" }, AudioOutputKind.BLUETOOTH_HEADSET, true)
                    } else if (type == AudioDeviceInfo.TYPE_LINE_ANALOG || type == AudioDeviceInfo.TYPE_LINE_DIGITAL) {
                        Triple(productName.ifBlank { "Salida de línea" }, AudioOutputKind.OTHER, true)
                    } else {
                        null
                    }
                }
            } ?: continue

            val (displayName, kind, isExternal) = mapped
            val dedupeKey = "${kind.name}|${displayName.lowercase()}"
            if (seenKeys.add(dedupeKey)) {
                result.add(
                    AudioOutputDevice(
                        id = dev.id,
                        name = displayName,
                        kind = kind,
                        isExternal = isExternal
                    )
                )
            }
        }

        // Keep external devices first, then phone speaker
        return result.sortedWith(
            compareByDescending<AudioOutputDevice> { it.isExternal }
                .thenBy { it.name.lowercase() }
        )
    }

    fun observeDevices(context: Context): Flow<List<AudioOutputDevice>> = callbackFlow {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        fun emitCurrent() {
            val devices = getAvailableOutputDevices(appCtx)
            // If previously selected external device disconnected, reset to automatic
            val sel = _selectedDeviceId.value
            if (sel != null && devices.none { it.id == sel }) {
                _selectedDeviceId.value = null
            }
            trySend(devices)
        }

        emitCurrent()
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                emitCurrent()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                emitCurrent()
            }
        }
        val handler = Handler(Looper.getMainLooper())
        am?.registerAudioDeviceCallback(callback, handler)
        awaitClose {
            am?.unregisterAudioDeviceCallback(callback)
        }
    }

    fun resolveActiveDevice(devices: List<AudioOutputDevice>, selectedId: Int?): AudioOutputDevice? {
        if (selectedId != null) {
            devices.firstOrNull { it.id == selectedId }?.let { return it }
        }
        return devices.firstOrNull { it.isExternal } ?: devices.firstOrNull { it.kind == AudioOutputKind.SPEAKER }
    }

    fun openSystemMediaOutputSwitcher(context: Context): Boolean {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                        .setPackage("com.android.systemui")
                        .putExtra("package_name", context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(
                    Intent(Settings.Panel.ACTION_VOLUME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            add(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        for (intent in candidates) {
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }
}
