package com.dorna.kiosk

import android.content.Context
import android.content.SharedPreferences

/** Single source of truth for all kiosk configuration. */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("kiosk", Context.MODE_PRIVATE)

    var startUrl: String
        get() = sp.getString("startUrl", "") ?: ""
        set(v) = sp.edit().putString("startUrl", v.trim()).apply()

    var pin: String
        get() = sp.getString("pin", "") ?: ""
        set(v) = sp.edit().putString("pin", v.trim()).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean("keepScreenOn", true)
        set(v) = sp.edit().putBoolean("keepScreenOn", v).apply()

    var lockTask: Boolean
        get() = sp.getBoolean("lockTask", false)
        set(v) = sp.edit().putBoolean("lockTask", v).apply()

    var autostartOnBoot: Boolean
        get() = sp.getBoolean("autostartOnBoot", true)
        set(v) = sp.edit().putBoolean("autostartOnBoot", v).apply()

    /** Screen brightness for the kiosk window, 0.0-1.0; -1 = follow the system setting. */
    var brightness: Float
        get() = sp.getFloat("brightness", -1f)
        set(v) = sp.edit().putFloat("brightness", v).apply()

    /** Launcher mode was switched off by "Exit kiosk"; turn it back on when the kiosk reopens. */
    var launcherSuspended: Boolean
        get() = sp.getBoolean("launcherSuspended", false)
        set(v) = sp.edit().putBoolean("launcherSuspended", v).apply()

    val isConfigured: Boolean get() = startUrl.isNotBlank()
}
