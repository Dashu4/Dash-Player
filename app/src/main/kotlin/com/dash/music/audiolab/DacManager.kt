package com.dash.music.audiolab

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.dash.music.data.DacInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors connected USB DAC / external USB audio interfaces on Android 6.0+ (API 23+).
 */
class DacManager(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _connectedDac = MutableStateFlow<DacInfo?>(null)
    val connectedDac: StateFlow<DacInfo?> = _connectedDac.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    init {
        refresh()
        try {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    fun refresh() {
        val outputs = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } catch (_: Exception) {
            emptyArray()
        }

        val usbDevice = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && device.type == AudioDeviceInfo.TYPE_USB_HEADSET)
        }

        _connectedDac.value = usbDevice?.let { dev ->
            val typeLabel = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ->
                    "USB Headset / DAC"
                dev.type == AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Audio Accessory"
                else -> "USB DAC"
            }
            DacInfo(
                name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel,
                typeLabel = typeLabel,
                sampleRatesHz = dev.sampleRates?.sorted() ?: emptyList(),
                channelCounts = dev.channelCounts?.sorted() ?: emptyList()
            )
        }
    }

    fun release() {
        try {
            audioManager.unregisterAudioDeviceCallback(callback)
        } catch (_: Exception) {
        }
    }
}
