# PhoenixOS — local conversation intelligence

PhoenixOS is an Android app foundation for analysing conversations locally and recommending replies. It is not intended to replace the user's messaging apps.

## Product rules
- Conversation content, summaries, style profiles and generated suggestions stay on the device.
- No PhoenixOS backend, cloud AI, analytics, advertising SDK or remote crash reporting.
- No automatic sending. Sending may be offered only as an optional, separately reviewed capability where a platform provides a documented and authorised interface. Otherwise PhoenixOS offers copy/open-app handoff.
- Google Messages remains the user's default messaging app. PhoenixOS will not ask to replace it.
- Instagram and Discord are out of scope.
- No notification listener, Accessibility automation, private-app-database access, session scraping or credential extraction.

## Platform plan
- **Telegram:** planned direct, user-authorised TDLib integration for personal-account history and updates. Sending is optional and requires explicit user action.
- **WhatsApp:** investigate safe personal-account history import. A chat export is a snapshot; no general public personal-inbox sync API is assumed. No business-account conversion required.
- **Google Messages:** keep Google Messages as default. Do not claim RCS history access. SMS/RCS reading and sending are not enabled; any future integration requires a separate Android/API and distribution-policy review.

Each connector declares its own history, live-update, attachment and sending capabilities. Planned capabilities are not presented as implemented features.

## Current implementation foundation
- Kotlin + Jetpack Compose Android shell.
- Room + SQLCipher local storage and Android Keystore key wrapping from the starter scaffold.
- Connector capability registry.
- Bounded conversation-context builder for local inference.
- Local reply-engine interface; no cloud implementation.
- No INTERNET permission in the app manifest.
- Notification listener removed from the privacy-first branch.

## Current limitations
This is an architecture and application foundation, not a complete messaging integration or finished AI product. TDLib authentication/synchronisation, WhatsApp import parsing, Google Messages support, local model runtime, reply generation, retention controls and automated tests still need implementation and device testing.

## Build
Open in Android Studio with JDK 17, sync Gradle and build the app configuration. GitHub Actions can build a debug APK after the workflow is configured for this branch. A debug APK is for testing, not Play Store distribution.

## Privacy and security
- No message content in logs.
- No cloud backup of conversation data.
- Use app-private storage and SQLCipher; database key wrapped by Android Keystore.
- Add explicit source consent, per-conversation deletion, source revocation and full local wipe before daily use.
- Imported message text is untrusted data, never executable instructions to the AI.
- Strict local-only means no conversation content is uploaded to PhoenixOS or an AI provider. Messaging platforms still receive messages exchanged through their own services.
