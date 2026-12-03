# Stickers r (StickersR)

Android application built with Kotlin and Jetpack Compose.

## Requirements
- Android Studio with JDK 17, or GitHub Actions.
- Android SDK Platform 34 and Build Tools 34.0.0.

## Build with GitHub Actions
1. Upload the complete `StickersR` folder to the root of a GitHub repository.
2. Open the **Actions** tab.
3. Run **Build Stickers r APK** (or push a commit to trigger it).
4. Download the `StickersR-APK` artifact from the completed workflow run.

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Build locally
Open the folder in Android Studio, allow Gradle sync, then run `:app:assembleDebug`.

## Notes
- The app's image editing and sticker processing are designed to run locally.
- The bundled font is `app/src/main/res/font/lilita_one.ttf`; keep it in place.
- The project was statically reviewed and build configuration was aligned, but this environment does not contain the Android SDK/Gradle installation needed to certify a successful APK build. Verify the first build in GitHub Actions.
