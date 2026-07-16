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
  - Exit kiosk *(PIN protected)*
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

Swipe from the left edge → **Exit kiosk** → enter the PIN. If launcher mode is
on, also disable it in Settings so the home button stops returning to the app.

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
