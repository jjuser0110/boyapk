# Boy APK – tablet kiosk

Landscape-only kiosk app. It opens a YouTube WebView with a **Login** button at the top.
Logging in (`admin` / `admin`) opens https://dw88c.com with a **Close** button that goes back to YouTube.

Change the URLs or the username/password at the top of
`app/src/main/java/com/boyapk/kiosk/MainActivity.java`, then rebuild:

```powershell
.\gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk` (a copy is in `BoyApk.apk`).

## Install

### Option A – basic (no PC needed)
1. Copy `BoyApk.apk` to the tablet and install it (allow "install unknown apps").
2. Open it. When Android asks **"Use Boy APK as Home app?"** choose **Always**
   (or Settings → Apps → Default apps → Home app → Boy APK).
3. When asked **"Pin this app?"** tap **Got it / Start**.

After a restart or unlock, the tablet goes to the app, because it is the Home screen.
Back does not leave the app. **Limit:** someone who knows the trick can still unpin it
(hold Back + Overview) or open the notification bar.

### Option B – full lock (recommended, needs a PC with USB once)
This makes the app the "device owner": no pin prompt, no way to unpin, no notification bar,
no swipe lock screen.

1. Remove **all accounts** from the tablet (Settings → Accounts, including Google), or do this
   right after a factory reset before adding an account. Android refuses otherwise.
2. Turn on USB debugging (Settings → About → tap Build number 7 times → Developer options → USB debugging).
3. Connect the tablet and run:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r BoyApk.apk
```

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell dpm set-device-owner com.boyapk.kiosk/.AdminReceiver
```

4. Open the app once (or restart the tablet). You can add your Google account back afterwards.

## Getting out (admin)
Tap the **"YouTube"** title in the top bar **7 times quickly**, then enter the password (`admin`).
- **Exit kiosk** – unlocks until the next restart and opens Settings.
- **Remove owner** (only in Option B) – removes the full lock for good, so the app can be uninstalled.
