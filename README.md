# PhoenixOS Android — foundation scaffold

This is the initial Android-native foundation for PhoenixOS.

## Current scope
- Kotlin + Jetpack Compose application shell.
- Opt-in Android notification listener for Instagram, WhatsApp, Telegram, Discord and common Android Messages/SMS clients.
- Local Room database configured with SQLCipher.
- SQLCipher passphrase wrapped using an Android Keystore AES-GCM key.
- No application backend and no external AI calls.

## Important limitations
Notification capture for Android Messages is not a full SMS/RCS API. It captures supported message notifications only; it does not read the complete SMS/RCS inbox or send SMS. Notifications may be truncated, grouped, hidden by device settings, or unavailable for a particular message type. The user must explicitly grant notification access in Android settings.

This build does not yet send messages, generate AI replies, or connect to platform APIs. Sending must be implemented separately for each platform using permitted APIs or supported Android notification reply actions. Discord user-account self-bot automation is prohibited and will not be implemented.

## Build
Open this folder in Android Studio (JDK 17 recommended), allow Gradle sync, then build the `app` configuration. This scaffold is a starting point and has not been device-tested.

## Privacy notes
- `allowBackup=false` prevents ordinary Android app backup of this app's data.
- No INTERNET permission is declared in the manifest.
- No external network client is included.
- Notification content is sensitive. Add retention controls, delete/export controls, sender filtering, and a clear capture indicator before daily use.
- Keystore key loss (for example, app data reset or uninstall) can make the encrypted database unrecoverable. There is deliberately no cloud recovery path.

## Next implementation milestones
1. Add tests for notification parsing, deduplication and data retention.
2. Add conversation grouping and a review/delete interface.
3. Integrate a local inference runtime and a small on-device model.
4. Build reply drafting and user-controlled style profiles.
5. Add per-platform send capability only where officially supported.
6. Add explicit automatic-reply rules, allowlists, rate limits and a kill switch.

## Build an APK with GitHub Actions
A push to `main` triggers the **Build Android APK** workflow. The workflow creates a debug APK artifact named `PhoenixOS-debug-apk`. This is a testing build, not a signed release APK.

<!-- CI trigger commit: workflow added; validate debug APK build. -->
