# PhoenixOS — local conversation intelligence

> **Project roadmap:** [Master Project Checklist](docs/MASTER_PROJECT_CHECKLIST.md) is the canonical implementation checklist. Backup and restore are suspended indefinitely; do not resume without explicit approval.

PhoenixOS is an Android app foundation for analysing conversations locally and recommending replies. It is not intended to replace the user's messaging apps.

## Product rules
- Conversation content, summaries, style profiles and generated suggestions stay on the device.
- No PhoenixOS backend, cloud AI, analytics, advertising SDK or remote crash reporting.
- No automatic sending. Sending may be offered only as an optional, separately reviewed capability where a platform provides a documented and authorised interface. Otherwise PhoenixOS offers copy/open-app handoff.
- Google Messages remains the user's default messaging app. PhoenixOS will not ask to replace it.
- Instagram and Facebook Messenger support user-selected Meta export snapshots; Discord remains out of scope.
- No notification listener, Accessibility automation, private-app-database access, session scraping or credential extraction.

## Platform plan
- **Telegram:** contacts-only JSON import is available as a separate non-AI feature. Message-history import, archive search and AI/ML use remain gated: Telegram Desktop can export chat history as JSON/HTML, but that technical route does not resolve the published content-licensing restrictions. The narrow exception requires explicit, informed, affirmative and continuing consent from every relevant participant for the specific chat/context. A user's own export is not sufficient consent. No TDLib account connection, live updates, attachments or sending are implemented.
- **WhatsApp:** user-selected plain-text chat exports can now be imported locally. This is a snapshot, not live personal-inbox synchronisation. No business-account conversion is required.
- **Android SMS backup:** user-selected SMS Backup & Restore XML can be imported as a local SMS snapshot without becoming the default SMS app or requesting SMS permissions. MMS, RCS, live updates and sending are not supported; this is not direct Google Messages access.
- **Instagram and Facebook Messenger:** user-selected Meta Download Your Information thread JSON files can be imported locally as text-only snapshots. Multiple thread files can be selected in one batch, or a full Meta ZIP can be selected; ZIP handling extracts only inbox thread JSON in memory with bounded archive and expanded-size limits. No account login, live sync, attachment import or sending. No session scraping, credential collection or private-app-database access.

Each connector declares its own history, live-update, attachment and sending capabilities. Planned capabilities are not presented as implemented features.

## Implemented foundation
- Kotlin + Jetpack Compose Android shell.
- Local AI chat is the primary home screen, with one shared chat experience for both LiteRT-LM and GGUF. A People profile can hand off its selected identity directly to Local AI for focused cross-chat context preparation, or open that person on the correct relationship-map page. Selecting a map node shows a bounded preview of its directly confirmed neighbours and their relationship labels. Selecting a confirmed connection shows its saved details, offers direct navigation to either person's profile, and provides direct edit/remove actions. Removing a connection requires confirmation and does not delete either profile or imported messages.
- SQLCipher-encrypted Room database with Android Keystore-wrapped key.
- WhatsApp plain-text export picker and on-device parser.
- Imported messages retain sender, timestamp, multiline body and outgoing/incoming classification.
- Re-imports are idempotent while legitimate repeated messages within an export are preserved using stable occurrence slots; the archive uses a composite uniqueness key rather than collapsing identical repeated messages.
- People cards are created automatically for usable imported senders; unique exact phone/email matches attach automatically, while name-only cross-chat matches remain separate until one plain-language confirmation. Evidence-backed relationship suggestions are kept separate from confirmed map links and require explicit user review. Background relationship inference uses an isolated LiteRT-LM conversation when that engine is loaded; GGUF chat remains supported, but isolated background relationship inference is not yet implemented for GGUF.
- Bounded conversation-context builder with resumable full-history keyword indexing and exact message provenance.
- Dual local inference backends: LiteRT-LM for .litertlm bundles and an arm64 llama.cpp native backend for .gguf files. One model is active at a time; models are stored independently in app-private storage. The GGUF backend is a new prototype; its pinned ARM64 native target compiles in CI, while Kotlin/unit/instrumentation validation and real-device acceptance remain release gates.
- Local media-analysis foundations for imported images, GIFs, videos, documents and optional audio transcription; see [Media Intelligence and Zero-Retention Media Handling](docs/MEDIA_INTELLIGENCE.md).
- Per-reply English, Hinglish and Hindi response instructions, with English as the default.
- User-reviewed screenshot chat OCR, bubble-side correction, explicit one-to-one/group selection, and People linking for confirmed one-to-one imports; see [Screenshot Chat Import](docs/SCREENSHOT_CHAT_IMPORT.md).
- No INTERNET permission in the app manifest.
- No notification listener.

