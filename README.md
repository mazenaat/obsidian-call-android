# OBSIDIAN CALL — Kotlin Native rebuild

This branch is the native Android implementation track. The existing design direction is retained: dark charcoal surfaces, restrained gold accents, circular dial keys and a rounded bottom navigation bar. The app's interactive phone features are implemented in Kotlin/Jetpack Compose and Android Telecom; the dialer runtime does not use WebView.

## Implemented in source

- Native keypad input, backspace and safe drawing insets for status/navigation bars.
- Android default dialer role request (RoleManager on Android 10+, legacy dialer request on earlier supported versions).
- TelecomManager outgoing call placement, including passing a selected cellular PhoneAccountHandle when multiple SIM accounts are available.
- InCallService registration and a native in-call activity for ringing, connecting, active, held and disconnected states.
- Incoming answer/reject, hang-up, mute, speaker/earpiece routing, hold/resume, DTMF keypad and basic call switching when multiple Telecom calls are present.
- Contacts provider reading, contact search and local starred/favorites updates.
- Call-log reading with call type, timestamp and duration.
- Settings/privacy screen showing dialer-role and permission status.

## Platform and verification limits

- Call recording is intentionally not claimed or implemented: standard third-party apps do not have a universally available public API for recording cellular call audio. Availability depends on OEM/system privileges and local policy.
- SIM chooser options depend on the phone exposing cellular SIM PhoneAccounts and the user granting phone-state access.
- The source has not yet passed a fresh Android build in this branch and has not been installed or tested on the target Motorola device. Do not treat source commits or an earlier APK artifact as proof of a working build.
- Device-level tests are still required for incoming/outgoing calls, dual-SIM routing, lock-screen behavior, call waiting, Bluetooth routing, permissions and return navigation.

## Build

The same CI workflow is present on the base branch so pull requests can be validated before integration.

The GitHub Actions workflow is configured to build a debug APK with JDK 17, Android SDK 35 and Gradle 8.9. A successful CI run and a device test are required before release.
