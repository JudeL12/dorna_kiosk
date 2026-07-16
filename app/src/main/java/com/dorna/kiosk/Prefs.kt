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

    val isConfigured: Boolean get() = startUrl.isNotBlank()
}
