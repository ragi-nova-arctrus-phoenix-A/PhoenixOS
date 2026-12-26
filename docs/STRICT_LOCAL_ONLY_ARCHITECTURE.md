# PhoenixOS Strict Local-Only Security Architecture

**Policy:** Conversation content must never leave the device through PhoenixOS. No PhoenixOS backend, cloud AI, telemetry, crash-report payloads, remote logging, advertising SDKs, or third-party content processors.

This policy is stricter than simply "AI runs locally". It applies to ingestion, indexing, inference, diagnostics, backups, exports, and reply handling.

## 1. Non-negotiable privacy invariants

1. Message bodies, attachments, contact identifiers, conversation metadata, embeddings, summaries, style profiles, and generated replies remain on-device.
2. No PhoenixOS-controlled network request may contain conversation content or derived personal conversation data.
3. No cloud model, remote vector database, analytics SDK, remote crash reporter, or app-owned sync service.
4. Network access is disabled by default. Any future platform integration must be reviewed as a separate, narrowly scoped exception and must not upload conversation history to PhoenixOS infrastructure.
5. A reply sent through a messaging platform is an intentional disclosure to that platform and its recipient. Under the strictest interpretation of this policy, PhoenixOS will draft locally and hand off to the platform app for the user to send; PhoenixOS will not silently transmit replies.
6. No bypass of app sandboxes, private databases, encryption, browser sessions, cookies, tokens, or platform access controls.

## 2. Android application layers

- **Presentation:** Jetpack Compose UI. No message text in analytics, logs, accessibility descriptions beyond what the UI requires, or debug overlays.
- **Permission broker:** Requests only the minimum permission for a user-invoked feature. No notification listener, Accessibility Service, broad storage permission, SMS role, or contacts permission by default.
- **Source adapters:** Pluggable adapters for documented, user-authorised local sources only. Each adapter declares exactly what it can read, how consent is granted, and whether access persists.
- **Import pipeline:** Parse in an isolated, bounded worker; validate file type and size; reject malformed or unsupported input; normalise timestamps and identifiers; deduplicate using local keyed hashes; never execute imported content.
- **Local data layer:** Room with SQLCipher. Database key generated/wrapped with Android Keystore AES-GCM. Keep keys out of preferences, logs, backups, and source control.
- **Local AI layer:** On-device inference only. Load model on demand, use bounded context windows, release memory after inference, and keep prompts/results in memory only as long as needed.
- **Reply handoff:** Draft locally, then use Android Sharesheet/copy/open-app handoff. No background sending under strict local-only mode.
- **Background scheduler:** WorkManager only for checking authorised local files or other explicitly supported local sources. No polling websites, scraping web sessions, or permanent foreground service.

## 3. Data acquisition reality and supported boundaries

Android application sandboxing prevents PhoenixOS from freely reading WhatsApp, Instagram, Telegram, Discord, or Android Messages private databases. A user granting ordinary file access does not override those sandboxes.

Supported acquisition paths may include:
- Files the user explicitly selects through Storage Access Framework.
- A folder the user explicitly grants access to, where a platform or user workflow actually places supported exports.
- Android Sharesheet content explicitly sent to PhoenixOS.
- Documented local APIs or official integrations after a separate security and policy review.

Important limitations:
- A WhatsApp chat export is a snapshot; PhoenixOS cannot assume it will be automatically refreshed. WorkManager can notice a new/changed export in a granted folder, but cannot make WhatsApp write updated exports there.
- Telegram Bot API only exposes bot-authorised conversations and updates, not a user's complete personal account history.
- Discord self-bots and authenticated web-session scraping are not acceptable.
- Instagram messaging API access is limited to eligible use cases/accounts; it is not a general personal-inbox API.
- WhatsApp Business APIs are not a general-purpose personal inbox reader.
- Android Messages/SMS access requires a distinct permission/default-role and Play policy review; do not add it by default.

If a source does not provide a documented, user-authorised way to obtain data, mark that source as **manual import / unsupported for automatic sync**. Never invent an adapter that relies on private storage or UI scraping.

## 4. Storage and cryptographic controls

- SQLCipher for the local message database; use a fresh random database passphrase.
- Wrap the passphrase with an Android Keystore AES-GCM key. Prefer hardware-backed protection when available, but do not claim hardware backing unless verified on-device.
- Use authenticated encryption and unique nonces as required by the chosen cryptographic API.
- Exclude sensitive data from Android backup, device transfer and cloud backup; verify manifest and backup-rule behaviour on supported Android versions.
- Store attachments in app-private storage; encrypt them at rest or avoid retaining them unless necessary.
- Provide per-conversation deletion and full local wipe. Per-conversation deletion is implemented in the archive UI; full local wipe and explicit source-access revocation remain pre-release requirements. Explain that flash storage wear-levelling may prevent forensic-guaranteed overwrite.
- No plaintext export by default. Any user-requested export must be explicit, scoped, and accompanied by a clear warning.

