package com.dorna.kiosk

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.switchmaterial.SwitchMaterial

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        setContentView(R.layout.activity_settings)

        val urlInput = findViewById<EditText>(R.id.inputUrl)
        val pinInput = findViewById<EditText>(R.id.inputPin)
        val keepScreenOn = findViewById<SwitchMaterial>(R.id.switchKeepScreenOn)
        val lockTask = findViewById<SwitchMaterial>(R.id.switchLockTask)
        val autostart = findViewById<SwitchMaterial>(R.id.switchAutostart)
        val launcherMode = findViewById<SwitchMaterial>(R.id.switchLauncherMode)

        urlInput.setText(prefs.startUrl)
        pinInput.setText(prefs.pin)
        keepScreenOn.isChecked = prefs.keepScreenOn
        lockTask.isChecked = prefs.lockTask
        autostart.isChecked = prefs.autostartOnBoot
        launcherMode.isChecked = isLauncherModeEnabled()

        launcherMode.setOnCheckedChangeListener { _, checked ->
            setLauncherMode(checked)
            if (checked) {
                Toast.makeText(this, R.string.launcher_pick_hint, Toast.LENGTH_LONG).show()
                runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            }
        }

        findViewById<Button>(R.id.buttonOverlay).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        findViewById<Button>(R.id.buttonSave).setOnClickListener {
            var url = urlInput.text.toString().trim()
            if (url.isBlank()) {
                urlInput.error = getString(R.string.url_required)
                return@setOnClickListener
            }
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://$url"
            }
            prefs.startUrl = url
            prefs.pin = pinInput.text.toString().trim()
            prefs.keepScreenOn = keepScreenOn.isChecked
            prefs.lockTask = lockTask.isChecked
            prefs.autostartOnBoot = autostart.isChecked

            if (needsOverlayPermission()) {
                askForOverlayPermission()
            } else {
                launchKiosk()
            }
        }
    }

    /** Boot autostart needs the overlay permission unless the app is the home launcher. */
    private fun needsOverlayPermission(): Boolean =
        prefs.autostartOnBoot &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !Settings.canDrawOverlays(this) &&
            !isLauncherModeEnabled()

    private fun askForOverlayPermission() {
        AlertDialog.Builder(this)
            .setTitle(R.string.overlay_dialog_title)
            .setMessage(R.string.overlay_dialog_message)
            .setPositiveButton(R.string.overlay_dialog_grant) { _, _ ->
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
                // User returns here afterwards and taps Save again.
            }
            .setNegativeButton(R.string.overlay_dialog_skip) { _, _ -> launchKiosk() }
            .show()
    }

    private fun launchKiosk() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }

    private fun homeAlias() = ComponentName(this, "$packageName.HomeAlias")

    private fun isLauncherModeEnabled(): Boolean =
        packageManager.getComponentEnabledSetting(homeAlias()) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    private fun setLauncherMode(enabled: Boolean) {
        packageManager.setComponentEnabledSetting(
            homeAlias(),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}
