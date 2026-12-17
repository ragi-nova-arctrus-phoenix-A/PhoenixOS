# PhoenixOS Master Project Checklist

> **Source of truth:** This is the canonical, version-controlled project checklist. Progress reports and future chat handoffs must use this file rather than abbreviated or reconstructed lists.
>
> **Update rule:** Update this checklist in the same work stream as the implementation it tracks. Mark an item `[x]` only when the implementation exists and the relevant verification has passed. Use `[~]` for partial implementation or implementation awaiting required verification. Keep `[ ]` for pending work. Never infer completion from code presence alone.
>
> **Status legend:** `[x]` implemented and verified; `[~]` partial / awaiting verification; `[ ]` pending or not verified; `[D]` deferred indefinitely by explicit product direction and excluded from active implementation.

## 1. Core app experience, navigation and visual design

### Main structure
- [x] Collapsible navigation drawer foundation
- [x] Local AI landing screen and initial workspace
- [~] Guided Local AI setup checklist for imported history, linked people and loaded local model (PR #132 adds state-driven next steps; CI/device verification pending)
- [x] Tile-based navigation between major sections
- [x] Appearance settings foundation
- [~] Final navigation structure and transitions (five primary destinations are now directly accessible from the bottom bar; final responsive/device verification remains pending)
- [ ] Final Local AI conversation interface
- [ ] Unified visual language across every screen
- [ ] Full coordinated UI redesign to match the approved mockup
- [ ] Consistent navigation behaviour on phone and larger screens

### Main screens
- [ ] Local AI — primary home and conversation workspace
- [ ] People — identities and linked participants
- [ ] Relationship Map — interactive network
- [ ] Conversations — imported conversations and archive
- [ ] Intelligence Profile — communication and writing-style intelligence
- [ ] Settings — appearance, privacy, permissions, integrations and data controls

### Branding and appearance
- [ ] Use supplied phoenix artwork correctly
- [ ] Verify launcher icon
- [ ] Adaptive icon variants
- [ ] Round icon variant
- [ ] Correct splash screen
- [ ] Dark theme
- [ ] Light theme
- [ ] Follow-system appearance
- [ ] Typography and spacing consistency
- [ ] Correct image cropping and sharpness
- [ ] Polished icons and component styling
- [ ] Purposeful animations and transitions
- [ ] Reduced-motion support
- [~] Accessibility and touch-target checks (relationship map now exposes a screen-reader summary and labelled zoom controls; full app-wide audit remains pending)
- [ ] Onboarding screens
- [ ] Clear privacy and permission explanations

## 2. People, identities and relationship intelligence

### Identity management
- [x] Persistent identity database foundation
- [x] Create people manually
- [x] Link sender labels from imported conversations
- [~] Suggest contact-to-chat matches from imported phone numbers with explicit user confirmation (PR #109; CI/device verification pending)
- [x] Rename people
- [x] Unlink sender labels
- [x] Prevent automatic identity merging
- [x] Self-identity filtering foundation
- [ ] Verify self-exclusion across every relevant screen and analysis
- [ ] More complete identity correction and management tools
- [ ] Reliable identity matching across differently named exports

### Profiles and avatars
- [x] People profile foundation
- [x] Offline avatar placeholders
- [~] Import contacts from a user-selected vCard (.vcf) address-book export (PR #108 adds local vCard import; device verification pending)
- [ ] Upload a personal photo
- [ ] Generate or choose an avatar and change it later
- [~] Reset avatar (reset-to-default action added in PR #103; verification pending)
- [ ] Individual relationship profiles
- [~] Detailed per-person timelines (profile message history now groups entries by local calendar day; richer event-level timeline remains pending)
- [~] Use a one-row lookahead for accurate profile-history has-more state and reject stale pagination results after profile switches (PRs #89/#90; consolidated test-only run `49897695573` passed; physical-device verification pending).
- [ ] Richer profile history
- [~] Filter full linked-history search by imported platform (PR #131 adds platform chips and SQL-level filtering before pagination; test-only CI passed; physical-device verification pending)
- [~] Show original platform alongside each message in the person timeline (PR #133 adds platform provenance to timeline previews; CI/device verification pending)
- [~] Summarize imported source-file coverage by platform on each People profile (PR #134 adds deduplicated platform coverage counts; CI/device verification pending)
- [~] Show deduplicated exported-message totals and latest import date per platform in People profiles (PR #142 extends source coverage without presenting import dates as interaction activity; CI/device verification pending)
- [ ] Cross-conversation activity summaries

### Relationship intelligence
- [x] Manual relationship creation
- [x] Confirmed relationship storage
- [x] Relationship Map foundation
- [x] Honeycomb/network map foundation
- [~] Complete interactive honeycomb map (PR #172 adds a deterministic axial-coordinate layout with a central YOU node and two hexagonal rings; broader map polish, CI and device verification remain pending)
- [ ] Represent relationships among all relevant contacts
- [ ] Relationship descriptions and strength
- [ ] Distinguish confirmed relationships from inferred possibilities
- [ ] Evidence and confidence indicators
- [ ] Explain why a relationship was suggested
- [~] Zoom and drag (PR #111 adds pinch/drag pan, zoom controls, reset and transformed hit-testing; CI/device verification pending)
- [~] Screen-reader access to relationship map (summary and zoom labels implemented; confirmed-connection counts now exclude duplicate, malformed and missing-person records, with regression coverage; full app-wide accessibility and device verification pending)
- [~] Search people on map (name search and direct-neighbour expansion already present; verification pending)
- [~] Filter relationships by confirmed relationship label (PR #110 adds filter chips and filtered graph projection; CI pending)
- [~] Tap a person to open their profile (direct map-to-People profile navigation added in PR #105; CI pending)
- [~] Tap a connection to inspect details (existing edge selection opens its confirmed label, note and creation date; PR #140 adds direct navigation to either endpoint profile; device verification pending)
- [~] Manual corrections and hiding (existing relationship records can be edited; PR #146 adds a confirmation step before deleting a manually confirmed link and direct edit/remove actions from edge details; corrected-head test-only CI passed on run `49885692104`; physical-device verification remains pending)
- [~] Navigate larger networks in bounded 18-person pages (PR #130 adds paged map projections and Previous/Next controls; test-only CI passed; physical-device verification pending)
- [~] Indicate confirmed links that continue across map pages (PR #135 adds a deduplicated off-page connection notice; CI/device verification pending)
- [ ] Larger-network layout and performance improvements
- [ ] On-device relationship inference

### Conversation archive
- [x] Persistent conversation archive
- [x] Conversation search
- [x] Message-history retrieval
- [x] Per-conversation message search foundation
- [~] Date filters (controls exist in the archive; visual/device verification remains pending)
- [ ] More complete conversation details
- [ ] Improved archive navigation and filtering

## 3. Intelligence Card and evidence-backed insights

### Observation generation
- [x] Insight database and DAO foundation
- [x] Deterministic local insight analyzer
- [x] Evidence records linked to source messages
- [x] Evidence display in People profiles
- [~] Keep evidence lists readable in People profiles: show three supporting messages initially and allow explicit expansion to all evidence; reset expanded state when switching profiles; UI verification pending
- [x] Minimum evidence threshold for recurring-topic observations
- [x] Manual correction of observations
- [x] Dismiss observations
- [x] Delete observations
- [x] Protect user-confirmed observations from silent replacement
- [x] Evidence refresh foundation
- [ ] Actual local-model-generated summaries
- [~] Better communication-style and recurring-topic intelligence (PR #173 removes the recurring-topic 500-message cap; stacked PR #174 extends descriptive communication-pattern statistics to the full linked history in bounded pages; PR #174 CI/device verification pending)
- [ ] Richer relationship context
- [ ] More complete confidence explanations
- [ ] Shared identity/intelligence card across app
- [ ] Full validation of insight generation on realistic datasets

### Reviewable insight updates
- [x] Store proposed updates separately from confirmed observations
- [x] Show visible new-update indicator
- [x] Present existing and proposed observations side by side
- [x] Show supporting evidence for proposed change
- [x] Provide **Accept update**
- [x] Provide **Keep current**
- [x] Preserve previous accepted versions
- [x] Avoid repeatedly showing a dismissed proposal without genuinely new evidence
- [ ] Complete history viewer and review-flow polish
- [ ] Full CI and regression verification of workflow

**Invariant:** Confirmed user corrections must never be silently overwritten by machine-generated changes.

## 4. Writing-Style Identity Check

This is separate from ordinary reply generation.
- [x] Establish baseline from messages confirmed to have been written by the user (explicitly approved outgoing messages only)
- [x] Persist Approve/Reject/Uncertain review decisions through a single-flight save path, refresh the trusted baseline from saved data, preserve the queue on failure, and provide safe Undo (PR #27 behavior; consolidated test-only run `49896232742` passed).
- [x] Analyse vocabulary (per-message vocabulary variety)
- [x] Analyse punctuation
- [x] Analyse sentence structure
- [x] Analyse message structure and length
- [x] Analyse emoji usage
- [x] Analyse abbreviations and informal phrasing
- [~] Analyse tone and recurring writing habits (recurring measurable signals exist; a dedicated tone model remains pending)
- [~] Maintain local writing-style profile (local profile comparison is implemented; persistent profile lifecycle remains pending)
- [x] Analyse TXT chat exports through the supported WhatsApp import/review path
- [x] Analyse screenshots through the reviewed OCR sample path
- [x] OCR screenshot text
- [~] Support other appropriate imported formats (plain-text paste is supported, one outgoing message per line, capped at 2,000)
- [x] Compare samples against confirmed-user baseline (only explicitly approved outgoing messages; selected conversation excluded)
- [x] Highlight differences across 16 measurable style signals
- [x] Show example messages and per-signal baseline/sample values
- [ ] Provide a calibrated likelihood/confidence indicator, not certainty (must not be inferred from the heuristic difference index)
- [x] Avoid treating difference as proof another person wrote something
- [x] Show evidence-volume indicator based on message counts only; do not present it as author probability
- [ ] Confirm suspected match
- [ ] Reject suspected match
- [ ] Mark result uncertain
- [ ] Learn from corrections
- [ ] Never silently rewrite confirmed writing identity
- [x] Keep processing on-device; pasted samples are analysed in memory and are not archived

## 5. Local AI, models and conversation intelligence

### Context engine
- [x] Local context-engine foundation
- [x] Bounded context preparation
- [x] Topic retrieval
- [~] Filter common Devanagari function words, pronouns and low-information modifiers from local lexical indexing and query expansion (expanded regression coverage in PR; test/CI verification pending)
- [x] Recent conversation continuity
- [x] Cross-conversation context foundation
- [ ] Richer cross-chat context
- [ ] Linked-person context
- [ ] Better conversation-history understanding
- [ ] Topic and ongoing-discussion tracking
- [~] Open a selected People profile directly in Local AI context preparation (PR #136 adds a profile-to-Local-AI handoff with explicit person selection; CI/device verification pending)
- [~] Jump from a People profile to the correct paged relationship-map node (PR #138 adds a profile-to-map handoff that clears filters, selects the person and opens their map page; CI/device verification pending)
- [~] Show direct confirmed neighbours in the selected relationship-map node details (PR #139 adds a bounded, name-sorted neighbour preview with profile navigation; CI/device verification pending)
- [~] Connect People intelligence to Local AI (cross-chat reply context now includes a bounded set of user-confirmed notes and active observations with surviving evidence; surfaced to the user and framed as fallible hints)
- [~] Validate context relevance and prevent unrelated information leaking into prompts (Local AI allows inspection, search and direction filtering of every prepared message before generation; broader relevance evaluation remains pending)
- [~] Clarify preview-only filtering and show visible/total prepared message counts in Local AI; UI verification pending

### Reply generation
- [x] Offline starter reply drafts
- [x] Natural reply style
- [x] Friendly reply style
- [x] Thoughtful reply style
- [~] Complete three-alternative reply workflow (three AI/fallback alternatives can be edited in place and copied individually or together; final device UX verification pending)
- [~] Guarantee the latest incoming turn survives bounded prompt sampling, resolve it by timestamp even when caller rows are unsorted, and reject reply prompts when no incoming message exists (regression tests added; verification pending)
- [ ] Improve response quality
- [ ] Learn user's communication style
- [ ] Use relationship context appropriately
- [ ] Better fallback behaviour
- [ ] Test replies against realistic conversations

### Model runtime
- [x] Model-agnostic provider architecture
- [x] LiteRT-LM integration foundation
- [x] CPU inference support
- [x] Streaming generation
- [x] Model loading and unloading
- [x] Memory-release behaviour
- [x] User-selected model import
- [x] Private model storage
- [x] `.litertlm` recognition
- [x] `.gguf` recognition
- [x] `.safetensors` recognition
- [x] Unsupported-format rejection
- [x] Models excluded from APK
- [x] No automatic model downloads
- [x] Bounded prompt construction
- [x] Untrusted-message and prompt-injection safeguards
- [x] Provider registry foundation
- [x] Memory preflight foundation
- [ ] Verify real model loading on target devices
- [ ] Speed and memory benchmarks
- [ ] Reply-quality evaluation
- [~] Settings-based local-model import, replacement, load and removal controls (existing UI supports switching one stored model at a time; multi-model library/selection and target-device verification remain pending)
- [ ] Additional runtime providers
- [ ] Model conversion and compatibility validation
- [ ] Model compatibility profiles
- [ ] Reliable fallback when model cannot load/run

### Media context
- [x] Bounded media descriptions and metadata context foundation
- [ ] More complete image/document/audio/video context integration
- [ ] Verify original media is not unnecessarily copied into prompts
- [ ] Test media processing and memory use on target phone

## 6. Messaging platform integrations

### Telegram
- [~] Contacts-only Telegram Desktop JSON import (PR #163 imports bounded contact name/phone fields only; rejects exports containing chat collections; does not add message content to any PhoenixOS AI/intelligence pipeline; test-only CI passed; real-export/device verification pending)
- [~] TDLib integration investigation (technical feasibility confirmed; Telegram API Terms section 1.5 blocks feeding Telegram data into PhoenixOS AI pending written clarification/permission)
- [D] Telegram message/history import, account connection, live sync, AI analysis, relationship evidence and reply generation (excluded from current scope; do not implement unless the user explicitly revisits the decision and the applicable policy gate is resolved)
- [ ] Properly authorised account connection (not in active scope)
- [ ] Conversation history (not in active scope)
- [ ] Live updates (not in active scope)
- [ ] Optional explicitly enabled sending (not in active scope)
- [ ] Clear capability and permission disclosure

### WhatsApp
- [x] Export TXT parsing foundation
- [x] Snapshot import
- [x] Duplicate-safe import foundation
- [x] Participant identification
- [x] ZIP media matching foundation
- [~] Reuse previously confirmed self-sender aliases across imports only when exactly one incoming sender matches (PR #168; test expectation corrected, latest test-only CI pending)
- [ ] More robust incremental import
- [ ] Matching conversations despite changed export filenames
- [ ] Ongoing personal-account sync investigation
- [ ] Supported attachment handling
- [ ] Verify duplicate prevention with large imports
- [ ] Clear distinction between imported history and live sync

### Google Messages / Android Messages
- [ ] Preserve default SMS-role requirements
- [~] Investigate supported history access (user-selected SMS Backup & Restore XML snapshot import added; no direct Google Messages access, default SMS role, MMS or RCS)
- [ ] Handle live updates only where permitted
- [ ] Respect Android restrictions
- [x] Do not claim unsupported RCS access or sending (SMS export UI explicitly excludes MMS/RCS, live updates and sending)

### Other platforms
- [~] Import Instagram and Messenger text from user-selected Meta messages JSON exports (PR #112 adds per-thread import; PR #113 adds multi-file selection with per-file failure isolation; device verification pending)
- [~] Preserve confirmed Meta self-sender aliases and allow an explicit correction to classify already-imported messages as outgoing without duplicating the source (PR #169; test-only CI pending)
- [ ] Instagram live API/account connection investigation
- [ ] Discord capability investigation
- [ ] Connector architecture for future supported platforms
- [ ] Clear distinction between history, live updates, attachments and sending
- [ ] Explicitly disclose what each connector can and cannot do

## 7. Privacy, security and data control

### Core privacy
- [x] Local-only architecture foundation
- [x] SQLCipher encrypted database foundation
- [x] Android Keystore-backed key storage
- [x] Explicit import flow
- [x] Import provenance foundation
- [x] Temporary media safeguards
- [ ] Secure database-key lifecycle
- [~] Complete local-data wipe (PR #164 requires Android device-credential re-authentication plus typed ERASE confirmation; deletes the encrypted database/SQLite sidecars before the wrapped key and Keystore alias; clears only PhoenixOS-owned temporary media; test-only CI passed, device verification pending. This is Android screen-lock authentication, not a separate PhoenixOS password.)
- [ ] Per-source consent
- [~] Per-source revocation (PR #117 adds transactional deletion with shared-message retention, message-derived evidence cleanup, sender projection refresh and explicit confirmation; PR #118 adds a pre-confirmation unique/shared-message impact preview with atomic recheck; test-only run `49815098420` passed; device verification pending)
- [~] Per-conversation deletion (implementation added in PR #102; latest test-only CI pending)
- [ ] Per-conversation reset
- [ ] Secure app lock and protection
- [ ] Verify no plaintext secrets in logs
- [ ] Verify no unsafe backup paths
- [ ] Malformed-import protections
- [ ] Large-import protections
- [ ] Recovery from interrupted imports
- [ ] Verify database migration reliability
- [ ] Verify no analytics
- [ ] Verify no cloud AI
- [ ] Verify no remote conversation storage
- [~] Scoped temporary cache maintenance (Settings reports PhoenixOS-owned temporary processing cache and can clean stale files; imported data, models and encrypted database are excluded)
- [ ] Verify no ads
- [ ] Verify no crash reporting without explicit product/privacy decision
- [ ] Verify network behaviour and permissions

### Database and restore safety

> **Product direction (2026-12-15): Backup and restore are suspended indefinitely.** Do not implement, extend, expose, test, or schedule backup/restore workflows, startup recovery coordination, or restore fault-injection work unless the user explicitly reinstates them. Existing groundwork is inert and must not be represented as a usable feature. Continue unrelated privacy work such as source revocation and local data deletion.
- [D] Durable restore journal primitive (suspended; excluded from mainline integration)
- [D] Recovery planner primitive (suspended; excluded from mainline integration)
- [D] Rollback-key custody primitive (suspended; excluded from mainline integration)
- [x] Database file-set fingerprint observer
- [x] Process-wide maintenance gate
- [x] Coroutine-scoped lease API
- [x] Repository-wide production Kotlin database-access audit (all 55 `app/src/main/java` Kotlin files scanned; every discovered `LocalDatabase.get` call is inside `DatabaseAccess.scope.withAccess`; no alternate direct Room accessor call was found)
- [~] Enforced Room accessor lease marker bound to the exact process-wide gate (a separately constructed gate cannot authorize Room access; latest CI revalidation pending)
- [x] Controlled Room close-for-maintenance hook (PR #19; process-gate identity enforced and isolated close/reopen instrumentation test passed in run `49253015505`)
- [x] Fail-fast detection of reentrant lease requests that would deadlock (PR #21; regression tests for ACCESS→MAINTENANCE, MAINTENANCE→ACCESS and nested MAINTENANCE passed in unit/instrumentation run `49253015505`)
- [ ] Complete Room close/reopen lifecycle and startup ownership
- [D] Startup recovery before Compose
- [D] Full restore coordinator
- [D] Database and wrapped-key pair validation
- [D] Preserve SQLite sidecars consistently
- [D] Crash/fault-injection testing at every restore phase
- [D] Verify rollback after interrupted installation
- [D] Backup/restore workflows (suspended indefinitely; do not resume without explicit user approval)

## 8. Build, testing and release quality

- [x] Automated Android CI workflow
- [x] Clean-checkout build foundation
- [x] Unit-test workflow
- [x] Database migration instrumentation workflow definition
- [ ] Complete unit-test regression coverage
- [ ] Complete migration instrumentation coverage
- [~] Reliable emulator instrumentation execution (PR #22; replaces the failing UTP install path with explicit ADB installs; latest validation pending)
- [ ] Import and ZIP/media regression tests
- [ ] AI runtime tests
- [ ] Privacy and security tests
- [D] Restore/recovery fault-injection tests
- [ ] Physical-device testing
- [ ] Lava Blaze 5G testing (6 GB RAM / 128 GB storage)
- [ ] Additional device compatibility testing
- [ ] CPU performance checks
- [ ] Memory benchmarks
- [ ] Battery and background-work checks
- [ ] Startup performance
- [ ] UI visual verification
- [ ] Accessibility checks
- [ ] Final release validation

## Preserved user requirements and project guardrails

> This section is a durable engineering handoff distilled from the user's important project instructions. It is intentionally not a transcript of private chats. These constraints take precedence over older exploratory ideas where the two conflict. Keep this section current when the user changes direction.

### Product purpose and privacy boundary
- The product is an Android-first, local social-conversation assistant. Its primary job is to understand authorised conversation history, build user-controlled people/relationship context, and suggest replies.
- Preserve the user's explicit privacy requirement: **No outbound conversation data.** Conversation content, identities, imported media and derived private insights must remain on-device. Do not send them to PhoenixOS servers, cloud AI, remote storage, analytics, advertising systems or third-party services.
- Do not introduce telemetry, ads, crash reporting, remote diagnostics or content uploads without an explicit product/privacy decision from the user.
- Use documented, authorised platform interfaces and user-selected exports only. Never use private-database/key/backup extraction, cookie or session scraping, accessibility-service surveillance, self-bots, covert notification capture or business-account conversion as a shortcut.
- Do not claim unsupported access. If a platform capability is unavailable or policy-blocked, label it unsupported/deferred instead of shipping a misleading partial connector.

### Platform scope and hard exclusions
- WhatsApp: support authorised TXT/ZIP exports and robust cumulative import. Do not assume personal-account live sync is available; keep it a separately investigated capability.
- Instagram and Messenger: support user-selected Meta export JSON/ZIP files. Instagram was re-added for export-based support after the user confirmed export availability; do not require conversion to a business account. Live API access remains a separate feasibility question.
- Telegram: the current decision is **contacts-only, non-AI import**. The bounded Telegram Desktop contacts JSON importer may read contact name/phone fields only. Reject chat/message collections. Telegram messages, chat history and message-derived data must not enter AI prompts, summaries, search/context indexes, writing-style analysis, relationship evidence, insight generation or reply suggestions. No TDLib account login, message sync, live updates or sending in the current scope. Revisit only after the user explicitly changes scope and the relevant Telegram policy question is resolved in writing/reviewed.
- Discord: dropped from the product scope; do not revive without an explicit user decision.
- Google Messages: preserve Google Messages as the user's default messaging app. Current supported direction is user-selected SMS Backup & Restore XML snapshot import only; do not claim direct Google Messages access, MMS/RCS history, RCS sending or a need to take over the SMS role.
- Distinguish imported history, live sync, attachments/media access and message sending in every connector capability disclosure.

### Import, identity and data integrity
- Imports are cumulative: a new export must add/reconcile with existing history, not replace a person's prior imported conversations.
- Make imports idempotent and duplicate-safe; preserve source provenance; handle renamed export files and matching conversations by content/identity rather than filename alone; bound archive sizes, entries, message counts and media processing.
- Establish the user's own identity once from the names found in imported data, with explicit user selection. Persist that mapping; do not repeatedly prompt or show the user's own aliases as another contact.
- Never automatically merge people. Require explicit user confirmation for identity/contact matching, preserve corrections and make self-exclusion consistent across profiles, maps, search and analysis.
- Parse screenshots as conversations and merge them only when they can be matched to a known person; do not silently create duplicate identities from uncertain screenshots.
- Associate media with the correct conversation/person using bounded metadata or temporary processing. Do not retain large media files unnecessarily; clean PhoenixOS-owned temporary cache safely and regularly.
- App updates and database migrations must preserve existing user data. Backup/restore is suspended separately below and is not a workaround to implement.

### Language, AI and intelligence behaviour
- Keep the app UI and default AI responses in English. The local model should understand Hindi and Hinglish, but must not switch output to Hindi/Hinglish unless the user explicitly asks for a Hinglish reply or another language.
- Local AI should analyse imported/current eligible conversations and recommend or draft replies. Do not silently send messages or add background/autonomous sending. Any future send capability must be separately supported, user-initiated and clearly confirmed.
- Local AI/model processing must remain on-device. Models are user-selected/imported, stored privately, switchable from Settings, and excluded from the APK. Do not auto-download models.
- Preserve model compatibility and memory constraints, including investigation of Qwen3 0.6B LiteRT-LM (.litertlm) and suitable speech/transcription processing. Do not claim a model works on a target phone until it has been tested there.
- People Intelligence Cards should provide evidence-backed context: known facts, communication patterns, recurring topics, relationship context and links to relevant conversations. Clearly distinguish user-confirmed corrections from machine observations and surface genuinely new proposed updates for review.
- **Invariant:** never silently overwrite a user-confirmed correction with a machine-generated observation. Keep evidence, provenance and uncertainty visible; a style mismatch is not proof that another person used the account.
- The relationship map should evolve into an interactive honeycomb/network view showing the user's connections and confirmed relationships among other people. Tapping a person should open their People Intelligence profile.

### Experience, accessibility and devices
- Local AI is the primary home/workspace; supporting areas belong in clear navigation. Keep the approved phoenix artwork/branding and dark-mode direction.
- A temporary functional UI is not the final design. The finished experience still needs a coordinated visual redesign, polished typography/components, smooth purposeful transitions/animations, accessible touch targets and reduced-motion support.
- Target devices: Lava Blaze 5G (Android 14, 6 GB RAM, 128 GB storage) and Poco C75 (4 GB RAM, 64 GB storage). Treat the lower-memory Poco as an important compatibility floor; benchmark imports, model loading/inference, map rendering and cache growth on both.
- Keep cache/storage growth controlled and provide safe cleanup. Do not bundle large model files into APKs.

### Security and data lifecycle
- Keep the encrypted local database and Android Keystore-backed key lifecycle central to the design. Destructive actions must be explicit, authenticated, accurately scoped and tested; never delete the database key before all database files and SQLite sidecars are confirmed removed.
- The current full-wipe implementation uses Android device-credential re-authentication plus a typed ERASE confirmation. Do not describe this as a separate PhoenixOS password. Verify the actual wipe on devices before marking it complete.
- **Backup and restore are suspended indefinitely by explicit user direction.** Do not implement, extend, expose, test, schedule or revive backup/restore, startup restore recovery, restore journals or rollback workflows unless the user explicitly reinstates them.
- Do not lose existing archive data during ordinary app updates or migrations. This requirement does not authorise backup/restore work.

### Development, repository and release workflow
- Work in substantial, coherent implementation batches rather than only proposing plans. After meaningful batches, report what changed, what verification actually passed, known limitations and the next implementation lineup. Keep a full roadmap available.
- This master checklist is the canonical source of truth. Preserve its full structure and historical implementation notes; do not replace it with a shortened summary. Update it alongside the work it tracks and use [x] only after required verification.
- Multiple focused PRs are acceptable. Keep changes reviewable and verify the latest head SHA. **Never merge an important PR or push directly to main without the user's explicit approval.**
- Avoid unnecessary GitHub Actions usage and any billing. Prefer test-only CI, batch verification after roughly 7–8 meaningful implementation batches, avoid duplicate/redundant runs, and never generate APK artifacts as a side effect.
- Do not build or upload APKs unless the user explicitly asks. The separately requested one-time ARM64 debug APK remains tracked in issue #137; it is not permission for recurring APK builds.
- The repository is public. Never commit personal identifiers, private conversations, credentials, tokens, account data or sensitive user details. This guardrail section must remain technical and non-sensitive.

---
## Current implementation / verification notes

- Google Messages / Android Messages feasibility: Android exposes SMS/MMS through the Telephony provider, but Google Play generally requires an app to be the default SMS handler for sensitive SMS access unless a documented exception applies. RCS access is restricted to privileged/system or authorized OEM/carrier integrations; ordinary third-party apps must not claim RCS history or sending. PhoenixOS remains an archive/intelligence companion and has not requested the SMS role or added SMS/RCS permissions. See `docs/GOOGLE_MESSAGES_INTEGRATION_FEASIBILITY.md` and the official Android default-handler, Telephony and AOSP IMS single-registration documentation.

- Telegram/TDLib feasibility review: TDLib supports Android and Java/JNI, asynchronous updates, encrypted local storage, and paginated chat history. However, Telegram API Terms of Service section 1.5 prohibits using, accessing, or aggregating Telegram platform data for AI/ML model development, enhancement, or deployment. Because PhoenixOS uses local AI on conversation content, do not add a connector that sends Telegram data into prompts, summaries, indexes, writing-style analysis, or other intelligence features until written clarification/permission or a reviewed compliant architecture is obtained. No TDLib dependency or connector code has been added. See `docs/TELEGRAM_INTEGRATION_FEASIBILITY.md` and the official terms at https://core.telegram.org/api/terms.

- PR #3 is merged into `main`; its pre-merge CI passed. Post-merge `main` run `49229189560` passed on retry. An earlier instrumentation attempt failed while installing the split APK, before tests began.
- PRs #4–#14 remain part of the stacked, unmerged feature chain (except PR #3). Their latest recorded CI runs passed; PR #14's corrected syntax commit was validated successfully.
- PR #15 contains the distinct ACCESS / MAINTENANCE lease marker and accessor guard. Its earlier instrumentation attempt failed before tests began because the emulator could not install the ABI split APK. The CI packaging fix now builds one universal APK for emulator runs; latest-head CI is being rerun after process-gate identity enforcement; previous unit tests passed before the later identity hardening.
- PR #16 moves People analysis outside DB access leases. Its branch now includes the updated PR #15 base through a history-preserving merge commit; latest-head CI is being rerun after process-gate identity enforcement.
- PR #17 adds this canonical checklist and links it from the repository README. Its branch has been synchronized with the updated PR #16 base.
- PR #18 moves bounded WhatsApp TXT reading/parsing to `Dispatchers.IO`; moves communication-style and writing-style comparisons to `Dispatchers.Default`; and changes conversation-memory indexing to use short per-batch database leases, keeping token extraction, signal classification and context ranking outside the lease. Latest-head run `49237311169` passed unit tests but failed before instrumentation tests ran: UTP/ddmlib could not install the APK and reported a contradictory split-installer/API-level error. Treat instrumentation coverage as unverified.
- PR #19 adds a maintenance-only `LocalDatabase.closeForMaintenance()` hook, records the open database name to prevent singleton file switching, and adds an isolated Android instrumentation test for close/reopen. It also carries PR #18's short-batch indexing and CPU lease-boundary fixes. Its latest branch head is `bc328ec897d8e30251908eb1dd40d0c360f558a9`; run `49237390596` passed unit tests but failed before instrumentation tests ran because UTP could not install the APK. Do not mark the lifecycle verified until the close/reopen test runs successfully.
- PR #20 was closed without merging because its `fix/**` branch did not match the repository's push-triggered CI branch filter. PR #21 supersedes it on a `feature/**` branch; it adds fail-fast guards against nested lease requests that would deadlock on the caller's own lease, with three bounded-time regression tests. Run `49239061641` passed unit tests but failed before instrumentation tests ran due to the same UTP/ddmlib APK-installation failure. The implementation is not fully verified until instrumentation tests pass.
- PR #22 (`fix/reliable-emulator-instrumentation-install`) adds a deterministic emulator test path: build both APKs, install each with `adb install`, then invoke `AndroidJUnitRunner` directly. First CI run `49245963663` booted the emulator and built both APKs, but the runner action executes script lines in separate shell invocations; a multi-line boot-wait loop therefore failed before installation. The script was corrected in commit `163b3ca47dabce1cbbc2aa8b1f6c2f8438914ac5`. Follow-up CI run `49249242499` passed unit tests and built both APKs, but direct ADB installation failed with Android Package Manager `Broken pipe (32)` before instrumentation ran. The next adjustment moved instrumentation APK assembly into the earlier Gradle build step and added device boot-completion and Package Manager readiness checks. Run `49253015505` then passed unit tests, installed both APKs, and completed the database migration instrumentation test step successfully. The overall job failed only when `actions/upload-artifact@v4` attempted to upload the 313,824,445-byte debug APK: GitHub returned `Artifact storage quota has been hit`. This is a storage-quota failure, not a test failure. To prevent further automatic usage while billing is addressed, commit `1899f6ba7dcaae3d718590a420d8e99cba377f0c` changed the workflow on this branch to manual-only and removed APK artifact uploads. This PR remains CI-only and does not change app runtime code.
- The CI packaging correction disables ABI split APKs only for emulator CI builds and uses a single universal APK there. Ordinary builds remain ARM64-focused. This correction is present in PR #15 and its stacked descendants. The later UTP failure is separate: UTP/ddmlib still failed while trying to install the single APK, so PR #22 tests a direct ADB installation path. The first direct-ADB attempt also failed with a package-manager broken pipe; the next attempt builds both APKs before emulator startup and checks device/package-manager readiness. `main` has not been changed.
- Do not mark startup recovery, restore coordination, backup/restore UI, fault-injection coverage, or physical-device testing complete until their explicit implementation and verification exist.

- PR #24 follow-up commit `a2594224f27a5eca8b86bdd5a40e21dc31ccdf74` applies the same 2,000-message bound to screenshot OCR samples, shows the detected count, and labels OCR samples distinctly. This follow-up is not yet covered by CI; the next scheduled batched test-only checkpoint must validate it. New commit author/committer metadata was verified to use the GitHub noreply address.
- PR #24 (`work/writing-style-identity-check`) implements the first verified Writing-Style Identity Check pass: 16 measurable style signals, explicit approved-message baseline, selected-conversation exclusion, explainable differences, local screenshot/TXT/pasted-sample paths, and no author-probability claim. Test-only run `49306482130` passed `:app:testDebugUnitTest` and `:app:compileDebugAndroidTestKotlin`; it did not assemble/install an APK and uploaded no artifacts. Persistent style-profile lifecycle, dedicated tone analysis, calibrated likelihood/confidence, and further format support remain pending. PR #24 is open and stacked on PR #23; it has not been merged.
- PR #23 (`work/database-lease-child-coroutine-audit`) adds a shared, revocable lease marker. A detached child coroutine can inherit a `ThreadContextElement` after the parent lease exits; without revocation it could retain stale Room authorization. The marker is now deactivated before the underlying ACCESS or MAINTENANCE lease is released, expired inherited markers no longer authorize access or block fresh acquisitions, and a regression test covers the detached-child case. Static review only; unit and instrumentation verification is pending. PR #23 is stacked on the CI-paused PR #22 branch and must not be merged until a billing-safe test path validates it.
- GitHub Actions artifact storage was exhausted by the retained APK artifact backlog. The user has since explicitly authorized batched test-only verification on the current feature branch: unit tests plus instrumentation-source compilation only, with no APK assembly/install and no artifact upload. Run `49306482130` completed successfully and produced zero artifacts. This exception does not authorize running the APK-producing workflow, uploading artifacts, or changing the workflow on `main`; continue to avoid those actions until storage/billing controls are resolved. No merge to `main` is authorized.
- Backup/restore is suspended indefinitely by explicit product direction (2026-12-15). Do not implement, extend, test, schedule, or expose backup/restore, startup recovery coordination, or restore fault-injection work unless the user explicitly reinstates it. No restore UI, startup recovery barrier, or restore coordinator is enabled. Existing journal/key/fingerprint primitives are inert groundwork only and must not be presented as a working backup/restore system.

- A repository-wide scan of all 55 production Kotlin files under `app/src/main/java` on PR #23's stacked head found database access only in the already-migrated caller set (Contacts Manager, Conversation Archive, Local AI, MainActivity, Relationship Map and ConversationMemoryIndexer). Every discovered `LocalDatabase.get` call was inside a `DatabaseAccess.scope.withAccess` block; the accessor itself still enforces the process-wide lease. This is a static call-site audit, not a proof that DAO references never escape their scope; the caller contract still forbids retaining DAOs or launching detached work that outlives the lease.

- PR #163 (work/telegram-contacts-only-import) adds a bounded Telegram Desktop contacts-only JSON import. It reads contact name/phone fields, rejects exports containing chat collections, deduplicates normalized phone numbers, and preserves user-edited contact notes on re-import. Telegram messages remain excluded from all AI, context, search-index, relationship and reply features. Test-only CI passed on source-equivalent head 38e6a70bae50768508b498d8066ae8bbdcda22a7 (run 49907432903); physical-device/real-export verification remains pending. No APK or artifact.
- PR #164 (work/password-protected-full-database-wipe) adds a Settings wipe guarded by Android device-credential re-authentication and typed ERASE confirmation. It removes PhoenixOS-owned temporary media, closes Room under the exclusive maintenance gate, verifies removal of the encrypted database and SQLite sidecars, then deletes the wrapped key and Keystore alias. It preserves installed local models and appearance settings. Test-only run 49907980041 passed unit tests and instrumentation test-source compilation; device-level authentication/wipe verification remains pending. This uses the Android screen-lock credential, not a separate PhoenixOS password. No APK or artifact.

- PR #167 (work/explicit-whatsapp-merge-mainline) removes automatic preselection of a single suggested WhatsApp conversation match. Imports now remain separate unless the user explicitly taps an existing conversation; the known self-sender hint is independent of the merge choice. Test-only run `49909960692` passed unit tests and instrumentation test-source compilation; physical-device verification pending. No APK or artifact.
- PR #168 (work/remember-confirmed-whatsapp-self-aliases) reuses only previously user-confirmed WhatsApp self-sender aliases when exactly one incoming sender matches after Unicode/case/whitespace normalization. Ambiguous or unmatched cases still require user selection; unconfirmed contact names and fuzzy matching are not used. Test-only run `49910388478` was in progress at the latest check; device verification pending. No APK or artifact.

## Working rules

1. This file is the master checklist; progress summaries must preserve all eight sections and their subheadings.
2. Keep the checklist broad. Do not replace it with a short summary checklist.
3. Update statuses only from repository evidence and completed verification.
4. Record important newly discovered work in the appropriate section instead of silently dropping it.
5. Keep PRs isolated and validate each PR's latest head SHA. A superseded or cancelled workflow does not count as a pass.
6. Do not merge PRs or push directly to `main` without explicit user authorization.
7. Preserve the approved phoenix artwork and privacy-first, on-device product direction.


- PR #43 (work/model-load-file-race-guard) adds a second sampled-identity check after native model initialization and before the initialized engine is published as reusable. If the imported file changed or disappeared during native loading, the candidate engine is closed and loading is rejected. Regression tests cover unchanged files, same-size/same-timestamp replacement, and missing files. This remains a best-effort sampled replacement detector, not a whole-file integrity proof. The PR is open and unmerged; a fresh CI run has not yet been observed. No APK or artifact is produced by the intended test-only workflow.


- PR #43's first test-only run `49560421328` failed during Kotlin compilation because the stacked branch's `LocalAiHomeScreen.kt` had lost the `ReplyLanguagePreferenceCodec` import from PR #38. The failure was traced to the branch's actual file contents, not to the model-file race guard. The import was restored on the PR #43 branch, and a fresh test-only run `49560858662` is in progress. PR #44 extends the same protection to discard streamed output if the model file changes during inference; its first test-only run `49560699332` was already in progress before the import repair and therefore needs a fresh head verification. Neither run builds or uploads an APK.


- Follow-up verification: PR #43 test-only run `49560858662` passed both unit tests and instrumentation-test source compilation after restoring the missing reply-language codec import. PR #44 test-only run `49560896441` also passed both stages. Both runs produced zero artifacts and did not assemble APKs.
- PR #45 (`work/stable-model-identity-snapshot`) adds a stability check around model-file fingerprinting: it samples the bounded fingerprint twice and rejects the identity snapshot if sampled bytes or file metadata change during the check. Added a repeated-snapshot regression test and documentation. Its test-only run `49561671621` is in progress; it has produced zero artifacts so far. PR #45 is open, draft, and stacked on PR #44; no PRs were merged.


- PR #46 (`work/model-identity-fatal-error-handling`) avoids swallowing `OutOfMemoryError` in model identity checks. Ordinary file/I/O exceptions still invalidate the snapshot; fatal VM memory errors are handled explicitly in the model-load and pre-inference paths, with native resources closed or unloaded where safe and failure state cleared. The PR is open and draft, stacked on PR #45. Test-only run `49562001302` is in progress; no artifacts have been produced.
- PR #45 test-only run `49561671621`: unit tests passed; instrumentation-test source compilation was still running at the latest check. No artifacts produced.


- Final verification update: PR #45 test-only run `49561671621` completed successfully. Unit tests and instrumentation-test source compilation both passed; zero artifacts were produced. PR #46 test-only run `49562001302` remains in progress at the latest check, currently running unit tests; zero artifacts have been produced.


- Verification correction (2026-12-15): PR #46 test-only run `49562001302` completed successfully. The unit-test job and instrumentation-test source-compilation step both passed. Artifact inventory for the run was empty; no APK was assembled, installed, signed, published, or uploaded.
- PR #47 (`work/native-cleanup-fatal-error-safety`) adds fatal-error-safe native cleanup. Ordinary cleanup exceptions remain best-effort; fatal `Error` instances are not swallowed. The runtime detaches ownership before close attempts, tries both Conversation and Engine cleanup before rethrowing a fatal failure, and closes its dispatcher from a `finally` path. Regression tests cover ordinary close failure, fatal memory failure, and dual-handle cleanup. PR #47 is open, draft, and stacked on PR #46; it is not merged.
- PR #47 verification caveat: no workflow run has been observed. The current test-only workflow's pull-request base-branch allowlist does not include PR #46's branch, and the available GitHub connection does not expose a manual workflow-dispatch action. A branch-local workflow edit cannot change the default-branch event filter for an already-open PR. Do not mark PR #47 verified until an eligible test-only run executes; do not use an APK-producing workflow or upload artifacts.

- PR #47's verification status remains pending: the branch-local test-only workflow change did not create a run because GitHub evaluates the default/base branch workflow configuration for these events. The available GitHub connection exposes read operations and failed-job reruns, but no workflow-dispatch action. Do not count an absent run as a pass.
- PR #48 (`work/model-store-fatal-error-safety`) removes broad `runCatching` use from model-store storage inspection, interrupted-replacement recovery, and staged-import cleanup. Ordinary exceptions still produce safe nullable/recovery outcomes; fatal VM errors now propagate. PR #48 is open, draft, stacked on PR #47, and unverified pending an eligible test-only run.

- PR #49 (`work/offline-hinglish-fallback`) fixes a user-visible language mismatch: the simple offline reply fallback now receives the saved reply-language preference, keeps English as the default, and supplies Latin-script Hinglish alternatives when Hinglish is selected. It also normalizes input with `Locale.ROOT` so classification is independent of the device locale. Regression tests cover English default, Hinglish output without Devanagari, and Turkish-locale normalization. PR #49 is open, draft, stacked on PR #48, and unverified pending an eligible test-only run.

- PR #47 test-only run `49563391231` passed both unit tests and instrumentation-test source compilation on the latest PR #47 head. Artifact inventory was empty; no APK was assembled, installed, signed, published, or uploaded. PR #47 remains open, draft, and unmerged.

- PR #48 test-only run `49564295269` passed unit tests and instrumentation-test source compilation on its latest head. Artifact inventory was empty; no APK was assembled, installed, signed, published, or uploaded. PR #48 remains open, draft, and unmerged.

- PR #50 (`work/locale-safe-model-format-detection`) fixes model-extension detection under locale-sensitive casing rules by using `Locale.ROOT`, with a regression test for uppercase `.LITERTLM` on Turkish-locale devices. It is open, draft, stacked on PR #49, and its test-only checkpoint is pending at the latest update. No APK/artifact tasks are enabled.

- PR #49 test-only run `49564448915` passed unit tests and instrumentation-test source compilation. The Hinglish fallback and locale-independence regressions compiled and passed; artifact inventory was empty. No APK was assembled or uploaded. PR #49 remains open, draft, and unmerged.

- PR #50 test-only run `49564696530` passed unit tests and instrumentation-test source compilation. The uppercase-extension/Turkish-locale regression passed; artifact inventory was empty. No APK was assembled or uploaded. PR #50 remains open, draft, and unmerged.

- PR #51 test-only run `49565434521` passed unit tests and instrumentation-test source compilation on the latest head. The parser rejects Devanagari reply bodies, and the Local AI screen now suppresses invalid raw output with a clear retry message. Artifact inventory was empty; no APK was assembled or uploaded. PR #51 remains open, draft, and unmerged.
- PR #52 (`work/person-insight-locale-and-dedup-safety`) makes recurring-topic analysis locale-independent, selects the newest row for duplicate persisted message IDs before evidence counting, and tokenizes each authored message once per analysis pass. Added Turkish-locale and stale-duplicate regressions. Its test-only checkpoint is queued; PR #52 is open, draft, and unmerged.

- PR #52 test-only run `49565975674` passed unit tests and instrumentation-test source compilation. Turkish-locale matching and newest-duplicate-row regressions passed; artifact inventory was empty. PR #52 remains open, draft, and unmerged.
- PR #53 (`work/style-profile-deduplicate-persisted-messages`) prevents duplicate persisted outgoing rows from distorting writing-style profiles, preserves unsaved rows, and avoids repeated word-count splitting. A regression checks that the newest duplicate row wins. Its test-only checkpoint is pending.

- PR #53 test-only run `49566626059` passed unit tests and instrumentation-test source compilation. The newest-duplicate writing-style regression passed; artifact inventory was empty. PR #53 remains open, draft, and unmerged.
- PR #54 (`work/communication-pattern-newest-duplicate`) applies newest-row deduplication to communication metrics and uses a `Long` word-count accumulator; its test-only checkpoint is running.

- PR #54 test-only run `49566997201` passed unit tests and instrumentation-test source compilation. The newest-duplicate communication-metrics regression passed; artifact inventory was empty. PR #54 remains open, draft, and unmerged.
- PR #55 (`work/person-insight-hinglish-topics`) extends local person-topic analysis with Hinglish transliterations and Devanagari vocabulary, and includes combining marks in tokenization so matras stay attached. Travel-topic regressions cover Hinglish and Devanagari. Its test-only checkpoint is queued.

- PR #55 test-only run `49567643944` passed unit tests and instrumentation-test source compilation. Hinglish and Devanagari travel-topic regressions passed; artifact inventory was empty. No APK was assembled or uploaded. PR #55 remains open, draft, and unmerged.

- Stacked-branch synchronization follow-up (2026-12-15): PR #49 rechecked on run `49568376119` and PR #50 on `49568652027`; both passed unit tests and instrumentation-source compilation with zero artifacts. PR #51's latest sync run `49568781146` completed both test steps successfully; final run status was still propagating at the time of this note. PR #52 latest sync run `49568880729` passed both test steps with zero artifacts. These sync commits only incorporate parent-branch workflow changes; no app code was changed by the merge commits.

- Final stacked-branch synchronization verification (2026-12-15): PR #51 run `49568781146`, PR #52 run `49568880729`, PR #53 run `49569032193`, PR #54 run `49569066407`, and PR #55 run `49569150948` all passed unit tests and instrumentation-test source compilation. All five runs had zero artifacts. The merge commits only brought parent workflow changes into child branches; the tested application source was unchanged.
- PRs #47–#55 are all still open, draft, unmerged, and currently mergeable at the GitHub branch level (review/branch-protection blocking remains expected). No PR was merged into `main`.

- PR #56 (`work/insight-evidence-positive-id-gate`) rejects non-positive/sentinel message IDs in person-insight proposal fingerprints. Test-only run `49569841685` passed; zero artifacts.
- PR #57 (`work/person-insight-evidence-cap`) bounds retained evidence to the newest 50 message references while preserving the full count in the insight statement. Test-only run `49570156672` passed; zero artifacts.
- PR #58 (`work/unicode-emoji-signal-coverage`) centralizes emoji detection across writing-style and communication-pattern metrics, covering pictographs, flags, keycaps, and emoji-presentation symbols. Test-only run `49570648428` is in progress; artifact inventory is currently empty.
- PRs #56–#58 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded.

- PR #58 (`work/unicode-emoji-signal-coverage`) centralizes emoji detection across communication-style and communication-pattern analysis, including keycap sequences, regional-indicator flags, pictographs, and variation-selector symbols. Test-only run `49570648428` is still running.
- PR #59 (`work/unicode-question-punctuation-signals`) extends question detection to Arabic, inverted Spanish, and fullwidth question marks and uses the shared detector in both communication metrics. Test-only run `49571018214` is still running.
- Both runs currently show zero artifacts. Do not mark either as passed until the workflow finishes.


- PR #58 verification complete: test-only run `49570648428` passed unit tests and instrumentation-test source compilation. Artifact inventory was empty; no APK or other build artifact was produced. PR #58 remains open, draft, and unmerged.
- PR #59 verification complete: test-only run `49571018214` passed unit tests and instrumentation-test source compilation. Artifact inventory was empty; no APK or other build artifact was produced. PR #59 remains open, draft, and unmerged.

- PR #60 (`work/person-insight-review-transition-safety`) adds fail-closed, conditional person-insight review transitions: dismiss/correct only while active; keep only while a proposal remains pending; accept only with an active insight, pending proposal, and valid unique positive evidence IDs. Focused policy tests added. Test-only run `49572700318` is in progress; artifact inventory currently empty. PR #60 remains open, draft, and unmerged.

- PR #60 review-transition verification follow-up: initial Room KSP issue was corrected by importing `androidx.room.Transaction`; the next run exposed test-import mismatch (`kotlin.test` is not configured in this project), so the policy test now uses the repository's JUnit 4 imports. Corrected test-only run `49574257144` is in progress; zero artifacts so far. Earlier failed/cancelled runs are retained for traceability and are not counted as passing.
- PR #61 (`work/person-insight-review-ui-resilience`) adds per-action busy gating, stale-action feedback, persistence-confirmed UI updates, and cancellation-safe error handling. Its earlier run failed on the same test-import mismatch inherited from PR #60; PR #63 includes the corrected JUnit imports across the integrated stack.
- PR #62 (`work/person-insight-proposal-fingerprint-integrity`) requires a pending proposal fingerprint to match its sorted positive evidence IDs. Its first test-only run `49574107188` failed on the inherited test-import mismatch; zero artifacts.
- PR #63 (`work/person-insight-dismiss-clears-proposal`) also closes any pending proposal when its parent insight is successfully dismissed, preventing orphaned hidden proposals. Test-only run `49574671872` is queued; no artifacts are expected.
- PRs #60–#63 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded; no changes were pushed directly to `main`.

- PR #60 verification passed: test-only run `49574257144` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. PR #60 remains open, draft, and unmerged.
- PR #63 verification passed: test-only run `49574671872` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. It confirms the dismissal cleanup path compiles and the policy regression passes. PR #63 remains open, draft, and unmerged.
- PR #64 (`work/archive-manual-insight-corrections`) now archives a snapshot of the prior statement and evidence atomically when a user saves a correction; its test-only run `49575170556` is in progress, with zero artifacts so far.
- PR #61 run `49574859482` and PR #62 run `49574870736` are still in progress after updating their test imports to the repository's JUnit setup. Earlier failures were from the pre-fix heads only.

- PR #62 verification passed: test-only run `49574870736` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. The corrected JUnit-import head passed; PR #62 remains open, draft, and unmerged.

- PR #61 verification passed: test-only run `49574859482` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. The integrated UI/database review path is now verified; PR #61 remains open, draft, and unmerged.

- PR #64 verification passed: test-only run `49575170556` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. Manual corrections now preserve the previous version and its evidence in the local history table. PR #64 remains open, draft, and unmerged.
- PR #65 (`work/bounded-person-insight-history`) caps history at the newest 50 snapshots per insight and prunes inside the same transaction as acceptance/correction. Its corrected test-only run `49575771769` is in progress; the earlier run was cancelled by the subsequent test-import fix and is not counted as a pass. No artifacts so far.

- PR #65 verification passed: test-only run `49575771769` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Per-insight history retention is capped at 50 newest snapshots and pruned inside the acceptance/correction transactions.
- PR #66 verification passed: test-only run `49576808349` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Pending proposals are rejected unless every evidence ID maps to a live message in the same conversation; history IDs must also be nonblank.
- PR #67 verification passed: test-only run `49577160005` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. UI disables acceptance when proposal evidence is incomplete or a cited message is unavailable, while preserving the user's confirmed version and leaving 'Keep current' available.
- PR #68 (`work/restore-insight-history-version`) adds reversible prior-version restoration only when the same insight remains active and every historical evidence message still exists. It snapshots the current version, rebuilds verified evidence links, and closes proposals based on the superseded version. Latest run `49577721346` is in progress; earlier run `49577653106` was cancelled by a newer commit and is not counted as a pass. No artifacts so far.
- PRs #65–#68 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded; no changes were pushed directly to `main`.

- PR #68 verification passed: test-only run `49577721346` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Users can restore a previous insight version only when its evidence messages still exist; the replaced current version is archived first.
- PR #69 verification passed: test-only run `49578205449` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history viewer now shows live/unavailable evidence counts and disables restore when historical provenance is incomplete or malformed.
- PR #70 (`work/correction-closes-pending-proposal`) closes any pending machine proposal in the same transaction as a successful user correction and removes stale proposal UI state. Test-only run `49578522208` is in progress; no artifacts so far.
- PR #71 (`work/validate-insight-proposal-content`) rejects blank proposed statements and non-finite/out-of-range confidence values in both UI and DAO acceptance paths. Test-only run `49578712109` is in progress; no artifacts so far.
- PRs #65–#71 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded; no changes were pushed directly to `main`.

- PR #70 verification passed: test-only run `49578522208` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. A successful user correction now dismisses the associated pending machine proposal in the same transaction and clears its stale UI state.
- PR #71 (`work/validate-insight-proposal-content`) validates proposed statement content and normalized confidence (finite, 0–1) in both UI and DAO paths. Test-only run `49578712109` is in progress; zero artifacts so far.
- PR #72 (`work/accurate-insight-confidence-labels`) changes the insight label so user-confirmed wording is not presented with the machine-observed frequency percentage; non-finite values are handled safely. Test-only run `49579046452` is in progress; zero artifacts so far.
- PR #73 (`work/skip-noop-insight-corrections`) disables and rejects unchanged corrections to avoid redundant history snapshots and unnecessary pending-proposal dismissal. Test-only run `49579224917` is in progress; zero artifacts so far.

- PR #71 verification passed: test-only run `49578712109` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Proposal acceptance now rejects blank statements and confidence values that are non-finite or outside 0–1.

- PR #72 verification passed: test-only run `49579046452` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. User-confirmed insight wording is now labelled separately from machine-observed message frequency.
- PR #73 (`work/skip-noop-insight-corrections`) rejects unchanged/whitespace-only corrections and disables the no-op Save action. Test-only run `49579224917` is in progress; zero artifacts so far.
- PR #74 (`work/history-source-excerpts`) shows up to two bounded source excerpts and dates per historical insight version, using the local cache and preserving the live-evidence restore gate. Test-only run `49579530725` is in progress; zero artifacts so far.

- PR #73 verification passed: test-only run `49579224917` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. No-op corrections are blocked in both the UI and transactional DAO.
- PR #74 (`work/history-source-excerpts`) adds up to two bounded historical source excerpts per version, with dates; its test-only run `49579530725` remains in progress, with zero artifacts so far.
- PR #75 (`work/separate-correction-from-old-evidence`) archives old supporting evidence with the previous version and clears it from the newly corrected wording, avoiding a false implication that old evidence supports a user rewrite. Its test-only run `49579890745` remains in progress, with zero artifacts so far.

- PR #74 verification passed: test-only run `49579530725` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history viewer now shows bounded source excerpts and dates for available evidence.
- PR #75 (`work/separate-correction-from-old-evidence`) archives the old evidence with the prior wording and clears those links from the corrected insight so evidence is not misrepresented. Test-only run `49579890745` is in progress; zero artifacts so far.

- PR #75 verification passed: test-only run `49579890745` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. A corrected insight no longer displays evidence that supported only the superseded wording; that evidence remains attached to the archived prior version.
- PR #76 (`work/validate-history-restore-content`) rejects historical restore targets with invalid status, blank statements, or non-finite/out-of-range confidence. Test-only run `49580304134` is in progress; zero artifacts so far.
- PR #77 (`work/batch-history-evidence-lookups`) batches history source-message queries into chunks of at most 400 IDs to avoid oversized SQLite `IN` queries on large profiles. Test-only run `49580595149` is in progress; zero artifacts so far.

- PR #76 verification passed: test-only run `49580304134` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History restoration now validates same-insight ownership, active status, nonblank statement, normalized finite confidence, and live evidence IDs before changing anything.
- PR #77 (`work/batch-history-evidence-lookups`) batches historical source-message queries into groups of 400 and adds coverage for 1,000 IDs, deduplication, empty input, and invalid chunk sizes. Test-only run `49580595149` remains in progress; zero artifacts so far.
- PR #78 (`work/history-load-race-guard`) ignores stale history-load results after the dialog closes or a newer request begins, resets loading state, and preserves cancellation. Test-only run `49580867507` remains in progress; zero artifacts so far.

- PR #77 verification passed: test-only run `49580595149` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History source-message retrieval is now chunked into 400-ID batches with regression coverage for large inputs and duplicate removal.
- PR #78 (`work/history-load-race-guard`) adds generation-based stale-result protection, safe loading-state cleanup, and cancellation propagation for the history dialog. Test-only run `49580867507` remains in progress; zero artifacts so far.

- PR #78 verification passed: test-only run `49580867507` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Late history-load results are now ignored after the user closes the dialog or opens another person's history, and loading state is reset safely.
- PR #79 (`work/test-history-load-generation-guard`) extracts the request freshness check and adds unit coverage for current, stale, closed, and switched-profile requests. Test-only run `49581329916` is in progress; zero artifacts so far.

- PR #79 verification passed: test-only run `49581329916` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Unit tests cover current history requests, stale generations, closed dialogs, and switched profiles.
- PR #80 (`work/restore-insight-observed-time`) restores the historical `lastObservedAt` value along with the selected wording/confidence, keeping the displayed observation date consistent. Test-only run `49581598074` remains in progress; zero artifacts so far.
- PR #81 (`work/bounded-history-message-previews`) replaces full message entity loads with a projection limited to ID, timestamp, and 500 body characters, while retaining 400-ID batching. Test-only run `49581877000` remains in progress; zero artifacts so far.

- PR #80 verification passed: test-only run `49581598074` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Restoring a previous insight now restores its original `lastObservedAt` date as well as its wording/confidence.
- PR #81 (`work/bounded-history-message-previews`) uses a Room projection to fetch only message ID, date, and a 500-character excerpt for history display; it avoids loading full message entities and retains 400-ID batching. Test-only run `49581877000` remains in progress; zero artifacts so far.

- PR #81 verification passed: test-only run `49581877000` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history viewer now loads only a lightweight 500-character message preview projection rather than full message entities.
- PRs #65–#81 are all open, draft, and unmerged. Their branches remain stacked in sequence; no PR was merged into `main`. The checklist is updated with the implementation and verification trail.
- Across PRs #65–#81, the recorded test-only checks completed successfully and artifact inventories were empty. No APK was built, signed, published, or uploaded.

- PR #80 verification passed: test-only run `49581598074` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Restoring a historical insight now restores its original `lastObservedAt` timestamp as well as wording and confidence.
- PR #81 verification passed: test-only run `49581877000` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History evidence now uses a lightweight projection (ID, timestamp, bounded 500-character excerpt) and 400-ID query batches instead of loading complete message entities.

- PR #82 verification passed: test-only run `49603342866` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived source snippets now clearly identify when their 500-character preview is truncated.
- PR #83 verification passed: test-only run `49603486626` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Truncation detection compares Unicode code points, avoiding false results for emoji and other supplementary-plane characters.
- PR #84 (`work/show-history-evidence-source-attribution`) adds sender and conversation attribution to archived evidence previews and updates projection tests. Test-only run `49603939692` is in progress; zero artifacts pending final inventory.
- PR #85 (`work/show-history-version-confidence-label`) displays the calibrated confidence meaning for archived versions, distinguishing user-confirmed wording from machine-observed frequency. Test-only run `49604079308` is in progress; zero artifacts pending final inventory.

- PR #84 verification passed: test-only run `49603939692` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived evidence previews now identify the sender and conversation, with a conversation-key fallback if the label is absent.
- PR #85 (`work/show-history-version-confidence-label`) adds calibrated confidence wording to archived versions. Test-only run `49604079308` is in progress; zero artifacts pending final inventory.
- PR #86 (`work/clarify-limited-history-evidence-previews`) selects the first two available positive evidence IDs in archived order and explicitly tells users when only two of a larger set are previewed. Test-only run `49604412304` is in progress; zero artifacts pending final inventory.

- PR #85 verification passed: test-only run `49604079308` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived versions now use the same calibrated confidence wording as current insights, distinguishing user-confirmed wording from machine-observed frequency.
- PR #86 (`work/clarify-limited-history-evidence-previews`) keeps only live positive evidence IDs, preserves source order, and explains when only two previews are shown. Test-only run `49604412304` is in progress; zero artifacts pending final inventory.
- PR #87 (`work/expand-history-evidence-previews`) adds a show-all/show-first-two toggle for archived source previews and clears expansion state when the history dialog closes. Test-only run `49604668305` is in progress; zero artifacts pending final inventory.

- PR #86 verification passed: test-only run `49604412304` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History previews now select available positive evidence IDs in source order, show the first two by default, and state how many are available.
- PR #87 (`work/expand-history-evidence-previews`) adds a show-all/show-first-two toggle for archived evidence previews and clears expanded state when the dialog closes. Test-only run `49604668305` is in progress; zero artifacts pending final inventory.
- PR #88 (`work/harden-history-load-error-state`) clears stale errors/expansion state when opening another insight and replaces raw exception messages with a safe retry message. Test-only run `49605018055` is in progress; zero artifacts pending final inventory.

- PR #87 verification passed: test-only run `49604668305` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Users can expand archived evidence from the first two previews to all available sources.
- PR #88 verification passed: test-only run `49605018055` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Opening another insight clears stale history errors/expanded state, and history-load failures now show a safe retry message rather than raw exception text.
- PR #89 (`work/profile-history-pagination-race-guard`) adds generation-based protection so older-page results cannot append after a profile switch, including switching away and back to the same contact. Test-only run `49605379215` is in progress; zero artifacts pending final inventory.

- PR #84 verification passed: test-only run `49603939692` completed unit tests successfully; zero artifacts. Archived evidence previews now show source date, sender, and conversation attribution, with a safe fallback when no display label exists.
- PR #85 verification passed: test-only run `49604079308` completed unit tests successfully; zero artifacts. Archived insight versions now display calibrated confidence wording and distinguish user-confirmed content from model-observed frequency.

- PR #91 (`work/search-insight-history-versions`) adds local, case-insensitive archived-version search over wording, origin, and status, with tests for match/no-match and order preservation. Test-only run `49606529907` is in progress.
- PR #92 (`work/insight-history-search-controls`) adds matching-version counts and a clear-search action. Test-only run `49606639501` is in progress.
- PR #93 (`work/search-history-by-evidence-id`) adds exact supporting-message-ID lookup to history search and guards against substring collisions. Test-only run `49606829252` is in progress.
- All three history-search PRs remain open and draft; their test-only runs currently have no artifacts. No APK or release artifact is being produced.

- PR #91 verification passed: test-only run `49606529907` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived insight history search is local, case-insensitive, and preserves the database's newest-first ordering.

- PR #92 verification passed: test-only run `49606639501` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history search now shows match counts and a clear-search action.
- PR #93 (`work/search-history-by-evidence-id`) extends history search to exact supporting message IDs and tests against substring collisions. Test-only run `49606829252` is in progress; zero artifacts so far.
- PR #94 (`work/search-history-by-confidence`) allows history search by the calibrated confidence label shown to users. Test-only run `49607175799` is in progress; zero artifacts so far.

- PR #93 verification passed: test-only run `49606829252` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived history search now supports exact evidence-message IDs and rejects substring collisions.
- PR #94 (`work/search-history-by-confidence`) adds confidence-label search for observed percentages and user-confirmed wording. Test-only run `49607175799` is in progress; zero artifacts so far.
- PR #95 (`work/multi-term-insight-history-search`) adds whitespace-separated multi-term search across wording, origin, status, confidence labels, and exact evidence IDs. Test-only run `49607377595` is in progress; zero artifacts so far.


- PR #95 verification correction (2026-12-15): test-only run `49607377595` failed one unit test in `PersonInsightReviewPolicyTest.historySearchMatchesStatementOriginAndStatusWithoutChangingSourceOrder`. The failure exposed a compatibility regression: PR #95 normalized underscores in origin labels for natural-language searches but stopped matching the existing raw `USER_CONFIRMED` query. The PR #95 branch now searches both the raw origin and its readable underscore-normalized form. A fresh run for the corrected head has not yet been observed; do not count the failed run as a pass. Artifact inventory was empty.
- PR #96 (`work/unicode-whitespace-history-search`) adds Unicode-aware query tokenization so non-breaking spaces, em spaces, and ideographic spaces separate multi-term history-search queries. Regression tests cover all three separators and a no-match case. It also carries the PR #95 raw-origin compatibility fix. Test-only run `49607820676` was cancelled when the branch advanced; the latest head has no confirmed CI result yet. No APK or artifact was produced.
- PRs #95–#96 remain open, draft, and unmerged. Continue using test-only verification only; no APK assembly, signing, publishing, artifact upload, or direct push to `main`.

- PR #94 verification passed: test-only run `49607175799` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History search can match the same confidence label users see in the archived-version list.
- PR #95's first test run `49607377595` exposed a regression: multi-term normalization had removed underscore-form origin matching (`USER_CONFIRMED`). The search helper now retains both the stored enum and its human-readable form; corrected test-only run `49607964807` is in progress.
- PR #97's first run was cancelled after a source update; corrected test-only run `49608217296` is in progress. The bounded evidence-preview change remains unverified until this run completes.

- PR #95 corrected verification passed: test-only run `49607964807` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Multi-term search now preserves both stored enum-form origins and human-readable origin labels, while requiring all query terms to match.

- PR #97's initial compile failed because two empty-map fallback expressions still inferred `SocialMessage` after the evidence preview maps moved to `InsightHistoryMessagePreview`. Both fallback types are corrected in commit `d211376`; test-only run `49608781312` is in progress.
- PR #98 received the same fallback-type correction in commit `3e3d827`; its original run `49608588313` predates that fix and must not be counted as final verification. Awaiting the post-fix test-only run.

- PR #97 corrected verification passed: test-only run `49608781312` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Current insight and pending-proposal evidence cards now load lightweight 500-character projections rather than full message entities.
- PR #98 corrected verification passed: test-only run `49608847390` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Truncation labels are consistent across current insights, pending proposals, and archived history; UI line clipping also uses explicit ellipsis.
- PR #100 (`work/batch-insight-evidence-previews`) routes profile and review evidence preview loads through 400-ID batches to avoid SQLite bind-parameter-limit failures on larger evidence sets. Test-only run `49609326063` is in progress; zero artifacts so far.


- PR #103 (`work/avatar-reset-and-roadmap-ui-focus`) restores the canonical checklist to the active implementation chain, records backup/restore as indefinitely suspended, adds an accessible labelled avatar picker with a reset-to-default action, and adds a clear-all-filters recovery action to the conversation archive empty state. Test-only CI passed on run `49612061994`; unit tests and instrumentation test-source compilation succeeded. Phone/tablet visual verification remains outstanding. No APK or artifact was produced.

- PR #104 (`work/primary-navigation-five-destinations`) exposes Local AI, People, Relationship Map, Conversations, and Settings directly in the primary bottom navigation, while retaining the full drawer including Communication Profile. Test-only CI passed on run `49612242863`; phone/tablet visual verification remains outstanding.

- PR #105 (`work/map-to-person-profile-navigation`) adds an explicit Open profile action to selected people on the Relationship Map and carries the selected contact ID into the People screen so the matching profile opens automatically. Test-only CI passed on run `49612478062`; visual/device verification remains outstanding.

- PR #106 (`work/connector-capability-truth-and-status-ui`) corrects the connector registry and Settings UI to show only currently usable capabilities: WhatsApp user-selected TXT snapshots and optional ZIP attachment matching; Telegram and Google Messages are not connected, with no unsupported history/live-update/send claims. Test-only CI passed on run `49613229006`; no APK or artifact.

- PR #107 (`work/android-sms-backup-xml-import`) adds a user-selected SMS Backup & Restore XML snapshot importer. It securely rejects DOCTYPE/external entities, caps input at 20 MB and 50,000 records, imports only incoming/sent SMS, groups stable threads by normalised address, preserves source provenance and deduplicates repeated messages. The Conversations screen exposes the importer; MMS/RCS/live sync/sending are explicitly excluded. Test-only CI passed on corrected head `e04f270f85969f35c0b2f65cbf6505ef6ed6bae8` (run `49614333339`): unit tests passed and instrumentation test sources compiled. No APK or artifacts. Device-level execution remains outstanding.

- PR #107 initial CI run `49613897306` failed at Kotlin compilation because the Android SDK does not expose `XMLConstants.ACCESS_EXTERNAL_DTD/SCHEMA`. The parser now uses the secure-processing feature with DOCTYPE and external-entity features disabled. The failed run produced no artifacts. Corrected-head test-only CI passed on run `49614333339`; unit tests and instrumentation test-source compilation succeeded. Device-level execution remains outstanding.

- PR #108 (`work/vcard-contact-import-and-address-book`) adds user-selected vCard import in People, stores phone numbers, email addresses, organisation and notes in encrypted local contact identities, and introduces Room migration 14→15. Parser supports vCard 3.0/4.0 line folding, escaped delimiters, multiple contacts and bounded input. No Android Contacts permission or cloud upload. Test-only CI passed on head `bc0ca039b1e5cac99321879ef1142cf77c2be3b5` (run `49615232351`): unit tests passed and instrumentation test sources compiled. Device migration/visual verification remains outstanding.

- PR #109 (`work/vcard-chat-identity-link-suggestions`) adds conservative exact-phone matching between imported vCard numbers and unlinked conversation sender labels. Suggestions require at least seven digits and are never auto-linked; each link requires an explicit user tap. Test-only CI passed on head `c443b2dddd1c9828d185d3f2808710b880159fa4` (run `49615498872`): unit tests passed and instrumentation test sources compiled. No APK or artifacts. Device-level verification remains outstanding.

- PR #110 (`work/relationship-map-search-and-filters`) adds relationship-type FilterChips to the map and a deterministic projection that filters graph nodes and edges while retaining matching search results and their neighbours for the selected relationship type. Added unit tests for filtering, search interaction and bounded empty states. Test-only CI passed on run `49616062325`; no APK or artifacts. Visual/device verification remains outstanding.

- PR #111 (`work/relationship-map-pan-and-zoom`) adds pinch-to-zoom and drag-to-pan to the Relationship Map, plus visible zoom percentage, +/- controls and Reset. Tap hit-testing follows the transformed node and edge positions. Unit tests cover centered scaling, pan offsets and zoom bounds. Test-only CI passed on corrected head `8c15d54efafe02b0f4c6167d29963a385c4702ed` (run `49617062831`); unit tests and instrumentation test-source compilation succeeded. The first run failed only because the test expected the wrong pan offset; corrected test now passes. No APK or artifacts.

- PR #112 (`work/meta-instagram-export-import`) adds user-selected Instagram and Facebook Messenger thread JSON imports to Conversations. It parses text messages only, preserves sender/timestamp provenance, supports optional self-sender marking, deduplicates messages, and explicitly skips unsent, attachment-only and malformed rows. Connector registry advertises snapshot import only; no account login, live sync, attachments or sending. Test-only CI passed on corrected head `21409611ca1b12d4d50e8b70268556d6c811e162` (run `49617071106`): unit tests and instrumentation test-source compilation succeeded. No APK or artifacts; device import/visual verification remains outstanding.


- PR #113 (`work/meta-multi-thread-import`) extends the Meta export importer to accept multiple selected thread JSON files in one batch. Each file is independently bounded, parsed and saved, so malformed files do not prevent valid files from importing; the result summary reports new messages, duplicate files, skipped records and failures. The Conversations UI shows batch progress. Test-only CI pending; no APK or artifacts. Device import/visual verification remains outstanding.


- PR #114 (`work/archive-import-provenance-panel`) adds a per-conversation Import sources panel showing each recorded source filename, platform, import timestamp and exported message count. The DAO query is scoped to the selected conversation and sorts newest imports first. Added an instrumentation regression test for conversation scoping, ordering and empty results. Also removes an outdated README statement that Instagram was deferred. Test-only CI pending; no APK or artifacts. Device visual verification remains outstanding.


- PR #115 (`work/meta-full-export-zip-import`) adds bounded, in-memory extraction of Meta Download Your Information ZIP archives. Only `messages/inbox/**/message_*.json` thread files are selected; unrelated JSON, photos and other media are ignored. Limits: 50 MB compressed archive, 150 MB total expanded bytes, 5,000 inspected ZIP entries, 200 thread files and 20 MB per JSON. Extracted files are never written to disk. Each thread is parsed/imported independently; malformed thread JSON does not block other valid threads. Added ZIP reader unit tests for extraction scope, unrelated-file filtering, missing threads and archive size. Test-only CI pending; no APK or artifacts. Device testing with real Meta ZIP exports remains outstanding.


- PR #116 (`work/person-profile-import-source-provenance`) adds a bounded (latest 50) source-file history section to each People profile. It only shows imports from conversations where the user explicitly linked a non-self sender label to that person; unlinked participants and self aliases are excluded. Added a DAO projection and instrumentation regression test for manual-link gating and self exclusion. Test-only CI pending; no APK or artifacts. Device visual verification remains outstanding.

- PR #117 (`work/delete-individual-import-source`) adds transactional per-source deletion. It uses set-based SQL to avoid SQLite bind-parameter limits on large exports, preserves deduplicated messages still linked to another import, deletes only newly orphaned messages and their evidence, cascades media/memory/style records, dismisses proposals that lose evidence, hides machine insights whose final evidence is removed, refreshes participant counts and prunes only sender aliases/links with no remaining messages. Last-source deletion reuses the full conversation cleanup path while preserving saved people and manual relationships. Includes an instrumentation regression covering overlapping and unique messages, evidence/index maintenance, participant identity cleanup, and final-source deletion. Test-only run `49815098420` passed on the stacked source-removal preview head; no APK/artifacts. Device verification remains outstanding.

- PR #118 (`work/source-removal-impact-preview`) adds a pre-confirmation impact preview for source removal, showing unique messages that will be deleted and shared messages that will be retained. The destructive action is disabled until the preview is available, and counts are recalculated inside the deletion transaction to avoid relying on stale UI estimates. Instrumentation assertions cover unique/shared preview counts. Test-only run `49815098420` passed; no APK/artifacts. Device verification remains outstanding.


- PR #120 (`work/person-insight-local-ai-context`) connects up to six user-confirmed person notes and active observations with surviving message evidence to the selected-person Local AI prompt. Notes are shown before generation and framed as fallible hints. Corrected-head test-only CI passed on run `49821643560`; unit tests and instrumentation-source compilation succeeded; no artifacts.
- PR #121 (`work/person-context-preference-control`) adds a Settings toggle to include or exclude People intelligence from Local AI prompts. The initial run failed on a missing import in the Local AI screen; corrected head `db107244bf485dda59468a4c64fbebe0c0ac09c2` passed test-only CI on run `49822144568`; no APK or artifacts.
- PR #122 (`work/editable-local-ai-reply-alternatives`) makes all three AI and fallback reply alternatives editable and adds explicit copy-one/copy-all actions. Test-only CI passed on run `49822761850`; no APK or artifacts.
- PR #123 (`work/review-full-local-ai-context`) adds an expandable, bounded-scroll review of every message included in the prepared Local AI context. Test-only CI passed on run `49823067841`; no APK or artifacts.
- PR #124 (`work/show-context-message-timestamps`) adds locale-aware timestamps to each message in the context review and resets the expanded state when a new context is prepared. Corrected-head test-only run `49823594277` is pending; no APK or artifacts.

- PR #124 (`work/show-context-message-timestamps`) adds locale-aware timestamps and an accessible, bounded Local AI context review. Corrected-head test-only run `49823869993` passed; no artifacts.
- PR #125 (`work/search-entire-person-message-history`) adds bounded Room search across all messages in a person's explicitly confirmed linked conversations, with All/Received/Sent filters and literal wildcard handling. Test-only run `49825077537` passed unit tests and instrumentation-source compilation; no artifacts. Device execution of the Room instrumentation regression remains pending.
- PR #126 (`work/filter-local-ai-context-review`) adds sender/text search and received/sent filtering to the full prepared Local AI context; a non-empty search automatically includes messages outside the collapsed preview. Test-only run `49825500749` passed; no artifacts.
- [~] Search prepared Local AI context by source platform and display the platform beside each included message; test-only run `49896232742` passed; physical-device verification pending.
- PR #127 (`work/group-person-profile-message-timeline`) groups recent and full-history search results into device-local calendar-day sections while preserving newest-first order. Test-only run `49825801440` is running; no artifacts so far.

- PR #128 (`work/paginate-full-history-person-search`) extends PR #125 with cursor-based paging beyond the newest 100 search matches. The Room query uses the receivedAt/messageId pair as a stable keyset cursor; instrumentation coverage now checks page boundaries and duplicate-free continuation. Test-only CI passed; physical-device verification pending.

- PR #129 (`work/search-person-history-by-platform`) extends People profile history search to match platform names as well as conversation labels, senders and message text. Instrumentation coverage verifies platform matching remains scoped to the selected confirmed person. Test-only CI passed; physical-device verification pending.

- [~] Filter a person's imported source-file history by platform (PR #143 adds All/platform chips; PR #149 discovers available platforms across the full linked history, including older pages; PR #152 adds explicit loading/error/retry feedback for platform discovery; test-only run `49891602203` passed; physical-device verification pending. PR #151 was closed and replaced by #152.)
- [~] Search linked import-source details by file, conversation, sender or import ID (PR #144 adds local text search; PR #148 moves search and platform filtering into bounded Room queries across the complete linked source history, not only loaded pages; PR #150 adds visible initial-search and pagination errors with retry actions; test-only CI passed; physical-device verification pending).
- [~] Browse all linked import-source records beyond the initial 50 (PR #145 adds bounded 50-record pages and stable ordering; corrected-head test-only CI run `49885692104` passed; physical-device verification pending).


- PR #147 (`work/relationship-map-accessibility-batch2`) adds TalkBack semantics to the interactive relationship canvas, announces visible people and unique confirmed connections plus the selected person, and gives zoom controls explicit accessible names. Unit coverage checks duplicate/invalid link exclusion and selected/unselected descriptions. Test-only CI passed; no APK or artifact. Full app-wide accessibility and physical-device verification remain outstanding.

- PR #146 corrected-head verification passed: test-only run `49885692104` completed unit tests and instrumentation-test source compilation successfully after updating two paginated DAO calls in the deletion instrumentation test. No APK or artifact. Physical-device verification remains outstanding.

- PR #148 (`work/search-all-linked-import-sources`) moves People profile source search and platform filtering into local Room queries across the complete linked source history. Matching records are returned in bounded pages, with a matching-record count; literal substring matching treats `%` and `_` as ordinary characters. Search remains scoped to explicitly linked non-self participants. Instrumentation coverage includes matches older than the first 50 rows, counts, platform mismatch and wildcard literals. Test-only CI passed; physical-device verification pending; no APK or artifact.


- PR #149 (`work/complete-person-import-platform-filters`) loads the distinct, non-blank platforms from all explicitly linked non-self source records. People profile platform chips therefore include platforms found only in older pages; instrumentation coverage checks complete-history discovery and per-person scoping. Test-only run `49889520838` passed; no APK or artifact.
- PR #150 (`work/resilient-import-source-search-errors`) distinguishes a genuine empty search from a Room/query failure, exposes retry for initial searches, preserves already loaded results when pagination fails, and provides a retry action for the failed next page. Test-only run `49890652272` passed; no APK or artifact.

- PR #152 (`work/retry-full-history-platform-discovery-v3`) separates full-history platform discovery from the general profile load, exposes loading feedback, preserves a visible error when Room lookup fails, and provides an explicit retry. Test-only run `49891602203` passed; physical-device verification pending; no APK or artifact.

- Mainline consolidation PR #157 merged into `main` as `9ab792e2926224089f4e1fbeb77b0c9fdde75b79` after test-only run `49896232742` passed unit tests and instrumentation-source compilation. It integrates the verified feature stack plus the source-removal impact preview, resilient writing-style review actions and platform-aware Local AI context review. No APK was packaged or artifact uploaded. Newly developed database backup/restore journal, rollback and recovery code/tests/docs were excluded; APK workflows remain unchanged.

- Post-merge scope audit: commit `a15c628dccf29b5557207109f638335fe599dded` removes six database backup/restore-specific source, test and design files that were caught in the consolidated tree. The final main tree contains no restore journal/envelope/recovery planner, rollback observer, restore-specific tests/docs, or one-time APK workflow. The pre-existing baseline key-store staging methods were not expanded and remain outside active use; do not extend or expose them.

- PR #96 was closed as redundant: main already splits insight-history search on Unicode whitespace and separator characters (`isWhitespace` plus `Character.isSpaceChar`), and the existing unit suite includes Unicode-separator coverage.

- Mainline follow-up PR #158 merged as `714004e751f172d7632a116c77d27a02a251f94b` after test-only run `49897695573` passed. It adds stale-profile pagination guards and lookahead-based has-more detection; no APK or artifact.

- APK workflow safeguard: `android-apk.yml` now has no automatic push trigger and its job is disabled. An unintended main-push build was cancelled before artifact upload; the run produced no artifact. The separate one-time device APK request remains tracked in issue #137 and has not been executed.

- PR #169 (`work/preserve-meta-self-identity-on-reimport`) preserves previously confirmed Instagram/Messenger self-sender aliases and applies an explicit correction to already-imported messages on an identical re-import without duplicating messages. Test-only CI run `49911411852` passed; physical-device verification pending.
- PR #170 (`work/prevent-meta-thread-identity-collisions`) keys Meta conversations by the selected document identity and ZIP inbox entry path, and scopes source-content hashes to the conversation. This prevents distinct same-title/same-participant threads from being silently combined or one thread's identical JSON being skipped because another thread imported it first. Test-only CI pending; no APK or artifact.
- PR #171 (`work/strict-meta-export-field-types`) rejects unexpected JSON objects/arrays/numbers as sender names, message content or participant labels rather than coercing them into apparent text/identities. Malformed rows are counted as skipped; supported numeric and numeric-string timestamps remain accepted. Test-only CI pending; no APK or artifact.
- Meta export identity guardrail: titles and participant similarity are descriptive only, never proof that two conversations are the same. Use the selected source identity plus the per-thread ZIP path; keep raw document URIs out of persisted records (only a digest is used).

- PR #172 (`work/people-map-ui-refresh`) advances the visible product UI: People Intelligence source-message evidence is collapsed per insight and expands on demand with a content-size transition; the profile adds compact observation/evidence/pending-review counts. The relationship map adds saved-people, manually confirmed-link and unlinked-person counts, repeats the no-group-chat-inference boundary, and uses deterministic axial coordinates for a true two-ring hexagonal honeycomb around YOU. Node hit-testing follows the rendered node size; existing confirmed-link inspection, zoom/pan, search and paging remain. Local AI home now has direct People and Relationship Map shortcuts. Pure tests cover coordinate ordering and bounds. No schema changes, outbound data, APK or artifact. Latest map geometry and home shortcuts are committed on the PR head; CI and physical-device visual/accessibility verification remain pending.

- PR #173 (`work/full-history-people-analysis`) removes the 500-incoming-message cap from People Intelligence. It reads all explicitly linked incoming messages in 250-row keyset pages, releases the database lease between pages, and incrementally retains topic counters plus at most 50 newest evidence references per topic. It reports progress and total reviewed messages. Outgoing messages and unlinked group participants remain excluded; analysis stays on-device and does not load the complete history into memory. Unit coverage compares streaming with one-shot results over 1,275 messages; an instrumentation test covers 520 same-timestamp rows, keyset ordering, duplicate-free paging and sender isolation. Test-only run `49914853185` passed unit tests and instrumentation test-source compilation; instrumentation execution and physical-device performance checks remain pending.

- PR #174 (`work/full-history-communication-patterns`, stacked on PR #173) removes the remaining 500-message cap from People-profile communication-pattern statistics. It keyset-pages the selected person's linked incoming messages plus the user's outgoing messages in those same conversations, excludes other group participants, releases the database lease between 250-row pages, yields between pages and shows progress. A bounded accumulator retains aggregate counts and only five newest example IDs; stable timestamp/ID ordering is shared with the one-shot analyzer. Unit coverage compares paged and one-shot results over 1,275 messages; instrumentation coverage checks 520 incoming, 20 outgoing and 30 excluded unlinked group messages. Tests are committed but not yet run in CI; no schema migration, outbound data, APK or artifact.
