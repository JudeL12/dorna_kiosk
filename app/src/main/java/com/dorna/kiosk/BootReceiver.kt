package com.dorna.kiosk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val updated = action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!updated &&
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) return

        // After a self-update, always reopen the kiosk; after boot, only if enabled.
        if (!updated && !Prefs(context).autostartOnBoot) return

        // On Android 10+ this only works if the app is the home launcher or has
        // the "display over other apps" permission (both offered in Settings).
        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