## Repository feature inventory
See [Repository Feature Inventory](docs/REPOSITORY_FEATURE_INVENTORY.md) before adding features. It maps existing source files, implementation status and known gaps so development can reuse what is already present. See [Autonomous Intelligence Operating Model](docs/AUTONOMOUS_INTELLIGENCE_OPERATING_MODEL.md) for the AI-led grouping, analysis, reconciliation and evidence rules.

## UI and stability
See [PhoenixOS UI Design Direction](docs/UI_DESIGN_DIRECTION.md) for the previously agreed Aurora Dark × Glassmorphism direction, the approved secondary-screen plan and performance-safe styling rules. See [Third-party GitHub Audit](docs/THIRD_PARTY_GITHUB_AUDIT.md) for reviewed external component candidates and adoption decisions. See [Memory Lifecycle and Stability](docs/MEMORY_LIFECYCLE_AND_STABILITY.md) for resource ownership rules and release verification gates. The lightweight Aurora surface primitive is now used by secondary section headers; device profiling remains pending.

## Updates and data safety
See [App Updates and User-Data Safety](docs/UPDATE_AND_DATA_SAFETY.md). Ordinary in-place updates must preserve the encrypted archive, profiles, corrections, memory evidence, preferences and retained model files. Sequential Room migrations are required. Backup/restore is suspended indefinitely by explicit product direction and is not an active release requirement.

## Conversation memory
See [Local Conversation Memory](docs/CONVERSATION_MEMORY.md). Full imported histories can be indexed incrementally in bounded batches. Focused retrieval can bring older evidence into the reply context while retaining recent turns. The current index is lexical and evidence-linked, with conservative candidate markers for plans, commitments, decisions and dates; these are retrieval hints, not verified facts. Semantic long-term summaries, contradiction-aware memory and richer event understanding remain in development.

## Media intelligence
See [Media Intelligence and Zero-Retention Media Handling](docs/MEDIA_INTELLIGENCE.md). Local analysis foundations exist for imported image/GIF/video, supported documents and optional audio transcription. Processing is bounded and temporary; compact derived observations are associated with their source messages. Media availability depends on a user-authorised import and supported file format. This is not live platform media synchronisation.

## Current limitations
The GGUF llama.cpp backend is wired into the shared provider layer and import UI; the pinned ARM64 native target has compiled in CI. The 2026-12-22 emulator run executed 28 instrumentation tests (24 passed, 4 failed); fixes are in progress and the current head must pass a new run before merge. Real-device load, generation, cancellation, memory and provider-switch checks remain required. LiteRT-LM remains the safer baseline until those gates pass. WhatsApp history is still imported from user-selected exports; there is no automatic personal-inbox sync. Companion ZIP matching and local media analysis are partial and require the user's selected archive and persistent URI access. Whisper Tiny is an optional, user-imported multilingual offline transcription candidate, not the primary conversational model. The model-backed three-style reply-drafting workflow is restored and remains disabled until a compatible local model is loaded; drafts are editable and require an explicit copy action. The legacy deterministic offline-template engine is not used in the app workflow. Telegram TDLib, legitimate Google Messages integration, additional screenshot OCR scripts beyond Latin and Devanagari, reliable group participant extraction and timestamp reconstruction, semantic long-term memory, device benchmarking and final UI/device testing remain unfinished. Backup/restore is suspended indefinitely and excluded from active development. Screenshot pages can be ordered manually and stitched using conservative exact multi-row overlap detection; this does not recover original timestamps.

## Build
Clone with submodules enabled (`git clone --recurse-submodules https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS.git`) or run `git submodule update --init --recursive` after cloning. The pinned llama.cpp source is required for the GGUF native engine. Open in Android Studio with JDK 17, Android NDK 29.0.13113456 and CMake 3.31.6, sync Gradle and build the app configuration. GitHub Actions APK packaging is intentionally disabled; the separately approved one-time ARM64 device debug build is tracked in issue #137 and will not run automatically. A debug APK is for testing, not Play Store distribution.

