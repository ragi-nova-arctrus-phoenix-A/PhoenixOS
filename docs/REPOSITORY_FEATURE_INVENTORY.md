# PhoenixOS Repository Feature Inventory

Last reviewed: 2026-12-28
Scope: inventory of code and design documents currently present in the repository. This is a reusable source map, not the private master roadmap and not a claim that every feature has passed device verification.

Status meanings:
- **Present:** implementation/source is in the repository.
- **Partial:** a foundation exists, but an important capability, integration, or acceptance test is still missing.
- **Blocked / excluded:** intentionally unavailable or not authorised for the current product.

When resuming work, inspect the source path and tests listed here before creating a replacement implementation. Prefer extending an existing component and its tests.

## 1. App shell, navigation and visual system

The agreed Aurora Dark × Glassmorphism direction and approved secondary-screen plan are tracked in [UI Design Direction](UI_DESIGN_DIRECTION.md). A lightweight Compose-native Aurora surface primitive is implemented and used by secondary section headers; it deliberately avoids blur and continuous animation. External candidates and adoption decisions are tracked in [Third-party GitHub Audit](THIRD_PARTY_GITHUB_AUDIT.md).

| Capability | Status | Main source |
| --- | --- | --- |
| Kotlin Android application with Jetpack Compose | Present | `app/src/main/java/app/socialos/MainActivity.kt` |
| ChatGPT-style side drawer with Local AI, Chat, People, Relationship Map, Communication Profile and Settings destinations | Present | `MainActivity.kt` |
| Aurora Dark / violet-cyan-plum theme, light/dark/follow-device appearance choice, rounded translucent surfaces and animated destination transitions | Present; device polish pending | `MainActivity.kt`, `PhoenixSectionHeader.kt` |
| PhoenixOS launcher, splash and brand artwork | Partial; exact user-supplied purple icon artwork still needs to be recovered/re-uploaded, then verified as an installed adaptive icon | `app/src/main/res/`, `docs/BRANDING.md` |
| Compact Local AI landing/chat experience | Chat panel is visible in source and has a dedicated instrumentation visibility test; real-device verification remains pending | `LocalAiHomeScreen.kt`, `LocalAiChatVisibilityTest.kt` |
| Chat-first home with low-friction setup | Present in source; the home is a multi-turn chat without a setup hero, manual context selectors or reply-suggestion panel. Chat import is in Chat; model import is in Settings. Automatic organisation and background analysis remain the intended default. Current-head emulator/device verification pending | `LocalAiHomeScreen.kt`, `MainActivity.kt`, `docs/AUTONOMOUS_INTELLIGENCE_OPERATING_MODEL.md` |
| Animated card expansion, status changes and destination transitions | Present in several screens; full accessibility/motion review pending | Compose screen files |

## 2. Local AI, model runtime and chat

Memory ownership and device acceptance requirements are documented in [Memory Lifecycle and Stability](MEMORY_LIFECYCLE_AND_STABILITY.md). Do not interpret the presence of cleanup code as proof of zero leaks; repeated device profiling remains a release gate.

