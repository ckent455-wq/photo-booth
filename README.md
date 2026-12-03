# Photo Booth

An Android photo booth from Traingle Studios. Guests tap the camera to take three timed photos, then save or share the finished picture. Owners can import a custom template with three light rectangular photo areas; the app attempts to find them automatically.

## Use

The guest screen displays the selected template. Tap the camera button to begin. Each photo is taken after a countdown, and individual photos can be retaken from the finished screen. The completed picture can be saved to Pictures/Photo Booth or shared with another app. After 90 seconds without interaction on the finished screen, the app returns to the welcome screen.

To manage a template or select a 3-, 5-, or 10-second countdown, tap the top-left corner of the welcome screen five times quickly. Choose an image and adjust the three photo areas if needed. This gesture hides settings from casual view; it is not a security boundary.

The host menu's **Updates** button checks the latest public GitHub release. When a newer numbered release has an APK, the app can download it and open Android's installer. Android may ask the host to allow installs from Photo Booth and to confirm the update. Only an APK signed with the same key as the installed app can update it; debug and release builds use different keys. Release tags must be numeric versions such as `v1.2.0`, each release must attach the signed APK, and every update must increase both the app's `versionName` and `versionCode` in `app/build.gradle`.

## Build

Open the project in Android Studio with Android SDK 36 and a compatible JDK. The app requires Android 10 (API 29) or later and a camera. `gradlew assembleDebug` builds a development APK.

For a signed release, create a private keystore and place a properties file outside this repository at `~/.photobooth/signing.properties`, or set `PHOTOBOOTH_SIGNING_PROPERTIES` to its path. The file must define `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. Run `gradlew assembleRelease`. Never commit the signing key or passwords. Back up the key securely: future updates must use the same signing key.

The example Christmas and Halloween template images are included in this repository. The pixel camera artwork and editable LibreSprite file are under `icon-preview/`.
