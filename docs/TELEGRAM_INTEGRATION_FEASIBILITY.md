# Telegram integration feasibility and compliance gate

**Status: TDLib is technically feasible, but Telegram-data use by PhoenixOS AI is blocked pending written clarification or permission. No Telegram connector code or dependency should be added before this gate is resolved.**

## Executive decision

TDLib supports Android and Java/JNI integration, asynchronous requests and ordered update delivery. It can maintain an encrypted local database using a user-provided encryption key. A user-authorized account connection and incremental chat-history sync are technically possible.

However, Telegram's current API Terms of Service, section 1.5, state that developers are prohibited from using, accessing or aggregating data obtained from the Telegram platform to train, fine-tune, or otherwise engage in the development, enhancement or deployment of AI/ML models and similar technologies.

PhoenixOS is explicitly an AI-enabled conversation application. Passing Telegram messages into its local context engine, prompt builder, summaries, topic indexes, writing-style analysis, embeddings, or other AI features could fall within that restriction. Local/on-device processing should not be assumed to create an exemption. This is a release-blocking policy question, not merely a technical implementation detail.

**Do not implement a TDLib connector that feeds Telegram content into PhoenixOS AI unless Telegram provides written clarification/permission or a reviewed architecture demonstrably complies with the current terms.** Do not treat Telegram Desktop export files as a workaround; their separate policy treatment has not been established here.

## Official technical facts

- TDLib is cross-platform and supports Android. It provides Java bindings through JNI.
- TDLib is asynchronous. Applications must handle responses and updates in receive order; update handling is central to correct chat and message state.
- TDLib can maintain a local message database and encrypt local data with a user-provided key.
- Authorization is state-driven. The app must handle the authorization-state updates and provide its own `api_id` and `api_hash`, local database directory, and other TDLib parameters.
- Chat history is paginated using `getChatHistory`; responses may contain fewer messages than requested, so the app must continue from the last received message ID.
- Telegram requires third-party API clients to obtain their own `api_id`. A sample API ID embedded in source is not suitable for production.
- Telegram's API terms require prominent disclosure that the app uses Telegram's API, including in the app-store description and in-app introduction. The app title must not include “Telegram” unless preceded by “Unofficial”, and the official Telegram logo must not be used.
- If an app accesses Telegram channels, the API terms require support for official sponsored messages.

## Required policy gate

Before implementation, obtain a written answer from Telegram or qualified counsel addressing whether PhoenixOS may:
1. Connect to a user's Telegram account through TDLib.
2. locally retain Telegram messages for ordinary archive/search functionality.
3. process Telegram message content with on-device AI for reply suggestions, summaries, topic retrieval, writing-style analysis, or relationship insights.
4. include Telegram content in derived indexes or model prompts.
5. retain derived AI outputs after the source is revoked or deleted.

Until the AI-use question is resolved, Telegram data must not enter any PhoenixOS AI or intelligence pipeline. An archive-only connector would still need a separate review of the applicable API and content terms.

## Architecture requirements if permission is obtained

1. **Explicit account authorization:** User-initiated login only. Support TDLib authorization states, verification codes, QR/passkey flows where supported, and two-step verification. Never log credentials, codes, passwords, API hashes, session tokens, or authorization objects.
2. **Application credentials:** Use a PhoenixOS-owned `api_id`/`api_hash`; never ship Telegram's sample credentials. Keep secrets out of source control and public CI logs.
3. **Local session storage:** Use app-private storage and a dedicated user-provided/generated encryption key held through the app's protected key lifecycle. Keep TDLib's database separate from PhoenixOS's encrypted archive until a safe, explicit import boundary is implemented.
4. **Ordered asynchronous processing:** Use one serialized update dispatcher, correlate requests and responses, and apply TDLib updates in receive order. Never block the UI thread.
5. **Incremental history sync:** Page `getChatHistory` correctly; persist stable Telegram chat/message identifiers and source provenance; make re-import idempotent; handle edits, deletions, media and partial responses.
6. **Consent and revocation:** Per-account and per-chat consent, clear sync scope, pause/disconnect, deletion of local session/archive data, and visible source attribution.
7. **Sending:** Keep message sending disabled by default. If ever introduced, require an explicit user action for each send and clear confirmation of destination and content. No background or inferred sending.
8. **Channel compliance and product transparency:** Review sponsored-message obligations, app-store disclosure, naming and trademark restrictions before any release.
9. **Testing:** Use Telegram test data centres before production authorization; test login, 2FA, flood limits, update ordering, history pagination, reconnection, duplicate prevention, revocation and local deletion.

## Current scope decision

- No TDLib dependency, native binaries, login screen, authorization flow, message sync, or Telegram account data has been added.
- Telegram work remains blocked at the compliance gate above.
- Continue unrelated PhoenixOS work and other integrations whose platform terms permit the intended local AI use.
- Revisit this decision only after the policy question is resolved and documented.

## Official references

- [Telegram API Terms of Service](https://core.telegram.org/api/terms) — especially section 1.5 (AI/ML restrictions), plus transparency and channel obligations.
- [TDLib overview](https://core.telegram.org/tdlib/) — Android support, Java/JNI bindings, local encryption and asynchronous design.
- [TDLib getting started](https://core.telegram.org/tdlib/getting-started) — authorization, required parameters, update ordering, chat lists and history pagination.
- [Telegram user authorization](https://core.telegram.org/api/auth) — supported authorization and two-step verification flows.
- [Creating a Telegram application](https://core.telegram.org/api/obtaining_api_id) — obtaining the app's own API credentials.