| Capability | Status | Main source |
| --- | --- | --- |
| Shared runtime adapter/provider abstraction | Present | `intelligence/LocalModelProviderRegistry.kt` |
| LiteRT-LM runtime using CPU backend, pre-load memory preflight, shared post-load inference reserve, guarded model identity, shutdown cancellation and cleanup | Present; repeated device lifecycle profiling pending | `intelligence/LocalModelRuntime.kt` |
| LiteRT-LM and GGUF user-selected model import into separate app-private model slots | Present in the current branch; import and device regression tests pending | `intelligence/LocalModelStore.kt` |
| LiteRT-LM format validation (`.litertlm`) | Present | `intelligence/LocalModelProviderRegistry.kt`, `LocalModelStore.kt` |
| GGUF header validation and provider routing | Present; native architecture/quantisation validation occurs during load | `GgufFileHeaderValidator.kt`, `LocalModelProviderRegistry.kt` |
| GGUF runtime / native llama.cpp integration | Partial prototype wired through JNI and provider router; pinned ARM64 native build passed CI; shared post-load memory reserve and shutdown cancellation are implemented; Kotlin/unit/instrumentation and device acceptance remain pending | `intelligence/GgufNativeRuntime.kt`, `app/src/main/cpp/`, `third_party/llama.cpp`, `docs/LOCAL_LLM_RUNTIME_ARCHITECTURE_REVIEW.md` |
| Safetensors | Recognised and rejected with an explanation; no runtime | `LocalModelProviderRegistry.kt`, `LocalModelStore.kt` |
| Multi-turn Local AI chat UI and persisted local chat sessions | Present in source; primary chat no longer includes reply-suggestion UI. Visibility test now scrolls to the first-run prompt and checks the absence of reply suggestions; current-head emulator/device verification pending | `LocalAiHomeScreen.kt`, `data/ArchiveEntities.kt`, `data/ArchiveDao.kt`, `LocalAiChatVisibilityTest.kt` |
| Chat context retrieval across selected/all conversations and explicitly linked people | Present | `LocalAiHomeScreen.kt`, `intelligence/LocalMemoryEngine.kt`, `intelligence/LocalContextEngine.kt` |
| Recent turns, context-window fallback, response formatting and bounded generation | Present; quality/device testing pending | `LocalAiHomeScreen.kt`, `LocalModelPromptBuilder.kt`, `LocalModelRuntime.kt` |
| English default with Hindi/Hinglish understanding and explicit Hinglish requests | Present in assistant prompt policy; normal chat drafts a single message only when explicitly requested | `intelligence/LocalModelPromptBuilder.kt`, `docs/LOCAL_AI_REPLY_LANGUAGE.md` |
| Local model switching in Settings | Partial dual-engine selector and independent per-format model slots are now in the branch; native compilation and model-switch tests pending | `LocalAiHomeScreen.kt`, `LocalModelStore.kt`, `LocalModelProviderRegistry.kt` |
| Model downloads or cloud inference | Blocked / excluded by product privacy rules | `docs/STRICT_LOCAL_ONLY_ARCHITECTURE.md` |

## 3. Conversation archive and import sources

| Source / capability | Status | Main source |
| --- | --- | --- |
| WhatsApp plain-text export import, cumulative archive, self-identity matching and deduplication | Present; real-export/device regression testing remains important | `connectors/whatsapp/`, `MainActivity.kt` |
| WhatsApp companion ZIP matching for media | Partial; user-selected ZIP and bounded matching are supported | `media/WhatsAppMediaZipImport.kt`, `media/WhatsAppMediaZipReader.kt` |
| Meta / Instagram / Facebook Messenger thread JSON import | Present as user-selected export snapshots | `connectors/meta/`, `MetaMessageImportCard.kt` |
| Full Meta export ZIP scanning for inbox thread JSON | Present with bounded extraction | `connectors/meta/MetaExportZipReader.kt` |
| Android SMS Backup & Restore XML import | Present as a local snapshot; no SMS permissions/default-handler change | `connectors/androidsms/AndroidSmsBackupParser.kt`, `AndroidSmsBackupImportCard.kt` |
| Screenshot chat OCR and review | Present for Latin and optional Devanagari OCR; sender-side edits and one-to-one/group confirmation are user-controlled | `intelligence/ScreenshotChatParser.kt`, `ScreenshotPageProcessor.kt`, `MainActivity.kt` |
| vCard address-book import | Present; document-picker based, no broad Contacts permission | `connectors/vcard/VCardParser.kt`, `VCardImportCard.kt` |
| Telegram contacts-only JSON import | Present for names and phone numbers only | `connectors/telegram/TelegramContactsParser.kt`, `TelegramContactsImportCard.kt` |
| Telegram message history, live sync, attachments or sending | Not implemented; any future archive/AI use remains subject to the narrow participant-consent gate in the published terms | `docs/TELEGRAM_INTEGRATION_FEASIBILITY.md` |
| Conversation archive browse/search/filter and source provenance | Present; paginated history and source records are in place | `ConversationArchiveCard.kt`, `data/ArchiveDao.kt` |
| Conversation/source deletion with derived-evidence cleanup and confirmation | Present in source; instrumentation/device acceptance must be maintained | `ConversationArchiveCard.kt`, `data/ArchiveDao.kt` |
| Live WhatsApp/Meta sync, account login, private app database scraping | Excluded | `README.md`, `docs/STRICT_LOCAL_ONLY_ARCHITECTURE.md` |

