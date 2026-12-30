# Kettchup TT

Android TV and phone app for Kettchup TT, built with Jetpack Compose for TV.

## Install

Download the latest build: **https://github.com/Gunsession/KettchupTV/releases/latest/download/KettchupTT.apk**

Installed copies check this repo's latest release on launch and offer the update in-app.

## Build

Needs JDK 17+ and the Android SDK. Create `local.properties` (never committed):

```
sdk.dir=...
kettchup.apiToken=...
kettchup.storeFile=path/to/kettchup.jks
kettchup.storePassword=...
kettchup.keyAlias=kettchup
kettchup.keyPassword=...
```

Then `./gradlew assembleRelease`.

## Releasing an update

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `./gradlew assembleRelease`
3. Copy `app/build/outputs/apk/release/app-release.apk` to `KettchupTT.apk`, then `gh release create vX.Y.Z KettchupTT.apk --title vX.Y.Z --notes "..."`
   (the asset must be named `KettchupTT.apk` so the direct link above keeps working)

Every build must be signed with the same key, or Android refuses the update.
