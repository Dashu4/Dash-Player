package com.dash.music.otg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dash.music.DashPlayerApp

/** Notifies the app immediately when a USB OTG drive or SD card is plugged in or removed. */
class StorageEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_MEDIA_MOUNTED,
            Intent.ACTION_MEDIA_UNMOUNTED,
            Intent.ACTION_MEDIA_REMOVED,
            Intent.ACTION_MEDIA_EJECT -> {
                (context.applicationContext as? DashPlayerApp)?.notifyStorageChanged()
            }
        }
    }
}