## 4. People, identities and relationships

| Capability | Status | Main source |
| --- | --- | --- |
| People profiles and explicit sender-label-to-person links | Present | `ContactsManagerCard.kt`, `data/ArchiveDao.kt` |
| Automatic provisional People cards for usable imported senders; unique exact phone/email identifiers auto-link to one saved person; name-only or conflicting matches remain separate and ask one plain-language confirmation | Present in integration candidate; unit coverage added; build/device verification pending; no fuzzy auto-merge | `intelligence/ParticipantIdentityOrganizer.kt`, `intelligence/ParticipantIdentityGrouping.kt`, `ContactsManagerCard.kt`, `data/ArchiveDao.kt` |
| People Intelligence observations with provenance, evidence, confidence and timestamps | Present; deterministic full-history analysis is now scheduled by a persistent encrypted-Room queue after imports and on startup, processes one person per pass in bounded 250-message pages, and preserves user-correction/evidence policies; local-model extraction uses a durable per-person message-ID cursor and sequential batches of at most eight incoming messages; each successful batch persists evidence before advancing, with retry/backoff and fair rotation. Build, migration and device acceptance pending | `intelligence/LocalPersonInsightAnalyzer.kt`, `ContactsManagerCard.kt`, `data/ArchiveDao.kt`, `data/PersonInsightHistorySnapshot.kt` |
| Distinguish user-confirmed corrections, observed patterns and unverified hypotheses | Present | `data/PersonInsightReviewPolicy.kt`, `intelligence/PersonInsightUpdatePolicy.kt` |
| Review, accept, correct, dismiss and restore insight history | Present in source; regression tests exist | `ContactsManagerCard.kt`, `data/PersonInsightHistorySnapshot.kt` |
| Recurring topics, communication patterns and source-backed message signals | Present; signals are evidence/retrieval hints, not proof of intent | `intelligence/CommunicationPatternAnalyzer.kt`, `CommunicationTextSignals.kt` |
| Evidence-backed relationship suggestions, source-message previews and explicit confirm/dismiss review | Restored in the integration candidate; isolated background inference is LiteRT-LM-only for now; Room migration and emulator verification pending | `intelligence/RelationshipSuggestionAnalysis.kt`, `data/ArchiveDao.kt`, `RelationshipMapCard.kt`, `data/RelationshipSuggestionPolicy.kt` |
| Confirmed relationships between saved people | Present; user-controlled; only confirmed links appear as map facts | `RelationshipMapCard.kt`, `data/RelationshipSuggestionPolicy.kt` |
| Relationship map with honeycomb layout, search, filters, zoom, paging and confirmed-neighbour detail | Present; touch, accessibility and device visual acceptance remain | `RelationshipMapCard.kt` |
| People/profile navigation handoffs from map and Local AI | Present | `MainActivity.kt`, `ContactsManagerCard.kt`, `RelationshipMapCard.kt` |
| Full-history profile message timeline, search, direction/platform filters and pagination | Present in source; device performance verification remains | `ContactsManagerCard.kt`, `data/MessageDao.kt` |
| Writing-style deviation / possible account-author change review | Present as a cautious comparison aid; it does not identify an author | `intelligence/WritingStyleDeviationAnalyzer.kt`, `WritingStyleIdentityCheck` docs |

## 5. Local memory and conversation intelligence

