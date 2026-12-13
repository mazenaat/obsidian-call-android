# OBSIDIAN CALL — Native rebuild

This branch is the clean Kotlin/Jetpack Compose rebuild track. The supplied device screenshot is the visual source of truth: preserve the dial pad geometry, dark charcoal surfaces, green call action, and rounded four-item bottom bar. Do not redesign the UI.

## Current implementation stage
- Native Compose dial pad matching the supplied screenshot's structure.
- Status/navigation bar insets are respected; app content is not laid out under the status bar.
- Dial pad input and backspace are native controls (no WebView text-selection behavior).
- Call action uses Android ACTION_CALL after runtime CALL_PHONE permission.

## Not yet implemented
- Default dialer role and native InCallService UI.
- Native Contacts provider and call-log integration.
- Search, recents, contacts pages and settings behavior.
- SIM selection and full dual-SIM routing.
- Call controls (mute, speaker, hold, DTMF, add call) and incoming-call experience.

Do not treat this milestone as a completed replacement dialer. Those features require Android Telecom integration and device testing.

## Build
GitHub Actions workflow builds a debug APK using JDK 17 and Android SDK 35.
