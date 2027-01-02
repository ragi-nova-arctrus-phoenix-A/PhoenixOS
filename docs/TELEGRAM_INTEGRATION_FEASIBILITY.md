# Telegram integration feasibility and compliance gate

**Status: Telegram contacts-only JSON import is implemented for names and phone numbers as a non-AI feature. Telegram Desktop does provide an official JSON/HTML chat-history export, but PhoenixOS does not currently import, search or process that history. Exportability is not a compliance exemption: archive-only storage/search and AI/ML use remain separately gated by the published content-licensing terms, including the narrow requirement for explicit, informed, affirmative and continuing consent from every relevant participant for the specific chat/context. No TDLib account connection or message connector is included.**

## Executive decision

TDLib supports Android and Java/JNI integration, asynchronous requests and ordered update delivery. It can maintain an encrypted local database using a user-provided encryption key. A user-authorized account connection and incremental chat-history sync are technically possible.

Telegram's API Terms of Service, section 1.5, incorporates its Terms of Service for Content Licensing and AI Scraping. Those terms prohibit scraping, indexing, harvesting, aggregating or using data obtained from Telegram to train, fine-tune, validate, benchmark, develop, enhance or deploy AI/ML systems.

The current Content Licensing terms also describe a narrow exception: all relevant users must individually give explicit, informed, affirmative and continued consent, limited to the specific content and chat, channel or non-global context window for which consent was requested. Consent in one context does not license other chats or the wider platform. A user importing their own account export is not, by itself, proof that every other participant has consented.

PhoenixOS is an AI-enabled conversation application. Feeding Telegram content into local prompts, summaries, topic indexes, writing-style analysis, embeddings, retrieval or relationship insights is therefore not automatically permitted merely because inference runs on-device. The published terms do not state that local execution is an exemption.

**This is a scoped compliance gate, not a permanent ban on Telegram history.** A future per-chat AI path may be possible if it can meet the terms' all-participant, context-specific and continuing-consent requirements, or if Telegram/qualified counsel confirms another compliant basis. Until then, keep Telegram message content out of PhoenixOS AI/ML pipelines. A user-selected Desktop export is not a workaround around the content-licensing terms; whether archive-only storage/search is separately permissible also needs review before release.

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

Before implementation, obtain a written answer from Telegram or qualified counsel addressing:
1. Whether a user-selected Telegram Desktop JSON export may be retained and searched locally for archive-only use.
2. Whether the API and Content Licensing terms apply to that exported-file route in the same way as a TDLib client.
3. How PhoenixOS can obtain, record, scope and revoke explicit, informed, affirmative and continued consent from every relevant participant for each chat/context.
4. Whether per-chat consent permits the specific local AI features proposed (reply drafting, summaries, topic retrieval, writing-style analysis and relationship insights).
5. How edits, deletions, participant changes and consent withdrawal must invalidate derived indexes, prompts and AI outputs.

Until a compliant consent path or authoritative clarification is established, Telegram message content must remain outside all PhoenixOS AI/ML and derived-intelligence pipelines. Archive-only import/search is a separate question and is not enabled by this note.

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

## Current scope decision (updated)

- Telegram message-history import is not a permanent product prohibition, but remains unimplemented pending a compliant data-handling decision. Message content stays excluded from PhoenixOS AI/ML, search/context indexes, summaries, writing-style analysis, relationship insights and reply generation until a per-chat, all-relevant-participant consent flow or authoritative clarification is established.
- The current Telegram Content Licensing terms explicitly describe an exception based on individual, explicit, informed, affirmative and continued consent, scoped to the specific content and chat/context. PhoenixOS must not assume that the exporting user's consent covers other participants.
- Archive-only import/search remains separately gated for review; do not claim that Desktop export is a terms workaround or that local-only processing alone grants permission.
- No TDLib dependency, native binaries, login screen, authorization flow, account sync, message import, attachment import, or sending has been added.
- A deliberately narrow non-AI contact import is available in People: the user selects a Telegram Desktop machine-readable JSON export that contains the Contacts list only. PhoenixOS accepts only the contacts list records and stores first/last name plus phone number as contact-book data.
- The parser rejects exports containing chats or left_chats, so users must export only the Contacts category rather than selecting a full export. Frequent-contact rankings, account metadata, sessions, chat titles, message content and media are not imported.
- This contact-only feature does not create Telegram conversation history, participant links, relationship evidence, or AI eligibility. Any later link to a conversation from another platform remains a separate explicit user action.
- The import is user-initiated, local-only, bounded to 5 MB and 1,000 contacts, and requests no Contacts permission. It does not connect to a Telegram account.
- **Compliance caveat:** Telegram's published AI restrictions are clear for platform data and message content, but the public terms do not provide a definitive legal opinion on every use of exported phone-book records. This is a conservative technical scope, not a legal determination. Reassess if Telegram changes its terms or provides written clarification.
- Continue unrelated PhoenixOS work and other integrations whose platform terms permit the intended local AI use.

## Contacts-only export format

Telegram's official [Data Export Schema](https://core.telegram.org/import-export) defines the contacts list as phone contacts with first_name, last_name and phone_number. The importer deliberately consumes only those fields and rejects any export containing chat collections. It does not parse frequent-contact rankings, account/session data, or chat/message objects.

User workflow: Telegram Desktop → Settings → Advanced → Export Telegram data → select **Contacts only** → Machine-readable JSON → export → choose the resulting result.json in PhoenixOS → People → Telegram contacts (non-AI).

## Official references

- [Telegram Data Export Schema](https://core.telegram.org/import-export) — contacts-only export fields and full-export structure.
- [Telegram API Terms of Service](https://core.telegram.org/api/terms) — especially section 1.5 (AI/ML restrictions), plus transparency and channel obligations.
- [Telegram Terms of Service for Content Licensing](https://telegram.org/tos/content-licensing) — AI/ML restrictions and the explicit, informed, affirmative and continued consent exception.
- [TDLib overview](https://core.telegram.org/tdlib/) — Android support, Java/JNI bindings, local encryption and asynchronous design.
- [TDLib getting started](https://core.telegram.org/tdlib/getting-started) — authorization, required parameters, update ordering, chat lists and history pagination.
- [Telegram user authorization](https://core.telegram.org/api/auth) — supported authorization and two-step verification flows.
- [Creating a Telegram application](https://core.telegram.org/api/obtaining_api_id) — obtaining the app's own API credentials.