The current architecture audit and staged Hermes/Letta/Graphiti/Mem0/LangGraph/OpenClaw/OpenHands adoption plan are recorded in [Agent Architecture Adoption Plan](AGENT_ARCHITECTURE_ADOPTION_PLAN.md). The repository already has encrypted source provenance, full-history lexical/event indexing, evidence-linked People insights, review history, durable import/analysis queues and bounded rolling model analysis. It does not yet have a general temporal fact ledger, durable cross-page semantic synthesis, hybrid semantic retrieval, a typed agent capability registry, a general planner, declarative skills/procedures, specialist delegation, a general scheduled-task layer or session-lineage-aware context compression. The six-memory prompt carry-forward and 24-message rolling window are continuity improvements, not full-archive semantic synthesis. Implement these capabilities incrementally on top of the existing Room/DAO/queue architecture; do not import remote/server agent frameworks wholesale.

| Capability | Status | Main source |
| --- | --- | --- |
| Cross-page semantic synthesis | Missing; PR #249 adds stable-identity reconciliation across a bounded persisted fact set, but does not yet create durable multi-page summaries or retrieve all relevant prior facts into each inference | `intelligence/PersonInsightAnalysisWorkQueue.kt`, `LongitudinalPersonInsightPolicy.kt` |
| Temporal fact/event ledger with valid-time, recorded-time, supersession and contradiction groups | Missing; insight timestamps alone are not a historical fact model | `data/ArchiveEntities.kt`, planned Room migration |
| Hybrid retrieval (lexical + temporal + entity + semantic) | Partial; lexical/event-signal retrieval exists; temporal ranking is not yet present and embeddings remain deferred pending on-device benchmarks | `intelligence/LocalMemoryEngine.kt`, `LocalContextEngine.kt` |
| General local agent loop and typed capability registry | Missing; existing model chat and bounded queues are not a planner or tool-dispatch system | Planned `LocalAgentOrchestrator` |
| Versioned declarative skills / procedures | Missing; no user-facing app-owned procedure store or revision workflow identified | Planned procedure layer |
| Specialist delegation | Missing; future work should use short-lived task-scoped roles, not resident independent agents or parallel large models | Planned task orchestrator |
| General scheduled agent tasks | Partial; import-triggered durable queues exist, but no general task scheduler or user-visible scheduled procedure engine | Existing Room work queues; planned scheduler |
| Session lineage and evidence-preserving context compression | Partial; chat turns persist and context is bounded, but no durable summary lineage/checkpoint compaction layer was identified | `data/ArchiveEntities.kt`, `intelligence/LocalContextEngine.kt` |

The product requirement for autonomous grouping, analysis, reconciliation and publishing is documented in [Autonomous Intelligence Operating Model](AUTONOMOUS_INTELLIGENCE_OPERATING_MODEL.md). This is a target architecture, not a claim that the complete pipeline is implemented. WhatsApp, Meta (Instagram/Messenger), SMS-backup and screenshot chat imports now trigger resumable lexical/evidence indexing. Contacts-only imports do not create conversation messages. Both deterministic People analysis and a separate durable model-backed People-analysis queue are implemented in source. Both cover full linked histories through resumable bounded pages, with retry/backoff and cursor safeguards; the model queue processes sequential batches of at most eight messages, reconciles up to 256 eligible people at a time, preserves queue position on duplicate enqueue and rotates fairly between people. It yields to active chat and runs only with an already-loaded compatible model. Background drains continue without a model for archive indexing and deterministic People analysis; semantic extraction waits for a compatible loaded model. The 2026-12-22 emulator run executed 28 tests (24 passed, 4 failed); corrections are in progress, so the current candidate is not yet green or release-verified. Semantic long-term memory, contradiction-aware event management and richer event understanding remain in progress.

