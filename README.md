# Fluence for Android

Native Android client for [Fluence](https://github.com/neerajsa/fluence).

## Build and install

Use JDK 17 and Android SDK 35 (build-tools 35.0.0). Set `ANDROID_HOME`
or use an Android Studio-generated `local.properties`. For an emulator,
create a Pixel 7 AVD named `fluence_api35` with the API 35 Google APIs x86_64
image. The app supports Android 8.0 (API 26) and later.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The APK can also be installed on a phone using its file installer; enable
installation from that source if Android asks. The debug build is for testing.
Keep any release signing key private and retain the same signing identity for updates.

## Connect to a server

In a local checkout of the web repository, run an isolated mock server:

```sh
FLUENCE_AI_PROVIDER=mock FLUENCE_REPOSITORY=local FLUENCE_JOB_RUNNER=local \
  FLUENCE_LOCAL_DB_PATH="$PWD/.playwright-tmp/android-mock-db.json" \
  FLUENCE_LOCAL_AUDIO_ROOT="$PWD/.playwright-tmp/android-mock-audio" \
  npm run dev -- -H 127.0.0.1 -p 3000
```

The debug app defaults to `http://10.0.2.2:3000` (the emulator's alias for its
host). Open **Settings** to change the base URL. For a physical Android device
over USB you can run `adb reverse tcp:3000 tcp:3000` and use
`http://127.0.0.1:3000` in the debug app. Cleartext HTTP is debug-only; use
HTTPS for a hosted server and never enter a production key on an HTTP origin.

For a private server that expects `x-fluence-access-key`, enter its key in
**Settings → Access key**. Leave it blank for mock. A blank field keeps the
saved key for that origin; **Clear saved key** removes it when you save. The
app encrypts it in private storage with Android Keystore and excludes it from
cross-origin redirects. No provider or Supabase credentials belong in the APK.

Tap **Start practice**, grant mic permission, record and send a turn, then
try the hint ladder, turn feedback, and **Finish session** for the report.
A fresh app install gets its own guest identity; it does not share browser
history merely by pointing at the same server. Testing against a live AI
server can spend credits. See [web parity](docs/web-parity.md).
