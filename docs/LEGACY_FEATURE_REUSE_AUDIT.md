# Existing feature and helper reuse audit

Audit target: the Cycle 21 branch based on the Cycle 20 reply-drafting branch. This is a source-level audit, not a build or device-verification report.

## Existing systems confirmed in active use

| Existing helper/system | Current integration |
|---|---|
| `LocalMemoryEngine.retrieveRelevantMessages` | Used by Local AI briefings, all-chat analysis, person context preparation and each follow-up question. It queries the persisted lexical/event indexes and returns source messages rather than treating index terms as facts. |
| `LocalContextEngine.build` | Used to combine recent continuity with older focus-matched evidence under message and character budgets. |
| `ConversationMemoryIndexer` and `ConversationMemoryWorkQueue` | Index imported conversations in bounded batches and resume durable queued work. |
| `PersonInsightAnalysisWorkQueue` and `PersonModelInsightAnalysisQueue` | Keep deterministic and model-backed People analysis separate and retryable. |
| `CommunicationPatternAnalyzer` | Used in the People profile to accumulate communication patterns over paginated history. |
| `CommunicationStyleAnalyzer`, `WritingStyleDeviationAnalyzer`, and `WritingStyleProfileSnapshotStore` | Used for the trusted communication-style profile and reviewable writing-style deviation checks. |
| `ContextPreviewWindow` | The compact preview/filter helper remains available; the current Local AI screen also has equivalent in-place preview filtering. |
| `LocalAssistantInstruction` and `LocalAssistantResponseFormatter` | Used by the runtime/prompt path for instruction policy and response cleanup. |
| `LocalSpeechModelManager`, `WhisperTinyModelPack`, and sherpa-onnx recognizer | Existing offline transcription import and runtime path. |
| `TemporaryMediaCacheCleanup` and media processors | Existing local media handling and temporary-cache cleanup path. |

## Disconnected reply-drafting path found and restored

The source still contained a complete reply-drafting pipeline, but the Local AI screen no longer invoked it:

- `LocalModelPromptBuilder.buildReplyPrompt` — grounded three-style model prompt.
- `LocalReplyParser.parse` — strict NATURAL / FRIENDLY / THOUGHTFUL output validation.
- `OfflineReplyDraftEngine.create` — legacy rules-based fallback retained in source and tests, but deliberately disabled and not invoked by the app UI.
- `ReplyDraftCopyFormatter.format` — clipboard formatting.
- Existing parser and offline-engine unit tests.

Cycle 20 reconnects the model-backed functions through `ReplySuggestionsCard` in the Local AI screen. It uses the prepared local context, selected output language, analysed media notes, People memories and approved writing-style profile. The card remains visible in the APK, but its action is disabled until a compatible local model is loaded. No quick offline templates are generated or offered. If conversation/media/People context, approved writing-style profile or output language changes during generation, the in-flight job is cancelled, stale output is discarded, and the runtime conversation is reset. `OfflineReplyDraftEngine` remains in the source tree for possible future reconsideration, not as an active fallback. Copy is user initiated; there is no send action or external account access.

The now-unused reply-draft state left in `LocalAiHomeScreen` was removed after reconnecting the component.

## Deliberately not reintroduced

`ConversationContextBuilder` remains a platform-neutral legacy context-window utility. The current Local AI path uses `LocalContextEngine`, which adds focus retrieval, recent-turn reservation, Unicode-safe sanitisation, fair character allocation, topic hints and retrieval counters. Replacing the current path with the older utility would reduce functionality.

## Cycle 21 secondary-screen reuse

The approved Aurora surface is now reused across the People profile summary, Relationship Map, Conversation Archive, Communication Profile, model/appearance/speech/storage settings, and import cards. The existing People detail sections and review tools remain available behind explicit expansion rather than being deleted. The compact People overview has an explicit empty state when no evidence-backed highlights exist. Meta imports now reuse previously confirmed sender aliases across conversations on the same platform and fall back to the saved preferred identity only on a unique exact normalized participant-label match. Ambiguous duplicate-name matches are suppressed; an explicit sender selection takes priority. No fuzzy identity inference was added. Relationship Map's list alternative reuses the existing confirmed-link projection; it does not infer edges from group membership. Import screens reuse the existing parsers, identity confirmation, provenance and indexing paths rather than creating parallel pipelines.

## Remaining audit and validation work

- Review all import flows and startup lifecycle hooks for duplicate indexing or duplicate People analysis.
- Verify speech-model restore and recognizer unload across process recreation and database maintenance.
- Confirm every existing model-provider and memory-policy helper is exercised by tests.
- Run the accumulated unit, Room migration/instrumentation and Android build checks at the next planned validation checkpoint.
- Profile the real app on Lava Blaze 5G (6 GB) and Poco C75 (4 GB). No source audit can substitute for native heap, PSS, latency, thermal or UI-frame measurements.

No external data service, network permission, cloud inference, telemetry, auto-send path, new dependency, model download or backup/restore work was added by this change.