| Capability | Status | Main source |
| --- | --- | --- |
| Resumable full-history keyword indexing in bounded batches | Present; WhatsApp, Meta, SMS-backup and screenshot chat imports enqueue durable content-free Room work records; bounded idle drains continue on the Local AI home and non-chat screens until queues are caught up; interrupted/failed items remain queued for retry | `intelligence/ConversationMemoryIndexer.kt`, `MainActivity.kt`, `MetaMessageImportCard.kt`, `AndroidSmsBackupImportCard.kt` |
| Evidence pointers back to encrypted source messages | Present | `data/ArchiveEntities.kt`, `data/ArchiveDao.kt` |
| Candidate signals for plans, commitments, decisions, dates, preferences and milestones | Present as retrieval hints only | `ConversationMemoryIndexer.kt`, `CommunicationTextSignals.kt` |
| Query-time relevant message retrieval across selected/all chats | Present; bounded retrieval | `intelligence/LocalMemoryEngine.kt`, `LocalContextEngine.kt` |
| Explicitly linked People memory in AI prompts | Present; user setting can control inclusion | `PersonContextPreference.kt`, `LocalAiHomeScreen.kt` |
| Persistent semantic understanding, contradiction-aware event truth and automatic reliable relationship inference | Partial / future work; lexical markers must not be treated as verified facts | `docs/CONVERSATION_MEMORY.md`, `docs/LOCAL_MEMORY_ARCHITECTURE.md` |

## 6. Media intelligence

| Capability | Status | Main source |
| --- | --- | --- |
| Local image/GIF analysis and image labels | Present as bounded local processing; GIF frame bitmap cleanup now covers ML Kit setup failure | `media/LocalMediaImageAnalyzer.kt` |
| Local video frame analysis | Present as bounded local processing; decoded-frame cleanup now covers scaling failure | `media/LocalMediaVideoAnalyzer.kt` |
| Local document text extraction | Present for supported document formats | `media/LocalDocumentTextExtractor.kt` |
| Optional offline audio transcription with user-imported Whisper Tiny model | Present as optional path; not enabled by default | `media/LocalAudioTranscriptionAnalyzer.kt`, `media/LocalSpeechModelManager.kt`, `media/SherpaOnnxWhisperTinyRecognizer.kt` |
| Temporary media staging and cleanup | Present; source media is not permanently archived | `media/TemporaryMediaProcessor.kt`, `media/TemporaryMediaCacheCleanup.kt` |
| Reliable automatic media association for every platform/export type | Partial; only explicit source-message associations are trusted | `docs/MEDIA_INTELLIGENCE.md` |

## 7. Privacy, storage and security

| Capability | Status | Main source |
| --- | --- | --- |
| SQLCipher-encrypted Room archive | Present | `security/LocalDatabase.kt` |
| Android Keystore-wrapped database key | Present | `security/DatabaseKeyStore.kt` |
| Scoped database access and maintenance gates | Present | `security/DatabaseAccessScope.kt`, `DatabaseMaintenanceGate.kt` |
| Device-credential-protected conversation-data wipe | Settings flow added with typed ERASE + Android screen-lock confirmation; removes encrypted archive, SQLite sidecars, wrapped key and owned temporary media while preserving AI/speech models and appearance preferences; emulator/device verification pending | `DatabaseWipeCard.kt`, `security/LocalDataWipe.kt`, `security/DatabaseKeyStore.kt`, `media/TemporaryMediaCacheCleanup.kt` |
| Legacy all-app-data cleanup helper | Dormant and not exposed in Settings; it also removes imported models and app preferences, so it is not the active conversation-data wipe | `security/LocalDataWiper.kt`, `security/WipePassword.kt` |
| Stale PhoenixOS temporary-cache cleanup | Present; does not target imported archive or models | `StorageMaintenanceCard.kt`, `media/TemporaryMediaCacheCleanup.kt` |
| No INTERNET permission, cleartext traffic disabled, Android backup disabled | Present in manifest | `app/src/main/AndroidManifest.xml` |
| No message content in logs | Present as a product invariant; the GGUF JNI bridge removes prompt/message/token logging and compiles native logs at error-only threshold | `app/src/main/cpp/phoenix_llama.cpp`, `app/src/main/cpp/CMakeLists.txt`, `docs/STRICT_LOCAL_ONLY_ARCHITECTURE.md` |
| Backup/restore | Deferred indefinitely by explicit product direction; do not resume without approval | `README.md`, `docs/UPDATE_AND_DATA_SAFETY.md` |
| App lock | Not part of the current active implementation scope | Master checklist / security roadmap |

## 8. Tests and validation assets

