# Android 15 UX fixes

This branch implements the first four approved usability requirements.

## Safe system areas
- The main dialer WebView and in-call WebView apply status-bar, navigation-bar, and display-cutout insets to their view padding.
- System-bar and cutout insets are removed from the insets forwarded to WebView after being applied, while IME insets remain available for keyboard resizing.
- Status and navigation bar icon contrast follows the device light/dark configuration.

## Touch behavior
- Native WebView long-click handling is disabled for the app surfaces.
- CSS and JavaScript suppress browser-style text selection and context menus outside editable fields.
- Text inputs and textareas remain selectable/editable.

## Back navigation
- Android Back is first offered to the app's internal navigation handler.
- Open contact details, settings, incoming-call UI, and in-call UI are dismissed before leaving the activity.
- Secondary tabs return to the dialpad before the activity is allowed to finish.

## Dynamic system colors
- Android 12+ uses the platform Material 3 dynamic light/dark color scheme.
- The WebView receives the dynamic primary, background, foreground, surface, outline, and on-primary colors.
- Older Android versions fall back to wallpaper primary color for the accent and the app's existing light/dark surface palette.

## Validation limits
A successful CI build verifies compilation and APK packaging only. Device-specific touch, layout, dialer-role eligibility, and SIM-call behavior must still be tested on the target Motorola Android 15 device.
