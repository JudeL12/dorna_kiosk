package com.dorna.kiosk

import android.app.admin.DeviceAdminReceiver

/**
 * Device admin hook. When the app is made device owner
 * (adb shell dpm set-device-owner com.dorna.kiosk/.KioskAdminReceiver),
 * lock task mode starts silently with no "app is pinned" popup.
 */
class KioskAdminReceiver : DeviceAdminReceiver()