The repository has unit tests for connector parsing, self-identity matching, import deduplication, conversation memory, model/provider policies, assistant prompt construction, response language, People insights, relationship map rules, media staging/transcription helpers, database access gates, owned-cache deletion and wipe confirmation. Instrumentation tests cover selected Room query, migration, deletion and Keystore lifecycle behaviours, including refusal to destroy the database key while any database file or SQLite sidecar remains.

Useful validation documents/scripts:
- `docs/ARM64_DEVICE_VALIDATION.md`
- `docs/APK_DEVICE_TEST_PLAN.md` (if present on the selected branch)
- `docs/STRICT_LOCAL_ONLY_ARCHITECTURE.md`
- `docs/DATABASE_ACCESS_AND_STARTUP_AUDIT.md`
- `docs/UPDATE_AND_DATA_SAFETY.md`
- `scripts/verify-apk.sh`
- `scripts/verify-gguf-runtime-source.sh` (JNI export, prompt-log, CPU-only, INTERNET-permission and license-asset checks)
- `.github/workflows/test-only.yml`

Test source presence is not proof that tests passed on the current branch. Always inspect the latest test-only run and perform real-device checks before release.

## 9. Known gaps to check before claiming release readiness

1. The Local AI chat UI was accidentally inside a constant `if (false)` guard. The current feature branch moves the chat outside that guard and adds a visible Stop control; it still needs compilation, APK installation and device verification.
2. GGUF now has a native llama.cpp prototype, a provider entry and an independent import slot. The pinned ARM64 native target compiled in CI; release readiness still requires full Kotlin/unit/instrumentation validation and real-device load, generate, cancel, unload and provider-switch tests.
3. Provider-aware model selection and independent model files are now wired in. Verify that only one heavy model is resident and that every provider switch unloads the prior engine before loading the next.
4. The llama.cpp adapter now removes prompt/message/token logging, uses bounded context/batch and separate load/inference memory gates, and signals native cancellation between batches/tokens. Prove these behaviours in native and physical-device tests.
5. The smaller 4 GB Poco C75 is the release gate for model loading, generation, memory pressure, switching and app stability; the Lava Blaze 5G is the second device gate.
6. The lexical conversation index is not a semantic truth engine. Keep provenance and uncertainty visible; do not silently promote hypotheses to confirmed relationships.
7. No final APK/device acceptance is implied by this inventory. The one-time APK build remains a separate release gate; routine APK artifacts and unnecessary CI runs remain disabled.

## 10. Resume-work rule

Before implementing a feature:
1. Search this inventory for the closest existing component.
2. Read its source and associated tests.
3. Extend the existing implementation instead of creating a duplicate.
4. Update this inventory when a feature is added, removed, or changes status.
5. Keep this file as a public-safe source map only; do not copy private roadmap details or approval notes into it. The legacy repository checklist is a separate file and its public visibility/history needs a separate decision before release.


## 11. Relationship Explorer reference review — 2026-12-29

Reviewed the Star Rail Ties focal-character page as an interaction/information-architecture reference. Existing source already has a honeycomb-style map, Map/List mode, confirmed-only links, pending relationship suggestions and evidence previews. The current map is not yet a directional conversation explorer: it displays a bounded network of confirmed relationship links and does not yet provide incoming/outgoing mention dossiers around a selected focal person.

Target design and implementation gates are documented in `docs/RELATIONSHIP_EXPLORER_REFERENCE_ANALYSIS.md`. Extend `RelationshipMapCard.kt`, existing People profile components, archive entities and DAO. Keep directional interaction evidence separate from confirmed relationship links and pending AI hypotheses. Audit the actual archive fields before implementing mention indexing; do not infer direction or relationships from group membership/co-occurrence. No new graph library or remote data source is approved.

- **2026-12-29 focal-node improvement:** the existing honeycomb now places the selected person at the centre and arranges the other visible people around them; when no person is selected, the first visible person anchors the layout. The existing node cap and paging remain bounded. Regression coverage was added for stable focal ordering. Directional mention evidence and the separate conversation-activity lens remain unimplemented pending a dedicated provenance-backed index.
