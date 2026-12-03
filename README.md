# Photo Booth

An Android photo booth from Traingle Studios. Guests tap the camera to take three timed photos, then save or share the finished picture. Owners can import a custom template with three light rectangular photo areas; the app attempts to find them automatically.

## Use

The guest screen displays the selected template. Tap the camera button to begin. Each photo is taken after a three-second countdown. The completed picture can be saved to Pictures/Photo Booth or shared with another app.

To manage a template, tap the top-left corner of the welcome screen five times quickly. Choose an image and adjust the three photo areas if needed. This gesture hides settings from casual view; it is not a security boundary.

## Build

Open the project in Android Studio with Android SDK 36 and a compatible JDK. The app requires Android 10 (API 29) or later and a camera. `gradlew assembleDebug` builds a development APK.

For a signed release, create a private keystore and place a properties file outside this repository at `~/.photobooth/signing.properties`, or set `PHOTOBOOTH_SIGNING_PROPERTIES` to its path. The file must define `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. Run `gradlew assembleRelease`. Never commit the signing key or passwords. Back up the key securely: future updates must use the same signing key.

The example Christmas and Halloween template images are included in this repository. The pixel camera artwork and editable LibreSprite file are under `icon-preview/`.
