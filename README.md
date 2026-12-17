# Dorna Kiosk

Internal kiosk browser for Android tablets — a lightweight replacement for
Fully Kiosk Browser. Locks the device into a fullscreen web page, with a
swipe-in side menu and PIN-protected admin access.

## Features

- **Locked fullscreen browser** — shows your configured URL in immersive
  fullscreen (no status/navigation bars). The back button only navigates page
  history; it can never leave the app.
- **Swipe side menu** — swipe in from the **left edge** to open the menu:
  - Reload page
  - Go to start page
  - Settings *(PIN protected)*
  - Exit kiosk *(PIN protected)* — unpins the screen and, if launcher mode
    is on, switches it off until the kiosk is opened again, so the home button
    goes to the normal launcher
  - **Brightness** slider (remembered per tablet; applies while the kiosk is
    on screen)
  - **Version number** and a **Check for update** button at the bottom
- **Admin PIN** — set in Settings; leave empty to disable.
- **Auto-start on boot** — launches the kiosk when the tablet powers on.
- **Kiosk launcher mode** — makes Dorna Kiosk the device's Home app, so the
  home button always returns to the kiosk. This is the strongest lockdown
  short of full device-owner provisioning.
- **Screen pinning (lock task)** — optional; blocks recents/home via Android
  screen pinning.
- **Keep screen on**, **auto-reload** when the network comes back or a page
  fails to load (retries every 8 s).

## Installing on a tablet (sideload)

1. Copy `app/build/outputs/apk/release/app-release.apk` to the tablet
   (QR Code for google drive link).
2. On the tablet, open the APK and allow *Install unknown apps* when prompted.
3. Launch **Dorna Kiosk** — it opens Settings on first run.
4. Enter the **Start URL** and an **Admin PIN**, then tap **Save & start kiosk**.

## Recommended settings (per device)

In the app's Settings, enable **everything except Kiosk launcher mode**:

1. **Keep screen on** ✅
2. **Pin screen (lock task mode)** ✅ — Android shows a one-time
   confirmation on the device.
3. **Start automatically after boot** ✅ — then tap **Grant "display over
   other apps"** and allow it (required for auto-start on Android 10+; the
   app also prompts for this when you save).
4. **Kiosk launcher mode** ❌ — leave off. (Only turn it on if a device needs
   the home button locked down too; Android will ask you to pick Dorna Kiosk
   as the Home app. To undo later: toggle it off, then pick the original
   launcher under Android Settings → Apps → Default apps → Home.)
5. In Android settings, disable the lock screen (Security → Screen lock →
   None or Swipe) so the kiosk comes up right after boot.

## Optional: silent lock task (device owner mode)

By default Android shows an "app is pinned" popup when screen pinning starts.
To pin **silently** (and un-escapably, like Fully Kiosk's provisioned mode),
make the app device owner — one-time, per tablet:

1. The tablet must have **no Google/Samsung accounts** added yet (fresh or
   factory-reset device, skip account sign-in during setup).
2. Enable USB debugging (Settings → About → tap Build number 7× →
   Developer options → USB debugging), connect USB, then run:

   ```
   adb shell dpm set-device-owner com.dorna.kiosk/.KioskAdminReceiver
   ```

3. In the app, enable **Pin screen (lock task mode)** — it now engages with no
   popup and cannot be escaped with back/home/recents.

To undo device owner mode later, factory reset the tablet (or ask for an
in-app "release device owner" button to be added).

## Exiting the kiosk

Swipe from the left edge → **Exit kiosk** → enter the PIN. Pinning stops and,
if launcher mode is on, it is turned off temporarily so the home button takes
you to the tablet's normal home screen (the kiosk opens it for you). Opening Dorna Kiosk again (or a reboot
with auto-start) turns launcher mode back on. Android may ask you to pick the
Home app again at that point.

## Updating tablets (Check for update)

Tablets update themselves from this repo's `main` branch — no need to
re-download the APK on each device:

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and build.
2. Commit the signed APK at the repo root (e.g. `DornaKiosk-v1.6.apk`) and
   point `version.json` at it: `{"version": "1.6", "apk": "DornaKiosk-v1.6.apk"}`.
3. On a tablet: swipe in the menu → **Check for update** → **Update** → PIN.

As device owner the update installs silently. Otherwise Android asks once to
allow Dorna Kiosk to install apps (allow it, then tap Update again) and shows
its own "Update this app?" confirmation. The kiosk reopens by itself after the
update. Tablets on v1.4 or older need one manual install of v1.5 (their
update button only reads GitHub Releases).

## Optional: silent lock task (device owner mode)

By default Android shows an "app is pinned" popup when screen pinning starts.
To pin **silently** (and un-escapably, like Fully Kiosk's provisioned mode),
make the app device owner — one-time, per tablet:

1. The tablet must have **no Google/Samsung accounts** added yet (fresh or
   factory-reset device, skip account sign-in during setup).
2. Enable USB debugging (Settings → About → tap Build number 7× →
   Developer options → USB debugging), connect USB, then run:

   ```
   adb shell dpm set-device-owner com.dorna.kiosk/.KioskAdminReceiver
   ```

3. In the app, enable **Pin screen (lock task mode)** — it now engages with no
   popup and cannot be escaped with back/home/recents.

To undo device owner mode later, factory reset the tablet (or ask for an
in-app "release device owner" button to be added).

## Exiting the kiosk

Swipe from the left edge → **Exit kiosk** → enter the PIN. Pinning stops and,
if launcher mode is on, it is turned off temporarily so the home button takes
you to the tablet's normal home screen (the kiosk opens it for you). Opening Dorna Kiosk again (or a reboot
with auto-start) turns launcher mode back on. Android may ask you to pick the
Home app again at that point.

## Updating tablets (Check for update)

From v1.3 on, tablets update themselves from GitHub Releases — no need to
re-download the APK on each device:

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and build.
2. On https://github.com/JudeL12/dorna_kiosk/releases create a release whose
   tag is the version (e.g. `v1.4`) and attach the signed APK.
3. On a tablet: swipe in the menu → **Check for update** → **Update** → PIN.

As device owner the update installs silently. Otherwise Android asks once to
allow Dorna Kiosk to install apps (allow it, then tap Update again) and shows
its own "Update this app?" confirmation. The kiosk reopens by itself after the
update. Tablets still on v1.2 need one last manual install of v1.3.

## Building from source

Requires JDK 17+ and the Android SDK (platform 35, build-tools 35).

```
gradle assembleRelease
```

Signed APK output: `app/build/outputs/apk/release/app-release.apk`

### Signing

The APK is signed with `app/kiosk.keystore` (alias `kiosk`, password
`kiosk-internal`). **Keep this keystore** — updates must be signed with the
same key or Android will refuse to install over the old version. For anything
beyond internal use, generate your own keystore and change the passwords in
`app/build.gradle.kts`.
