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
- **WhatsApp:** user-selected plain-text chat exports can now be imported locally. This is a snapshot, not live personal-inbox synchronisation. No business-account conversion is required.
- **Google Messages:** keep Google Messages as default. Do not claim RCS history access. SMS/RCS reading and sending are not enabled; any future integration requires a separate Android/API and distribution-policy review.

Each connector declares its own history, live-update, attachment and sending capabilities. Planned capabilities are not presented as implemented features.

## Implemented foundation
- Kotlin + Jetpack Compose Android shell.
- SQLCipher-encrypted Room database with Android Keystore-wrapped key.
- WhatsApp plain-text export picker and on-device parser.
- Imported messages retain sender, timestamp, multiline body and outgoing/incoming classification.
- Duplicate messages from repeated imports are ignored using a local uniqueness index.
- Bounded conversation-context builder and local reply-engine interface.
- No INTERNET permission in the app manifest.
- No notification listener.

## Media intelligence plan
See [Media Intelligence and Zero-Retention Media Handling](docs/MEDIA_INTELLIGENCE.md). Photos, GIFs, videos, audio and other attachments are planned for local analysis and evidence-based sender association. Original media will not be retained by default; processing will use bounded temporary access and preserve only compact derived results where appropriate. This capability is not implemented yet.

## Current limitations
WhatsApp import currently supports text exports only, with a 15 MB file limit. It does not import media, sync new messages automatically, or connect to WhatsApp's private inbox. The sender name entered during import is used to mark outgoing messages. TDLib authentication/synchronisation, Google Messages support, local model runtime, reply generation, retention controls and automated tests still need implementation and device testing.

## Build
Open in Android Studio with JDK 17, sync Gradle and build the app configuration. GitHub Actions can build a debug APK after the workflow is configured for this branch. A debug APK is for testing, not Play Store distribution.

## Privacy and security
- No message content in logs.
- No cloud backup of conversation data.
- Use app-private storage and SQLCipher; database key wrapped by Android Keystore.
- Add explicit source consent, per-conversation deletion, source revocation and full local wipe before daily use.
- Imported message text is untrusted data, never executable instructions to the AI.
- Strict local-only means no conversation content is uploaded to PhoenixOS or an AI provider. Messaging platforms still receive messages exchanged through their own services.
