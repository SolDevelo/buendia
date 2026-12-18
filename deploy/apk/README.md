# Field-pilot Android APK (WS-4)

Reproducible build of the Buendia tablet app, configured for the pilot server.
`build-apk.sh` is the source of truth — don't hand-run gradle.

```bash
cp ../.env.example ../.env     # then fill in the APK_* block (at minimum APK_KEYSTORE_PASSWORD)
./build-apk.sh --make-keystore # ONE-TIME: create the pilot signing key
./build-apk.sh                 # -> buendia-client-<version>.apk  (+ .sha256, + .buildinfo.txt)
./build-apk.sh --debug         # lab build: app id ...client.dev, debug-signed, coexists with release
```

Everything the tablet needs is baked in at build time (server address, login, sync and
auto-logout tunables), so a clinician installs one file and does not touch Settings.

## Toolchain

Confirmed working: **JDK 17** (Zulu 17.0.19), Android SDK with **platform 35** + a build-tools
that ships `aapt` (35.0.0 or newer), Gradle **8.14.9** (via the wrapper), Android Gradle Plugin
**8.13.2**. `ANDROID_HOME` is usually unset on a dev box — the script falls back to `~/Android/Sdk`.
The script stops unless `java` is 17; when `JAVA_HOME` is not a 17 it takes SDKMAN's
(`~/.sdkman/candidates/java/17*`).

The `client/` submodule is never modified by the build — all configuration is passed as
gradle `-P` properties. Client source changes for evolution live on the submodule's
**`evolution`** branch (`SolDevelo/buendia-client`), which the superproject's `evolution`
branch pins (the field pilot's are on `drc-pilot`, pinned by the `drc-pilot` branch).

## Configuration

All from `deploy/.env` (git-ignored); see `.env.example` for the annotated block. Notable:

| Variable | Default | Notes |
|---|---|---|
| `APK_SERVER` | `STATIC_IP` from `.env` | baked in as the default server preference; on `evolution` the app derives `https://<server>/openmrs` (a LIME Ebola site; the pilot `drc-pilot` app derived `:9000` and `:9001`) |
| `APK_PACKAGE_SERVER_URL` | *empty* | `evolution` only: the HTTPS package server for in-app updates; empty = no update checks |
| `APK_VERSION` | `1.0.0` | **must be 1–3 dot-separated integers** (see *Versioning*) |
| `APK_OPENMRS_PASSWORD` | `buendia` | baked-in default credential; rotate together with the server (config request A5) |
| `APK_ENCRYPTION_PASSWORD` | *empty* | **inert on v1.0** — see below; leave empty |
| `APK_CHECK_INTERVAL` | `3600` | upstream polls the package server every **10 s**; pointless here |
| `APK_IDLE_LOGOUT_SECONDS` | `600` | auto-logout while on battery |
| `APK_DOCKED_IDLE_LOGOUT_SECONDS` | `300` | ...and while AC-charging; upstream hardcoded **30 s** |

### The signing key is the app's identity

Android only installs an update whose signature matches the installed app. Therefore:

- **Back up `keystore/buendia-pilot.jks` and its password out-of-band** (password manager /
  sealed envelope). Losing it means every tablet must be uninstalled and reinstalled — which
  **destroys any unsynced local data**.
- It is git-ignored deliberately. Never commit it.
- `--make-keystore` refuses to overwrite an existing key.
- Release signing runs through `client/app/build.gradle`'s `CI` branch
  (`ANDROID_KEYSTORE_FILE` / `ANDROID_KEYSTORE_PASSWORD`); without `CI` the client build signs
  with `client/zestybuendia.jks` and `ANDROID_KEYSTORE_PASSWORD`, and never prompts.

### `APK_ENCRYPTION_PASSWORD` does nothing — don't rely on it

The gradle property exists and feeds `BuildConfig.ENCRYPTION_PASSWORD`, but **nothing in the
v1.0 client ever reads that constant**, and `sync/Database.java` extends the plain
`android.database.sqlite.SQLiteOpenHelper` — SQLCipher was removed from this codebase. So the
tablet's local database is **not** encrypted by the app whatever you set here.

Tablet data-at-rest is covered instead by **device-level Android encryption plus a mandatory
screen-lock PIN**, which is the deployment plan's locked decision. The local DB is only a sync
cache; the server holds the record. Re-adding app-level SQLCipher is a possible future change
if MSF data-protection requires it, and only then would this knob become live.

## Versioning

`build.gradle` normalizes the version by stripping trailing `.0`, so `-PversionNumber=1.0.0`
produces `versionName='1'` (and `versionCode=1000000`). The script reads the real
`versionName` back out of the built APK and names the file after it.

Output is named **`buendia-client-<version>.apk`** — exactly the `<module>-<version>.apk`
form that `buendia-pkgserver-index-apks` needs to generate the `buendia-client.json` index
the app fetches, so the file can be dropped straight onto a package server. A git sha in the
filename would be misparsed as the version, so it goes in `.buildinfo.txt` instead.

The in-app updater compares **`versionName`**, not `versionCode`, using
`LexicographicVersion` (integer components only). A non-numeric version silently degrades
the installed version to `0`, making the app treat every published APK as an upgrade — hence
the script's format check. Debug builds have `versionName='dev'` and are affected by exactly
this, which is another reason not to field them.

## Installing on a tablet

```bash
adb install -r buendia-client-<version>.apk        # USB debugging enabled
```
Or copy the `.apk` to the tablet and tap it (the file manager needs "install unknown apps").

A release build installs as `org.projectbuendia.client` ("Buendia"); a debug build installs
as `org.projectbuendia.client.dev` ("Buendia dev"). They coexist, so **remove the debug app
from pilot tablets** to avoid clinicians opening the wrong one.

## In-app updates

The app checks the package server's `buendia-client.json` every `APK_CHECK_INTERVAL` seconds and,
when it lists a higher version, shows **"Application update available — Download"**. Download
fetches the APK into the app's own folder; **Install** hands it to Android's installer. The first
time, Android 8+ asks to allow Buendia to install apps ("Install unknown apps → Allow from this
source"); after that the user taps Install again, then Update. Data and settings are kept.

- **The tablet's Wi-Fi needs `captive_portal_mode 0`** (the tablet Wi-Fi fix package
  `buendia-tablet-wifi-fix.zip`, delivered to MSF 2026-10-14; its `README.md` has the steps). Android's download service only runs on a network it
  has validated as having Internet; on the pilot's offline Wi-Fi that holds only with this setting.
  Without it the download waits, with no error shown.
- Only an APK signed with the same key installs over the installed app; any other is refused by
  Android ("App not installed as package conflicts with an existing package").
- The 1.7 field app (drc-pilot) has no working in-app update: move a tablet from it by `adb install -r`
  or by opening the APK from the package server page; later versions update in-app.
