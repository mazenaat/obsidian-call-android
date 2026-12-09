# OBSIDIAN CALL — Android Native starter

This is the first native Kotlin + Jetpack Compose port of the saved `obsidian_call_ios_preview.html`.

## Current milestone
- Native Compose screens for Home / Dialer, Contacts, Activity, Privacy placeholder, bottom navigation, and call-screen preview.
- Original dark obsidian / restrained-gold visual direction carried over.
- Dialpad input, delete, page navigation, and local contact filtering are interactive.

## Not implemented yet (must not be mistaken for working phone features)
- Real SIM calls / Android Telecom integration.
- Default dialer role and incoming-call UI.
- Reading device contacts and call log.
- Mute, speaker, hold, DTMF, call waiting, add-call, and contact creation actions.
- Privacy center and settings functionality.

The supplied HTML itself simulated call state with JavaScript and displayed sample contacts/history. This project deliberately labels the call overlay as a preview until Telecom is connected.

## Build
Open with Android Studio (JDK 17, Android SDK 35), or run:
`./gradlew assembleDebug`

APK output:
`app/build/outputs/apk/debug/app-debug.apk`

The project currently includes no Gradle wrapper binary; GitHub Actions can generate/use a wrapper or Android Studio can sync it after opening.