## 5. Network and build policy

- Remove INTERNET permission while the app has no approved network-dependent feature.
- Add automated manifest checks in CI to fail if INTERNET, notification listener, Accessibility Service, SMS permissions, contacts permissions, or broad storage permissions appear without an explicit reviewed change.
- No telemetry or analytics dependencies.
- Keep dependency versions pinned; review transitive dependencies and SDK permissions.
- Reproducible-build improvements and dependency/SBOM auditing should be added before release.
- When network access is later needed for app updates or store delivery, it must not include conversation content. Prefer OS-managed app updates rather than in-app content upload.

## 6. Background and memory budget

- WorkManager jobs should be opportunistic, battery-aware, network-independent and constrained to local file/source checks.
- Process imports in bounded chunks; enforce file-size, decompression, record-count and parsing-time limits.
- Do not keep a service alive continuously.
- Load the quantized on-device model only when the user invokes analysis or reply drafting; unload/release resources after idle completion.
- Persist a local sync cursor/checksum, not a cloud cursor.

## 7. Threat model and defensive handling

Threats include a stolen/unlocked device, malicious imported files, compromised dependencies, accidental logging, backup leakage, other apps attempting to access private files, and prompt injection embedded in messages.

Controls:
- Android app sandbox; no exported components unless necessary; validate every intent and URI.
- Use URI permission grants narrowly and release them when no longer needed.
- Parse untrusted imports as data, never as executable instructions. Treat message content as untrusted input to AI; system policy must remain separate from message text.
- Redact secrets and message bodies from logs; in production, disable verbose logging.
- Add database integrity checks, migration tests, parser fuzz tests, and tests for deletion/retention.
- Lock sensitive screens and redact recent-app previews where appropriate.
- Clearly disclose that device compromise, root access, malicious keyboards, screenshots, and the messaging platform itself are outside PhoenixOS's ability to fully protect.

## 8. User-facing consent and controls

- Explain each source, exact data types, purpose, storage location, and revocation path before requesting access.
- Show connected sources and last import time.
- Provide pause sync, revoke access, delete source data, delete conversation, and wipe all data controls.
- Default retention should be minimal and configurable.
- No automatic reply sending. User reviews and sends via the original platform app.

## 9. Implementation order

1. Remove notification-listener service and its manifest permission/intent filter.
2. Add a source registry and SAF-based import adapter with explicit file/folder consent.
3. Build safe parsers, bounded import jobs, deduplication and incremental re-import.
4. Add encrypted local conversation browser and retention/deletion controls.
5. Add local-only inference behind an explicit user action.
6. Add reply drafting and platform-app handoff.
7. Add CI policy tests for manifest permissions, network dependencies and accidental logging.
8. Evaluate each official platform integration separately; do not weaken the invariant that PhoenixOS never uploads conversation content to its own or an AI provider's servers.

## 10. Honest capability statement

Strict Local-Only improves confidentiality but limits automatic acquisition. PhoenixOS cannot continuously read private conversations from other apps unless those apps expose a documented, user-authorised interface. Where no such interface exists, the feature must remain manual import or unavailable. This is a platform security boundary, not a problem to solve with scraping or permission tricks.


## Dependency manifest enforcement

The application manifest explicitly removes android.permission.INTERNET during manifest merging using the Android tools:node="remove" directive. This prevents a transitive local-runtime or bundled on-device ML dependency from silently adding network capability to the installed app. The test-only workflow checks both the source manifest and the fully merged debug manifest; the final APK verifier independently checks the packaged manifest. A dependency that needs network access is not accepted into the PhoenixOS runtime.


## Why the merged INTERNET permission is unnecessary

- PhoenixOS uses the bundled ML Kit artifacts (com.google.mlkit:text-recognition, text-recognition-devanagari and image-labeling), not the Google Play Services unbundled variants. Google documents that bundled models are statically linked into the app and are available immediately without a model download: https://developers.google.com/ml-kit/tips/installation-paths
- The LiteRT-LM engine loads a user-imported .litertlm file from a local path. Google's Android guidance says INTERNET is needed when the app downloads the model, not for local inference: https://developers.google.com/edge/litert-lm/android
- sherpa-onnx receives a user-imported local ONNX model directory and performs local inference. PhoenixOS has no remote speech endpoint.
- The source manifest removes transitive INTERNET declarations with tools:node=remove; CI verifies the merged manifest and the final APK verifier checks the packaged manifest.
