# Current consolidated status — 2026-12-24

> This is the live release-status section. Historical PR-by-PR logs have been condensed below; old workflow results are not evidence that the current integration head is green.

## Current integration and verification

- Consolidated candidate: [PR #247](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/pull/247), branch `integration/phoenixos-safe-union-2026-12-21`, based on current `main`. The current branch head at this review is `be2c50b34b70c64ebf4dbc0cb81152a36c206a6d`. PR #247 remains draft and unmerged; `main` has not been changed.
- This cycle removed three permanently disabled UI branches from `LocalAiHomeScreen.kt`, including the redundant onboarding/setup hero, manual context-selection UI and redundant Explore tiles. It also removed the reply-suggestion card from the primary chat surface so the home screen is a normal multi-turn chat, not a three-suggestion workflow.
- The chat screen now uses the full linked conversation set by default; an explicitly requested person context remains supported. The main screen no longer contains obsolete setup/navigation callbacks or unused helper/state declarations from the removed UI.
- The Local AI visibility instrumentation test now scrolls to the chat prompt, checks the no-model first-run prompt and asserts that reply suggestions are absent.
- The durable analysis queue instrumentation test now explicitly returns `Unit`. Its final DAO operation returns an affected-row count, which made the previous JUnit 4 test method non-void and caused the runner-initialization failure.
- The previous full emulator run (head `7d043a3f41df43e83ff782a792753f3d52917d65`) passed 679 Kotlin unit tests, ARM64 native compilation and instrumentation-source compilation, but failed 2 of 29 emulator instrumentation tests. The current cleanup head has not yet earned a passing full test-only run.
- No release APK has been built or uploaded. The one-time release workflow remains gated by the explicit `[phoenixos-one-time-apk]` marker and is not to be triggered as part of ordinary test cycles.

## Product behaviour and user effort

- The home destination is a chat-first assistant. Importing is available from Chat; model selection/import is available in Settings. The user should not have to configure manual context selectors, build People cards, run analysis commands or understand model internals.
- Imports trigger cumulative archive indexing, identity organisation and evidence-backed People analysis in the background. Full linked incoming histories are processed through durable bounded message-ID pages, not a fixed last-12/last-24 sample.
- Exact unambiguous phone/email matches may be linked automatically. Name-only or conflicting identity/relationship claims remain reviewable and require confirmation.
- GGUF and LiteRT-LM remain supported as separate user-imported model formats. Only one heavy runtime should be resident at a time; shutdown, cancellation and post-load memory reserve protections remain release gates.
- Model weights are not bundled into the APK and are never downloaded automatically. AI processing stays on-device; no conversation content is sent to cloud services.

## Current release gates

- Re-run the full test-only suite on the current branch head, including the repaired chat visibility and durable queue instrumentation tests. Do not count cancelled or superseded runs.
- Verify fresh database creation and migrations, source deletion, evidence cleanup, durable queue retry/fairness and startup recovery on the current head.
- Stress-test GGUF and LiteRT-LM load, generate, cancel, unload, switch and low-memory behaviour. Profile repeated use for leaks and stale native/runtime resources.
- Complete real import and UI checks on Lava Blaze 5G (Android 14 / 6 GB RAM) and POCO C75 (4 GB RAM).
- Verify the separate Qwen3-0.6B LiteRT-LM file and multilingual Whisper Tiny int8 ZIP for exact compatibility, licence, hashes, integrity and offline import. Keep both outside the APK.
- Re-upload and verify the exact user-supplied purple phoenix icon artwork; the currently tracked art is an earlier placeholder.
- Telegram remains contacts-only and excluded from AI analysis. Backup/restore remains suspended indefinitely; app lock remains paused; Discord remains out of scope.

---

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
- [~] User-first AI experience: PhoenixOS automatically imports, creates provisional People cards, performs safe exact phone/email matching, indexes and analyses histories in the background, and maintains evidence. Users are never expected to understand model formats, queues, tokens or manual tagging; only genuinely ambiguous identity/relationship decisions require confirmation.
- [~] Model setup is non-technical: detect compatible file format automatically, prefer/load an already imported model when memory gates allow, and explain the one-time model-file selection in plain language. No auto-download or cloud inference.
- [~] Guided Local AI setup checklist for imported history, linked people and loaded local model (PR #132 adds state-driven next steps; CI/device test-only verification passed; device verification pending)
- [x] Tile-based navigation between major sections
- [x] Appearance settings foundation
- [~] Final navigation structure and transitions (PR #197 replaces bottom tabs with the agreed ChatGPT-style side drawer; destination transitions remain animated; responsive/device verification pending)
- [~] Natural multi-turn Local AI conversation interface (PR #197 replaces the reply-card workflow with an ongoing local-model chat; transcript persistence and model-context rehydration are implemented and test-only CI passed; device verification pending)
- [~] Unified Aurora Dark × Glassmorphism visual language across screens (shared violet/cyan/plum palette, translucent surfaces, layered dark backdrop and rounded component shapes added in PR #197; CI and device visual verification pending)
- [~] Shared animated section introductions and Aurora theme roles across People, Relationship Map, Chat, Communication Profile and Settings; global cards use translucent surfaces and shared rounded shapes; top bar is translucent and section titles remain animated (test-only run `50077889203` passed unit tests and instrumentation-source compilation; device verification pending)
- [~] Local AI home now uses the chat-first Aurora surface, simplified assistant copy, optional context controls and a persistent multi-turn chat; workspace loading/error states remain explicit (test-only run `50077889203` passed unit tests and instrumentation-source compilation; device verification pending)
- [~] Local AI workspace destinations now use icon-led translucent navigation tiles with clearer tap affordance; People manager has an animated first-person empty state, and Conversation Archive has animated loading/empty states with archive rows withheld until loading completes (CI and device test-only verification passed; device verification pending)
- [~] Relationship Map selected-person detail panel now enters/exits with a fade-and-expand transition and animates its content-size changes; selected-profile details remain limited to confirmed neighbours and retain direct profile navigation (CI and device test-only verification passed; device verification pending)
- [~] People profile dialog now animates content-size changes as its evidence, contact details and message sections expand or filter; profile summary stat tiles animate sizing changes while preserving the existing profile navigation and confirmation boundaries (CI and device test-only verification passed; device verification pending)
- [~] Full coordinated UI redesign to match approved option 4 (Aurora Dark × Glassmorphism: violet/cyan/plum accents, layered dark surfaces, translucent section cards, side-drawer navigation and removal of privacy-marketing copy; PR #197 first coordinated pass committed, full-screen visual/device acceptance pending)
- [~] Consistent navigation behaviour on phone and larger screens (side drawer is now the primary navigation; large-screen layout and device acceptance remain pending)

### Main screens
- [~] Local AI — primary home and conversation workspace (PR #197 makes the multi-turn conversation the main surface, collapses source inspection, removes redundant setup/promo panels, and keeps chat available without an imported context; final device visual test-only verification passed; device verification pending)
- [x] People — identities and linked participants
- [x] Relationship Map — interactive network
- [x] Chat — imported conversations and archive (renamed from Conversations)
- [x] Communication Profile — communication and writing-style intelligence
- [x] Settings — appearance, local model, integrations and data controls

### Branding and appearance
- [~] Current repository phoenix artwork is an earlier concept placeholder, not the exact purple icon later supplied on 2026-12-17; re-upload and commit the exact original before the final icon pass
- [~] Launcher resource names, adaptive and round variants exist; exact artwork and installed-icon verification on a target device remain pending
- [x] Adaptive icon variants
- [x] Round icon variant
- [x] Branded Android 12+ splash theme and pre-Android 12 launch background added
- [~] Dark theme (Aurora Dark palette and layered translucent surfaces implemented; visual acceptance on target devices pending)
- [~] Light theme (theme-aware light palette and Follow device/Dark/Light setting implemented; visual acceptance pending)
- [~] Follow-system appearance (setting is implemented; device verification pending)
- [~] Typography and spacing consistency (shared shape system, consistent section spacing and typography hierarchy applied to the main navigation surfaces; app-wide visual audit pending)
- [x] Correct image cropping and sharpness (square phoenix artwork preview checked)
- [~] Polished icons and component styling (drawer icons, selected states, shared shapes and translucent surfaces updated; launcher/icon artwork and full app audit pending)
- [~] Purposeful animations and transitions (destination-level AnimatedContent transitions, animated onboarding, section introductions, map selection and profile/People interactions; device visual acceptance pending)
- [~] Reduced-motion support (Compose animations use the Android animation-duration scale; explicit accessibility acceptance remains pending)
- [~] Accessibility and touch-target checks (relationship map now exposes a screen-reader summary and labelled zoom controls; full app-wide audit remains pending)
- [~] Relationship map visual semantics: remove spokes that visually implied unconfirmed user-to-person relationships; render layout rings, confirmed person-to-person edges only, improve centre text contrast, and explain the distinction to screen readers (regression test added; device test-only verification passed; device verification pending)
- [x] One-time Local AI welcome/onboarding card with import, model setup and People steps
- [~] First-run explanation and connector capability disclosures added; permission/accessibility wording audit pending

## 2. People, identities and relationship intelligence

### Identity management
- [x] Persistent identity database foundation
- [x] Create people manually
- [x] Link sender labels from imported conversations
- [~] Suggest contact-to-chat matches from imported phone numbers with explicit user confirmation (PR #109; CI/device test-only verification passed; device verification pending)
- [x] Rename people
- [x] Unlink sender labels
- [x] Prevent fuzzy/name-only automatic identity merging
- [x] Automatically create provisional People cards for usable imported senders
- [x] Automatically attach only unique exact phone/email matches to one saved person
- [x] Self-identity filtering foundation
- [ ] Verify self-exclusion across every relevant screen and analysis
- [~] Identity correction tools include rename, explicit sender linking/unlinking, profile deletion and avatar changes; broader cross-export correction audit pending
- [~] Explicit participant-overlap matching and phone-number suggestions exist without automatic merging; edge-case validation across differently named exports pending

### Profiles and avatars
- [x] People profile foundation
- [x] Offline avatar placeholders
- [~] Import contacts from a user-selected vCard (.vcf) address-book export (PR #108 adds local vCard import; device test-only verification passed; device verification pending)
- [D] Personal-photo upload is not part of the agreed first-release avatar scope; offline changeable avatar placeholders are implemented
- [x] Choose and change an offline avatar placeholder from the People profile controls
- [~] Reset avatar (reset-to-default action added in PR #103; test-only verification passed; device verification pending)
- [x] Individual relationship profiles
- [~] Detailed per-person timelines (profile message history now groups entries by local calendar day; richer event-level timeline remains pending)
- [~] Use a one-row lookahead for accurate profile-history has-more state and reject stale pagination results after profile switches (PRs #89/#90; consolidated test-only run `49897695573` passed; physical-device test-only verification passed; device verification pending).
- [~] People profiles show paginated message history, day grouping, platform/source provenance, search and confirmed-neighbour links; richer event-level summaries remain future work
- [~] Filter full linked-history search by imported platform (PR #131 adds platform chips and SQL-level filtering before pagination; test-only CI passed; physical-device test-only verification passed; device verification pending)
- [~] Show original platform alongside each message in the person timeline (PR #133 adds platform provenance to timeline previews; CI/device test-only verification passed; device verification pending)
- [~] Summarize imported source-file coverage by platform on each People profile (PR #134 adds deduplicated platform coverage counts; CI/device test-only verification passed; device verification pending)
- [~] Show deduplicated exported-message totals and latest import date per platform in People profiles (PR #142 extends source coverage without presenting import dates as interaction activity; CI/device test-only verification passed; device verification pending)
- [~] Local AI automatically prepares a cross-chat person briefing with recurring topics and evidence-backed plans; a separate persistent activity-summary panel remains future work

### Relationship intelligence
- [x] Manual relationship creation
- [x] Confirmed relationship storage
- [x] Relationship Map foundation
- [x] Honeycomb/network map foundation
- [~] Interactive honeycomb map (hexagonal nodes and guides, confirmed relationship edges, tap selection, pan/zoom, search/filter and bounded 18-person pages; CI/device visual acceptance pending)
- [~] Represent the full confirmed network through bounded pages and off-page connection notices; device acceptance pending
- [~] Confirmed links store a relationship label and optional note; no unvalidated numeric relationship-strength score is presented
- [x] Distinguish confirmed relationships from inferred possibilities (only manually confirmed person-to-person links are drawn; no inferred link is presented as fact)
- [~] Confirmed relationships are distinguished from suggestions and source-linked People insights show evidence; broader relationship-confidence presentation remains pending
- [~] Evidence-backed relationship hypotheses may be proposed from explicitly linked people and separate message evidence; they remain unconfirmed until the user reviews them. Only confirmed links are drawn as map facts. Background isolated inference currently requires LiteRT-LM; GGUF chat is supported but its separate-context background inference remains pending.
- [~] Zoom and drag (PR #111 adds pinch/drag pan, zoom controls, reset and transformed hit-testing; CI/device test-only verification passed; device verification pending)
- [~] Screen-reader access to relationship map (summary and zoom labels implemented; confirmed-connection counts now exclude duplicate, malformed and missing-person records, with regression coverage; full app-wide accessibility and device test-only verification passed; device verification pending)
- [~] Search people on map (name search and direct-neighbour expansion already present; test-only verification passed; device verification pending)
- [~] Filter relationships by confirmed relationship label (PR #110 adds filter chips and filtered graph projection; CI pending)
- [~] Tap a person to open their profile (direct map-to-People profile navigation added in PR #105; CI pending)
- [~] Tap a connection to inspect details (existing edge selection opens its confirmed label, note and creation date; PR #140 adds direct navigation to either endpoint profile; device test-only verification passed; device verification pending)
- [~] Manual corrections and hiding (existing relationship records can be edited; PR #146 adds a confirmation step before deleting a manually confirmed link and direct edit/remove actions from edge details; corrected-head test-only CI passed on run `49885692104`; physical-device verification remains pending)
- [~] Navigate larger networks in bounded 18-person pages (PR #130 adds paged map projections and Previous/Next controls; test-only CI passed; physical-device test-only verification passed; device verification pending)
- [~] Indicate confirmed links that continue across map pages (PR #135 adds a deduplicated off-page connection notice; CI/device test-only verification passed; device verification pending)
- [~] Larger-network layout uses bounded 18-person pages, stable ordering and off-page link notices; target-device performance pending
- [~] Relationship inference is restricted to evidence-backed, reviewable suggestions and never presented as fact before user confirmation; broader longitudinal inference and GGUF isolated analysis remain pending.

### Conversation archive
- [x] Persistent conversation archive
- [x] Conversation search
- [x] Message-history retrieval
- [x] Per-conversation message search foundation
- [~] Date filters (controls exist in the archive; visual/device verification remains pending)
- [x] Conversation archive includes imported message history and source-file provenance
- [x] Archive search, platform/date filters, order control, source removal and per-conversation actions

## 3. Intelligence Card and evidence-backed insights

### Observation generation
- [x] Insight database and DAO foundation
- [x] Deterministic local insight analyzer
- [x] Evidence records linked to source messages
- [x] Evidence display in People profiles
- [~] Keep evidence lists readable in People profiles: show three supporting messages initially and allow explicit expansion to all evidence; reset expanded state when switching profiles; UI test-only verification passed; device verification pending
- [x] Minimum evidence threshold for recurring-topic observations
- [x] Manual correction of observations
- [x] Dismiss observations
- [x] Delete observations
- [x] Protect user-confirmed observations from silent replacement
- [x] Evidence refresh foundation
- [~] Actual local-model-generated summaries (opening a selected person's Local AI workspace can automatically generate a concise relationship briefing using linked history, saved People memories, confirmed relationship links and plan/reminder evidence; model/device quality evaluation pending)
- [~] Evidence-backed recurring-topic insights and a 16-signal communication-style profile exist; broader realistic-dataset quality evaluation pending
- [~] Richer relationship context (Local AI now receives user-confirmed relationship-map links and the existing People-card memories; broader relationship inference remains intentionally evidence-gated)
- [~] People insights show supporting evidence and review state; calibrated confidence language and realistic-dataset evaluation remain pending
- [~] People profile is the shared identity and evidence surface and is linked from Local AI and Relationship Map; cross-screen consolidation polish pending
- [~] Regression tests cover evidence thresholds, source deletion and review transitions; realistic opt-in dataset quality evaluation pending

### Reviewable insight updates
- [x] Store proposed updates separately from confirmed observations
- [x] Show visible new-update indicator
- [x] Present existing and proposed observations side by side
- [x] Show supporting evidence for proposed change
- [x] Provide **Accept update**
- [x] Provide **Keep current**
- [x] Preserve previous accepted versions
- [x] Avoid repeatedly showing a dismissed proposal without genuinely new evidence
- [~] Evidence history and proposed-update review actions exist; remaining visual/accessibility polish pending
- [~] Latest release-readiness test-only run `50090972295` passed unit tests, instrumentation-source compilation and APK-verifier shell syntax; emulator execution and physical-device acceptance remain pending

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
- [~] Maintain a persistent encrypted local writing-style profile snapshot containing aggregate metrics and a versioned one-way fingerprint of approved message IDs; refresh after Approve/Reject/Uncertain/Undo and rebuild when the approved sample set changes (unit and migration regression tests added; test-only verification passed; device verification pending)
- [x] Analyse TXT chat exports through the supported WhatsApp import/review path
- [x] Analyse screenshots through the reviewed OCR sample path
- [x] OCR screenshot text
- [~] Support other appropriate imported formats (plain-text paste is supported, one outgoing message per line, capped at 2,000)
- [x] Compare samples against confirmed-user baseline (only explicitly approved outgoing messages; selected conversation excluded)
- [x] Highlight differences across 16 measurable style signals
- [x] Show example messages and per-signal baseline/sample values
- [D] No authorship probability is shown from heuristic style differences; only measurable signal differences and evidence volume are presented to avoid false certainty
- [x] Avoid treating difference as proof another person wrote something
- [x] Show evidence-volume indicator based on message counts only; do not present it as author probability
- [x] Writing-style review offers explicit Approve action for trusted outgoing messages
- [x] Writing-style review offers explicit Reject action
- [x] Writing-style review offers explicit Uncertain action
- [x] Approve/Reject/Uncertain decisions refresh the trusted baseline and persisted writing-style profile
- [x] Confirmed writing identity is not silently rewritten; decisions are explicit and undoable
- [x] Keep processing on-device; pasted samples are analysed in memory and are not archived

## 5. Local AI, models and conversation intelligence

### Context engine
- [x] Local context-engine foundation
- [x] Bounded context preparation
- [x] Topic retrieval
- [~] Filter common Devanagari function words, pronouns and low-information modifiers from local lexical indexing and query expansion (expanded regression coverage in PR; test/CI test-only verification passed; device verification pending)
- [x] Recent conversation continuity
- [x] Cross-conversation context foundation
- [~] Persistent local archive memory index (PR #197 incrementally indexes all imported conversations with source-linked keyword evidence and plan/commitment/decision/date/preference/milestone/reminder markers; test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Model-backed People analysis processes the complete linked history through resumable sequential batches of at most eight messages; no fixed 24-message sample. Reconciliation covers up to 256 eligible people per pass; duplicate enqueue preserves retry state and queue position; successful pages rotate fairly. DAO instrumentation regression added; latest emulator run had 4 failures under correction, so current-head verification is pending.
- [~] Evidence-backed people memory builder (PR #197 automatically refreshes existing People cards when opened with the local model loaded; model sees existing confirmed/observed memories, validates every candidate against at least three linked incoming messages, and queues changed claims for review; test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Query-time memory retrieval for every assistant turn (PR #197 retrieves relevant evidence across linked conversations using lexical/synonym and event-signal matching; test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Linked-person context in the assistant prompt (the assistant uses existing People-card memories, user-confirmed relationship-map links and linked cross-chat history; selecting a person automatically prepares context and can generate a plain-English briefing; quality evaluation pending)
- [D] Vector embeddings are excluded from the first-release low-memory target profile; explainable lexical/synonym/event retrieval is used, while People-card insights and selected-person briefings provide local summaries
- [~] Full archive indexing, event-signal retrieval and cross-chat briefings are implemented; topic-evolution quality evaluation remains pending
- [~] Persistent assistant chat-session history across app restarts (encrypted Room sessions, transcript rehydration, 100-turn cap and source-deletion cleanup implemented in PR #197; latest CI/device verification pending)
- [~] Open a selected People profile directly in Local AI context preparation (PR #136 adds a profile-to-Local-AI handoff with explicit person selection; CI/device test-only verification passed; device verification pending)
- [~] Jump from a People profile to the correct paged relationship-map node (PR #138 adds a profile-to-map handoff that clears filters, selects the person and opens their map page; CI/device test-only verification passed; device verification pending)
- [~] Show direct confirmed neighbours in the selected relationship-map node details (PR #139 adds a bounded, name-sorted neighbour preview with profile navigation; CI/device test-only verification passed; device verification pending)
- [~] Connect People intelligence to Local AI (cross-chat reply context now includes a bounded set of user-confirmed notes and active observations with surviving evidence; surfaced to the user and framed as fallible hints)
- [~] Validate context relevance and prevent unrelated information leaking into prompts (Local AI allows inspection, search and direction filtering of every prepared message before generation; broader relevance evaluation remains pending)
- [~] Clarify preview-only filtering and show visible/total prepared message counts in Local AI; UI test-only verification passed; device verification pending

### Reply generation
- [D] Canned/offline starter reply interface removed by product direction; local model conversation is the primary interaction
- [D] Three-style Natural/Friendly/Thoughtful reply controls retired; the assistant drafts one message only when explicitly requested
- [D] Three-alternative reply workflow removed by product direction; reply drafts remain available only when explicitly requested inside the assistant conversation
- [D] Three-reply prompt sampling and labelled-option parsing retired with the reply-suggestion workflow; normal chat context uses the assistant-context and follow-up prompt paths
- [~] Natural multi-turn local assistant conversation seeded with imported history and query-specific memory retrieval (PR #197; encrypted per-context transcript persistence and model rehydration added; test-only CI passed on commit befaec8 (unit tests + instrumentation source compilation))
- [~] Persist assistant turns and restore active chat sessions (encrypted Room storage, per-context restoration and model rehydration implemented; bounded retention and source-deletion cleanup covered by regression tests; device verification pending)
- [~] Improve response quality (shared compact system instruction now applies consistently after model load and conversation reset; assistant prompts prioritise direct, natural, specific answers, cross-chat evidence, confirmed-vs-observed distinctions and a single requested draft in the normal assistant conversation; test-only verification pending)
- [ ] Benchmark Qwen3-0.6B against Gemma 3 1B 4-bit (published LiteRT-LM bundle about 557 MB) on both target devices for answer quality, peak RAM, load time, latency and sustained stability; bundle size is not a RAM measurement and no model switch is approved until both phones pass (see `docs/LOCAL_MODEL_EVALUATION.md`)
- [~] The approved-message writing-style profile is supplied to Local AI context prompts; realistic model-quality evaluation pending
- [~] Use relationship context appropriately (assistant receives saved People memories and explicitly confirmed relationship-map links; no unconfirmed relationship is asserted)
- [~] Clear no-model, loading and runtime-error states exist; generative fallback without a loaded local model is intentionally not claimed
- [~] Prompt/parser regression tests cover bounded and multilingual contexts; realistic target-model evaluation pending model/device validation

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
- [~] Settings supports importing, replacing, loading, unloading and removing user-selected LiteRT-LM and GGUF models; native/provider/device validation remains pending
- [~] LiteRT-LM and GGUF providers are implemented in source; GGUF native compilation, real-model load/generate/cancel/unload and provider-switch validation remain release gates
- [D] Model conversion is excluded; PhoenixOS accepts supported user-selected .litertlm and .gguf files and rejects unsupported formats
- [~] LiteRT-LM and GGUF format/device/storage preflight checks exist; per-model quality/performance profiles await target-device measurements
- [~] Runtime failures are surfaced without cloud fallback or fabricated responses; model retry/quality acceptance remains pending device testing

### Media context
- [x] Bounded media descriptions and metadata context foundation
- [~] On-device image, document, video and optional audio transcription processors are integrated with bounded excerpts; target-device quality/performance checks pending
- [x] Media context uses bounded extracted text/descriptions and references; original media files are not embedded wholesale into assistant prompts
- [ ] Test media processing and memory use on target phone

## 6. Messaging platform integrations

### Telegram
- [~] Telegram policy investigation: contacts-only import is implemented. Telegram Desktop can export cloud chat history as JSON/HTML, but that technical export route does not grant rights to import or process it. Message-history archive/search and AI/ML use remain separately gated pending review of Telegram's content-licensing terms and the explicit, informed, affirmative and continuing consent exception for every relevant participant in the specific chat/context.
- [~] Direct Telegram account connection is not implemented. A user's own export is not sufficient consent for other participants; any future route requires a compliant, participant-consented design.
- [~] Telegram message history, live updates, attachments and sending are not implemented; any future message-history route remains subject to the specific participant-consent gate.

### WhatsApp
- [~] Reconcile incremental WhatsApp re-imports: preserve the archive's actual message time range, deduplicate messages across changed exports, and replace stale per-message media filename pointers when a later export changes attachment names (regression tests added; test-only verification passed; device verification pending)

- [x] Export TXT parsing foundation
- [x] Snapshot import
- [x] Duplicate-safe import foundation
- [x] Participant identification
- [x] ZIP media matching foundation
- [~] WhatsApp re-import deduplication, time-range reconciliation and stale attachment-pointer replacement are implemented; large-export verification pending
- [~] Conversation matching uses participant and content overlap rather than relying only on filenames; edge-case validation pending
- [D] Direct WhatsApp account sync excluded; user-selected export import is the supported path
- [~] ZIP media matching, image analysis, document text extraction, video descriptions and optional local audio transcription are implemented; device acceptance pending
- [~] Duplicate-safe import paths and regression coverage exist; large real-export verification pending
- [x] Clearly distinguish imported export history from live account sync (no live sync is claimed)

### Google Messages / Android Messages
- [D] Direct SMS-provider access is excluded so Google Messages can remain the default; user-selected SMS Backup & Restore XML snapshot import remains supported
- [~] Investigate supported history access (user-selected SMS Backup & Restore XML snapshot import added; no direct Google Messages access, default SMS role, MMS or RCS)
- [D] Live SMS/RCS updates excluded; Android XML snapshot import only
- [x] Respect Android SMS/RCS restrictions; no SMS role or SMS/RCS permissions are requested
- [x] Do not claim unsupported RCS access or sending (SMS export UI explicitly excludes MMS/RCS, live updates and sending)

### Other platforms
- [~] Import Instagram and Messenger text from user-selected Meta messages JSON exports (PR #112 adds per-thread import; PR #113 adds multi-file selection with per-file failure isolation; device test-only verification passed; device verification pending)
- [D] Instagram account/API connection excluded; user-selected Meta export import is the supported path
- [D] Discord integration dropped by product direction
- [x] Capability-based connector registry and explicit status/limitations UI are implemented
- [x] Connector capability UI distinguishes export history, live updates, attachments and sending; unsupported capabilities are not presented as available
- [x] Connector status UI distinguishes implemented export import from unavailable live account capabilities

## 7. Privacy, security and data control

### Core privacy
- [x] Local-only architecture foundation
- [x] SQLCipher encrypted database foundation
- [x] Android Keystore-backed key storage
- [x] Explicit import flow
- [x] Import provenance foundation
- [x] Temporary media safeguards
- [~] Android Keystore-backed database key lifecycle fails closed on missing/corrupt keys; full-wipe key destruction and isolated instrumentation coverage added; run `50090972295` passed unit tests and instrumentation-source compilation; emulator execution pending
- [~] Settings full conversation-data wipe uses Android device-credential re-authentication plus an exact ERASE confirmation; it removes the encrypted Room database, SQLite sidecars, wrapped key/Keystore alias and PhoenixOS-owned temporary media while preserving installed AI/speech models, original export files and appearance preferences. Key destruction is blocked while any database file remains; unit/instrumentation coverage is added, with emulator/device execution pending. The older custom-password/model-removal helper remains dormant and is not exposed in the UI.
- [x] Sources are imported only through user-selected file pickers with explicit import confirmation; source-level revocation is supported
- [~] Per-source revocation (PR #117 adds transactional deletion with shared-message retention, message-derived evidence cleanup, sender projection refresh and explicit confirmation; PR #118 adds a pre-confirmation unique/shared-message impact preview with atomic recheck; test-only run `49815098420` passed; device test-only verification passed; device verification pending)
- [~] Per-conversation deletion (implementation added in PR #102; latest test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Per-conversation assistant transcript reset added without deleting imported messages or source provenance; CI verification pending
- [D] Separate in-app lock is not part of the agreed first-release scope; rely on Android device security and encrypted local storage
- [~] No cloud logging/reporting SDK is declared; final source-level log audit remains pending
- [x] Android backup disabled; backup/restore remains suspended indefinitely
- [~] Bounded parsers, ZIP path/size checks and explicit malformed-input errors exist; full adversarial corpus audit pending
- [~] Import size/count bounds, IO dispatching and resumable bounded memory indexing exist; target-device stress test pending
- [~] Staged model replacement, idempotent archive insertion and per-batch indexing checkpoints exist; crash-injection verification pending
- [~] Versioned Room migrations and migration regression tests exist; latest emulator execution pending
- [x] No analytics SDK or analytics permission is declared in the app module
- [x] No Internet permission or cloud-AI client is declared; model inference remains on-device
- [x] No Internet permission or remote conversation storage client is declared
- [~] Scoped temporary cache maintenance (Settings reports PhoenixOS-owned temporary processing cache and can clean stale files; imported data, models and encrypted database are excluded)
- [x] No advertising SDK or ad permission is declared
- [x] No third-party crash-reporting SDK is declared
- [x] App manifest requests no network or messaging permissions; cleartext traffic is disabled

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
- [~] Exclusive maintenance gate, controlled Room close/reopen hook and lifecycle instrumentation coverage exist; latest emulator execution pending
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
- [~] Regression suite passed on latest head in test-only run `50090972295`; no APK task or artifact upload
- [~] Migration, deletion, key lifecycle (including full-wipe key destruction) and assistant-session instrumentation tests compile in test-only run `50090972295`; emulator execution pending
- [~] Reliable emulator instrumentation execution (PR #22; replaces the failing UTP install path with explicit ADB installs; latest validation pending)
- [~] Parser, import, ZIP matching and media regression tests exist; unit tests passed on latest head in run `50090972295`
- [~] Runtime, prompt, memory and model-import regression tests exist; device inference and quality evaluation pending
- [~] Encrypted-key, database maintenance, source deletion, self-identity profile/AI exclusion and full-wipe coverage added; unit tests passed and instrumentation sources compiled in run `50090972295`; emulator/device execution pending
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
- [~] Standalone ARM64 APK release gate checks ZIP integrity, signature, package ID, SDK levels, versionCode 2 / versionName 0.2.0, native ABI and ZIP alignment; shell syntax passed in run `50090972295`; actual APK verification pending
- [ ] Final release validation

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

## Working rules

1. This file is the master checklist; progress summaries must preserve all eight sections and their subheadings.
2. Keep the checklist broad. Do not replace it with a short summary checklist.
3. Update statuses only from repository evidence and completed verification.
4. Record important newly discovered work in the appropriate section instead of silently dropping it.
5. Keep PRs isolated and validate each PR's latest head SHA. A superseded or cancelled workflow does not count as a pass.
6. Do not merge PRs or push directly to `main` without explicit user authorization.
7. Preserve the approved phoenix artwork and privacy-first, on-device product direction.

## Implementation history (condensed)

- The earlier PR-by-PR implementation log was removed from this checklist on 2026-12-24 because it duplicated the current feature inventory and contained stale queued/in-progress CI statuses. Full source history remains available in the GitHub pull requests and Actions records.
- PR #157 is the historical baseline integration into `main`; PR #247 is the current consolidated candidate. Do not use old PR CI results as proof for the current candidate.
- PRs #224–#225 contain the recent model lifecycle and shared inference-memory work. Their current integrated behaviour still requires current-head tests and physical-device profiling.
- Preserve branch history and review records. Do not delete or close superseded PRs until the consolidated candidate is green and the relationship-intelligence changes have been confirmed present.

## Consolidated cleanup cycle — 24 Dec 2026

- [~] Remove unreachable onboarding/setup, manual context-selection and Explore UI from the Local AI home; keep the multi-turn chat as the primary surface. Source cleanup is committed; current-head emulator verification pending.
- [~] Retire the reply-suggestion UI, parser, formatter, three-option prompt builder and deterministic offline fallback implementation; all associated source/test files are removed, current-head unit/emulator verification pending.
- [~] Simplify chat context scope after removing manual selectors; default context uses all imported conversations and retains programmatic person-profile handoff.
- [~] Correct the JUnit 4 return type of the durable analysis queue instrumentation test; current-head emulator verification pending.
- [ ] Full test-only CI pass on the current integration head.
- [ ] Real install, upgrade, import, model-load, generation, cancellation and memory checks on both target phones.
- [ ] Final separate model-package validation and release review. APK generation remains gated.

