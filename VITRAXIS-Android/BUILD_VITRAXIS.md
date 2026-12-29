# Build VITRAXIS for Android

1. Open this folder in Android Studio (Hedgehog or newer).
2. Allow Gradle sync and install the Android SDK platform 34 and build tools requested by the project.
3. Select the `app` run configuration and build the debug APK using **Build → Build APK(s)**.
4. Android Studio places the debug APK under `app/build/outputs/apk/debug/`.

The launcher label, app icon, splash screen, wordmark, chat palette, and background selector are branded as VITRAXIS. The package/application ID is retained as `com.neelabh.omen` so an existing installation can be upgraded without changing its Android identity or losing app data.

AI connection routing is kept internal to the app UI. This UI change does not make a client-side credential secret: for a public release, put provider credentials behind a server-side proxy and do not ship shared secrets in the APK.
