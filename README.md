# Free YouTube – tablet kiosk

Landscape-only kiosk app. It opens a YouTube WebView with a **Login** button at the top.
Logging in (`admin` / `admin`) opens https://fsmart.vip with a **Close** button that goes back to YouTube.

Change the URLs or the username/password at the top of
`app/src/main/java/com/boyapk/kiosk/MainActivity.java`, then rebuild:

```powershell
.\gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk` (a copy is in `FreeYouTube.apk`).

## Install

### Option A – basic (no PC needed)
1. Copy `FreeYouTube.apk` to the tablet and install it (allow "install unknown apps").
2. Open it. When Android asks **"Use Free YouTube as Home app?"** choose **Always**
   (or Settings → Apps → Default apps → Home app → Free YouTube).
3. When asked **"Pin this app?"** tap **Got it / Start**.

After a restart or unlock, the tablet goes to the app, because it is the Home screen.
Back does not leave the app. **Limit:** someone who knows the trick can still unpin it
(hold Back + Overview) or open the notification bar.

### Option B – full lock (recommended, needs a PC with USB once)
This makes the app the "device owner": no pin prompt, no way to unpin, no notification bar,
no swipe lock screen.

**Step 1 – Remove every account and extra user from the tablet**
- Settings → Accounts (or "Accounts and backup" / "Users & accounts") → remove **every** account:
  Google, Samsung, Xiaomi/Mi, Huawei, email, WhatsApp backup, etc.
- Remove extra users / guest: Settings → System → Multiple users.
- Turn off things that create a hidden second user: Samsung **Secure Folder**, Xiaomi **Second space**
  / **Dual apps**, any **work profile**.
- Or simply do a factory reset and skip adding any account during setup.

**Step 2 – Turn on USB debugging**
1. Settings → About tablet → tap **Build number** 7 times (Xiaomi: "MIUI version"; Samsung:
   Software information → Build number) until it says "You are now a developer".
2. Settings → System → **Developer options** → turn on **USB debugging**.
   Xiaomi also needs **Install via USB** and **USB debugging (Security settings)**.

**Step 3 – Connect the tablet to the PC**
1. Use a USB cable that carries data (not a charge-only cable).
2. On the tablet, if asked for USB mode, choose **File transfer**.
3. A popup **"Allow USB debugging?"** appears on the tablet → tick **Always allow** → **Allow**.
4. In PowerShell, go to this folder and check the tablet is seen:

```powershell
cd C:\laragon\www\boyapk
```

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
```

You should see one line ending in `device`.
- `unauthorized` → accept the popup on the tablet (unplug and plug in again if it didn't show).
- Nothing listed → try another cable/port, or install your tablet maker's USB driver
  (e.g. Samsung USB Driver), then try again.

**Step 4 – Install the app** (skip if you already installed it from the file)

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r FreeYouTube.apk
```

It should print `Success`.

**Step 5 – Make the app the device owner**

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell dpm set-device-owner com.boyapk.kiosk/.AdminReceiver
```

It should print `Success: Device owner set to package com.boyapk.kiosk`. If you get an error:

| Error says | Fix |
|---|---|
| `already some accounts on the device` | An account is still there (Step 1). Check every account type, then retry. |
| `already several users on the device` | Remove extra users, guest, Secure Folder, Second space, work profile (Step 1). |
| `device owner is already set` / `already provisioned` | Another app is device owner, or the tablet blocks it. Factory reset, skip accounts, then repeat from Step 2. |
| `Unknown admin` / `ComponentInfo... not found` | The app isn't installed. Do Step 4 first. |
| `Not allowed to set the device owner because there are already some accounts` on a tablet that shows no accounts | Some tablets keep a hidden maker account. Factory reset and don't sign in during setup. |

Check it worked:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell dpm list-owners
```

**Step 6 – Start it**
Restart the tablet (or open Free YouTube once). It comes up locked: no "Pin this app" prompt,
no notification bar, no swipe lock screen, and Home / Back / Recents can't leave it.
You can unplug the cable and turn USB debugging off. You can add your Google account back
afterwards from the admin exit (see below → Exit kiosk → Settings).

**Updating the app later** while it is device owner: install the new APK over it with the same
`adb install -r FreeYouTube.apk` command. Don't uninstall first (a device-owner app can't be
uninstalled until you use **Remove owner**).

## Getting out (admin)
Tap the **"YouTube"** title in the top bar **7 times quickly**, then enter the password (`admin`).
- **Exit kiosk** – unlocks until the next restart and opens Settings.
- **Remove owner** (only in Option B) – removes the full lock for good, so the app can be uninstalled.

## Opening other apps
Links on the fsmart.vip page that point to an app (WhatsApp, Telegram, `intent://` links, etc.)
open that app. Press **Home** to come back to Free YouTube. If the app isn't installed, the page's
fallback link or the Play Store page opens instead. Links on the YouTube page never open other apps,
so the YouTube page can't be used to leave the kiosk.

With the basic setup (screen pinning), opening another app unpins Free YouTube for a moment;
it pins itself again when you return.

## Tablet Control backend (remote Connect / Close)

The `backend/` folder is a Laravel app that lists every tablet running the APK. For each tablet
(or all at once) you can click:
- **Connect**: the app types `admin` / `admin` into its own login page, presses Login and opens fsmart.vip.
  If you set a **FsMart login** for the tablet (the **Login** button on its row), the app also fills that
  username and password into the fsmart.vip sign-in form and presses Sign in, so the tablet lands logged in.
  If the tablet is already signed in to fsmart.vip, it just opens the site. The FsMart password is stored
  encrypted in the backend and is only sent to the tablet together with a Connect.
- **Close**: the app presses Close and goes back to YouTube. If another app was opened from FsMart,
  Free YouTube comes back to the front.

Each tablet checks in every 3 seconds, so a click takes effect within about 3 seconds. A tablet that
was offline ignores clicks older than 60 seconds. Staff can still use the Login button on the tablet as before.

### Run the backend
It needs PHP 8.3+, Composer and MySQL. The tablets must be able to reach it, so for the store put it
on a server with a domain (e.g. `https://control.yourstore.com`, document root = `backend/public`).

```powershell
cd C:\laragon\www\boyapk\backend
```

```powershell
composer install
```

1. Copy `.env.example` to `.env` (already done on this PC), then set the database (`DB_*`), `APP_URL`,
   `ADMIN_EMAIL`, `ADMIN_PASSWORD` and `TABLET_REGISTER_KEY`.
2. Create the tables and the admin login:

```powershell
php artisan migrate
```

```powershell
php artisan db:seed
```

Run `php artisan db:seed` again any time you change `ADMIN_PASSWORD` to reset the login.

To try it on your shop Wi-Fi from this PC (tablets use `http://<this PC's IP>:8000`):

```powershell
php artisan serve --host=0.0.0.0 --port=8000
```

### Point the tablets at the backend
- `TABLET_REGISTER_KEY` in `backend/.env` must equal `REGISTER_KEY` in
  `app/src/main/java/com/boyapk/kiosk/RemoteControl.java` (they already match on this PC).
- Server address, either way:
  - **Before building**: set `DEFAULT_BACKEND_URL` in `RemoteControl.java`, rebuild, install. Every
    tablet connects by itself. Easiest for many tablets.
  - **On each tablet**: tap the "YouTube" title 7 times → password → **Server address**.

The tablet appears on the Tablets page within a few seconds, named "Tablet 1", "Tablet 2"…
Click a name to rename it (e.g. "Counter 1"). The admin menu on the tablet shows whether it is connected.