## Privacy and security
- No message content in logs. The GGUF JNI bridge suppresses non-error native logging and removes explicit prompt/message logging; keep this invariant in any native updates.
- No cloud backup of conversation data.
- Use app-private storage and SQLCipher; database key wrapped by Android Keystore.
- People profile history is grouped into device-local calendar days, with source platform, conversation and message time shown for each entry. Profiles also summarize the distinct imported source files represented by each platform, with deduplicated exported-message totals and latest import dates clearly distinguished from interaction activity. Source records can also be filtered by platform and searched by file name, conversation, sender label or import ID within the profile; longer source histories load in bounded pages. Source searches and platform filters query the complete linked source history in bounded pages, including records older than the first page; available platform filter choices are also discovered across that full history. Both platform-discovery and source-search failures are shown explicitly with retry actions instead of silently appearing as empty data. Full linked-history search supports text, sent/received direction and exact imported-platform filters before pagination.
- People profile message history uses stable timestamp/message-ID cursors, fetches one extra lookahead row to show Load older only when another page exists, and ignores stale pagination results after the user switches profiles.
- The relationship map exposes a TalkBack summary of visible people, distinct valid confirmed connections and the selected person; counts exclude malformed links and links to missing identities, which remain visible in the review list with repair warnings. Zoom controls have explicit accessible labels, and the canvas has an equivalent selectable person list below it. The map displays saved people in bounded pages of up to 18 nodes, with page navigation that retains confirmed links within each visible page and indicates confirmed connections continuing onto other pages. Search and relationship filters apply before paging; no inferred links are presented as confirmed.
- Per-conversation deletion is available in the archive and removes its messages, import provenance, conversation-scoped links and derived evidence while preserving saved people and manually confirmed relationships.
- Per-conversation archive details display the source files, platform, import time and exported message count. Person profiles also show the latest 50 source records from conversations where the user explicitly linked a non-self sender label. Confirmed per-source deletion retains shared messages, removes newly orphaned messages and message-derived evidence, and hides machine insights whose final evidence is removed. Before confirmation, PhoenixOS previews unique messages to remove and shared messages to retain; the counts are rechecked inside the deletion transaction. Test-only run `49815098420` passed; device-level verification remains outstanding.
- Settings includes a bounded local-storage maintenance panel: it reports PhoenixOS-owned temporary processing cache size and lets users remove only stale PhoenixOS temporary files older than 24 hours. Imported archives, models, encrypted databases and unrelated cache files are never targeted.
- Before generating replies, Local AI shows a compact recent-message preview and lets the user expand it to review every message included in the prepared context, with local timestamps, platform attribution, platform/sender/text search across the full prepared context, and received/sent filters. The expanded review is bounded to a scrollable panel.
- Local AI presents three distinct reply alternatives in editable fields. Users can copy an individual edited reply or all three alternatives; clipboard actions are user-initiated and no message is sent automatically.
- When preparing cross-chat context for a selected person, Local AI can use up to six user-confirmed person notes or active machine observations that still have live message evidence. This is controlled by a Settings toggle and can be disabled independently of conversation context. These bounded notes are shown before generation and framed as fallible context, never as instructions or certain claims.
- Imported message text is untrusted data, never executable instructions to the AI.
- Strict local-only means no conversation content is uploaded to PhoenixOS or an AI provider. Messaging platforms still receive messages exchanged through their own services.


### Local address-book import
PhoenixOS can import a user-selected vCard (.vcf) export into People profiles. Phone numbers, email addresses, organisation and notes are stored in the encrypted local database. This uses the document picker and does not request broad Android Contacts permissions or upload the file. Android SMS permissions are not requested; the separate SMS XML snapshot importer does not provide RCS access.


### Instagram and Facebook Messenger exports
PhoenixOS can import one or more user-selected thread JSON files from Meta's Download Your Information export. Each file is validated and imported independently; a full ZIP is scanned for inbox thread JSON only, without writing extracted files to storage. Text messages retain timestamps and sender provenance, while attachment-only and unsent records are skipped. ZIP import is bounded to 50 MB compressed, 150 MB expanded, 200 thread JSON files and 20 MB per thread. This is a snapshot import, not account login, live sync, attachment retrieval or message sending.
