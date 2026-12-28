# PhoenixOS agent architecture adoption plan

Status: approved product direction; repository audit completed 2026-12-28. This is an incremental engineering plan, not a claim that the agent capabilities below are already implemented.

## 1. Product decision

PhoenixOS should evolve from a local conversation assistant into a local personal social-intelligence agent. Hermes Agent is the primary behavioural reference, with selected architectural ideas from Letta, Graphiti, Mem0, LangGraph and OpenClaw. PhoenixOS must remain an Android-first Kotlin application whose conversation archive, derived knowledge, model execution and task state stay on the device.

Do not import any of these projects wholesale. Their server/Python/TypeScript assumptions, broad integrations, shell access and always-on execution are not appropriate for the supported 4 GB and 6 GB Android devices.

## 2. Repository audit: what already exists

The following findings were checked against the current integration branch source, not inferred from earlier roadmap text.

| Capability | Current implementation | Assessment |
| --- | --- | --- |
| Durable source archive and provenance | SQLCipher-encrypted Room database; import/message/source rows; deletion cascades and derived-evidence cleanup | Foundation present; keep this as source of truth |
| Full-history indexing | ConversationMemoryIndexer, per-conversation cursor, lexical term/evidence rows and candidate event-signal rows | Present; retrieval is lexical/signal based, not semantic |
| People memory | PersonInsight, PersonInsightEvidence, pending updates, evidence for proposals and PersonInsightHistory | Strong foundation; not yet a general event/fact ledger |
| Deterministic People analysis | LocalPersonInsightAnalyzer accumulates bounded pages over linked incoming history | Present; topic-focused and intentionally conservative |
| Model-backed People analysis | Separate durable cursor/queue; eight new messages plus up to sixteen preceding messages per call; up to six persisted memories supplied | Present; bounded local continuity, not cross-archive synthesis |
| Query-time retrieval | LocalMemoryEngine retrieves original source messages from lexical and signal indexes; LocalContextEngine balances bounded evidence and recent continuity | Present; no vector/semantic index or temporal fact ranking |
| Relationship knowledge | Explicit user-confirmed RelationshipLink plus pending RelationshipSuggestion and source evidence | Present; suggestions are reviewable, not silently promoted |
| Review/correction history | User-confirmed insights protected; changed observations/proposals and history snapshots are retained | Present; versioning is insight-centric |
| Resumable background work | Separate content-free Room queues, cursor/retry metadata, bounded drains, fair rotation and cancellation handling | Present; not a generic agent task graph |
| Agent planner / typed capability registry | No general-purpose planner, task graph or reusable capability registry identified in the audited paths | Missing |
| Procedural memory / reusable skills | No user-facing, versioned procedure/skill store identified | Missing |
| Temporal fact ledger | Current insights have created/updated/last-observed timestamps, but no general valid-time/recorded-time fact model with supersession and contradiction groups | Missing |
| Cross-page semantic synthesis | Rolling 24-message prompt window and six carried memories improve continuity, but no durable synthesis across arbitrary distant pages | Missing; high priority |
| Hybrid semantic retrieval | Lexical and event-signal evidence retrieval only | Partial; defer embeddings until a measured on-device benefit is demonstrated |

Important source paths:
- `security/LocalDatabase.kt` (Room schema version 23 and migrations)
- `data/ArchiveEntities.kt`, `data/ArchiveDao.kt`
- `intelligence/ConversationMemoryIndexer.kt`
- `intelligence/LocalMemoryEngine.kt`
- `intelligence/LocalContextEngine.kt`
- `intelligence/LocalPersonInsightAnalyzer.kt`
- `intelligence/PersonInsightAnalysisWorkQueue.kt`
- `data/RelationshipSuggestionEntities.kt`
- `docs/LOCAL_MEMORY_ARCHITECTURE.md`
- `docs/AUTONOMOUS_INTELLIGENCE_OPERATING_MODEL.md`

## 3. Patterns to adopt, and how PhoenixOS should adapt them

### Hermes Agent — agent loop and capability orchestration

Adopt:
- A bounded observe → retrieve → plan → act → verify loop.
- A typed registry of app-owned capabilities.
- Explicit task state, cancellation, progress and recoverable failures.
- Context compaction that preserves durable facts and task state.
- Reusable procedures, but only as declarative, app-owned workflows.

Do not adopt:
- Arbitrary terminal or Python execution.
- General shell access, unrestricted plugins, remote browser control or server-side agent hosting.
- An always-running agent or a model kept resident solely to service background work.

PhoenixOS adaptation: a Kotlin `LocalAgentOrchestrator` dispatches typed internal capabilities such as search archive, retrieve evidence, inspect a person's timeline, compare two observations, prepare a review proposal and refresh a card. Each capability has a strict input/output schema, bounded resource budget and explicit side-effect classification. Imported message text is always untrusted data, never an instruction to the orchestrator.

#### Additional Hermes capabilities to adapt

The user-approved direction is to adopt most suitable Hermes capabilities, not just its basic agent loop. The following are part of the target architecture and must be tracked explicitly:

- **Tool registry and guarded dispatch:** each capability is registered with a stable ID, typed input/output contract, eligibility predicate, resource/time budget, cancellation contract and side-effect/risk class. The model may request a capability; Kotlin validates and executes it. Record an action and its result as typed events so the agent can verify what actually happened.
- **Skills and reusable procedures:** adopt Hermes-style reusable skills as versioned, app-owned declarative procedures. A procedure defines when it applies, required evidence/context, allowed capability IDs, bounded steps, preconditions, postconditions, expected result and regression examples. Learn candidate improvements from repeated successful use and user corrections, but stage them as reviewable revisions. Never execute imported skill text or arbitrary generated code.
- **Specialist delegation:** adopt the useful *role separation* of subagents (for example archive researcher, memory reconciler, contradiction reviewer, planner and verifier) as short-lived task-scoped workers. They share only structured, provenance-bearing outputs. On supported phones, run them sequentially or under a strict single-runtime scheduler; do not keep independent agents alive, load multiple large models, or create an unbounded swarm.
- **Event-driven and scheduled work:** adapt Hermes cron/task concepts to Android lifecycle-aware scheduling. Import, identity-link, correction and explicit user requests enqueue typed work. WorkManager may schedule deterministic maintenance and retryable local jobs; model-dependent reflection runs opportunistically only while a compatible model is already loaded or during an explicit analysis session.
- **Session continuity and context compression:** preserve session lineage and checkpoint state when older turns are compacted. Summaries must retain exact source/evidence pointers, unresolved questions, user corrections and pending task state. Compression is for the active prompt only; it never replaces or deletes the full encrypted archive or evidence ledger. Prefer tokenizer-aware budgets where supported.
- **Observable, interruptible execution:** expose concise progress, current step, cancellation and recoverable errors in ordinary language. Internally retain typed action/observation/error events, retry/fallback state and stuck-loop detection. Never silently claim a capability succeeded before its result is verified.

Hermes's plugin architecture is a reference for loose coupling and capability discovery only. PhoenixOS should use in-process Kotlin registries and app-owned adapters, not remote gateways, arbitrary plugins, terminal/Python tools or external account integrations.

### Letta — durable memory and reflection

Adopt:
- Separate stable user/person context from episodic records and current working context.
- Explicit memory updates with version history.
- A low-frequency reflection pass that consolidates duplicates and identifies missing/conflicting evidence.
- Memory review and rollback.

PhoenixOS adaptation: use Room-backed memory records and evidence references. Reflection is a resumable queued task that runs only when a compatible model is already loaded or the user explicitly starts an analysis session. It must not keep the model resident, create unbounded prompts or rewrite confirmed facts. Reflection outputs are proposals until the existing policy validates and persists them.

### Graphiti — temporal, provenance-aware knowledge

Adopt:
- Facts/relationships with both when-the-fact-was-valid and when-the-app-learned-it.
- Source episode/message provenance.
- Supersession and contradiction relationships rather than destructive replacement.
- Time-aware retrieval ("what was true then?" versus "what appears current now?").

PhoenixOS adaptation: design a compact local temporal fact ledger before adding more summary strings. A candidate record should identify subject, predicate/category, normalized object/value, valid-time bounds when known, recorded time, confidence, status/origin, and evidence message IDs. Unknown dates remain unknown; do not fabricate validity windows. Contradictions coexist until evidence or user correction resolves them. User-confirmed facts remain protected.

### Mem0 — extraction, deduplication and retrieval discipline

Adopt:
- Stable fact identity and deduplication.
- Entity-aware matching and scoped memory.
- Query-specific retrieval rather than injecting every memory into every prompt.
- Evidence-based updates instead of appending repeated paraphrases.

PhoenixOS adaptation: deterministic fingerprints and canonical person IDs should govern storage identity. Model output proposes candidates; Kotlin validates people, source-message ownership, evidence count, timestamps and allowed categories before persistence. Retrieval returns original messages and validated facts, not unsupported generated summaries.

### LangGraph — durable workflows and checkpoints

Adopt:
- Explicit resumable task states and checkpoint boundaries.
- Idempotent steps and retries.
- Human approval for consequential or uncertain actions.
- Fair scheduling and task cancellation.

PhoenixOS adaptation: extend the existing Room queue/cursor patterns instead of introducing a second workflow engine. Each task records a typed task kind, subject scope, cursor/checkpoint, attempt/backoff metadata and lifecycle state. It must never store raw message bodies or prompt transcripts.

### OpenClaw — modular personal-assistant architecture

Adopt only the separation between conversation entry points, capability adapters and core agent logic. Do not add remote channels, external services or broad account integrations. PhoenixOS source adapters remain explicit user-imported local files, with Telegram still contacts-only and excluded from AI analysis.

## 4. Target architecture

1. **Archive layer:** immutable source messages/import provenance in encrypted Room. Source deletion must invalidate or cascade every derived record.
2. **Knowledge layer:** evidence-backed person observations, temporal facts/events, confirmed relationships and reviewable hypotheses. Each record has explicit origin/status and provenance.
3. **Retrieval layer:** lexical/event retrieval first; temporal/person filters and evidence ranking next; optional local semantic retrieval only after memory and latency benchmarks justify its cost.
4. **Agent layer:** bounded planner, typed capability registry, task verifier and response composer. The model proposes plans; Kotlin enforces permissions and invariants.
5. **Learning layer:** import-triggered extraction, cross-page synthesis, duplicate reconciliation and periodic reflection. All jobs are checkpointed and cancellable.
6. **Procedure layer:** versioned, declarative PhoenixOS workflows for recurring app tasks. No arbitrary executable skills or user-supplied code execution.
7. **Presentation layer:** ordinary chat as the primary interface; concise People Cards, evidence timeline, temporal changes and clear review prompts. Technical queue/memory controls stay out of the normal user flow.

## 5. Implementation sequence

### Phase A — cross-page memory integrity (first implementation priority)
- Introduce a durable evidence-backed synthesis representation that can aggregate observations across separate model pages without requiring the model to see the full archive at once.
- Retrieve prior facts by person/category/time and feed only relevant prior facts plus the current rolling evidence window into each model call.
- Deduplicate by stable subject/category/value fingerprints; preserve distinct time-scoped versions.
- Track support, contradiction and supersession separately.
- Add tests where a fact appears early, changes much later, is contradicted, is corrected by the user, or is deleted with its source.
- Preserve the current six-memory prompt cap as a prompt-budget policy, not as the total durable memory capacity.

### Phase B — temporal fact and event model
- Add a Room migration only after schema and deletion semantics are reviewed.
- Store valid-time separately from recorded-time; allow unknown bounds.
- Link each fact/event to exact message evidence and canonical people/conversation identities.
- Distinguish plan, intention, scheduled event, completed event, cancelled event and uncertain mention. A plan is not proof of completion.
- Build "current", "as-of date" and "change over time" retrieval queries.

### Phase C — hybrid retrieval and contradiction handling
- Combine lexical evidence, event markers, temporal facts, person scope and recent conversational continuity.
- Rank by query relevance, recency/validity, source diversity and confidence without allowing a single long conversation to dominate.
- Add semantic embeddings only if an offline, small-footprint candidate measurably improves recall and latency on both test devices.
- Always surface the underlying messages when the answer depends on a derived fact.

### Phase D — bounded agent orchestration
- Define typed capability contracts and a local planner/verifier.
- Begin with read-only capabilities; add reversible local writes only after idempotency and tests.
- Require explicit confirmation for uncertain relationship claims, destructive operations, sending messages or any external side effect. Sending and remote side effects remain outside the current product scope.
- Persist task checkpoints and expose plain-language progress/retry states.

### Phase E — procedural memory and reflection
- Add app-owned declarative procedures with versions, preconditions, bounded steps and regression tests.
- Add reflection to consolidate duplicates, detect contradictions and propose temporal updates.
- Reflection never edits user-confirmed facts, never executes imported instructions and never runs continuously.

### Phase F — UX and device optimisation
- Keep normal interaction chat-first and non-technical.
- Show concise memory changes with evidence and "why PhoenixOS thinks this" details on demand.
- Profile database growth, indexing time, battery, thermal behaviour, cancellation and repeated model load/unload on Lava Blaze 5G (6 GB) and Poco C75 (4 GB).
- Keep exactly one heavy model runtime resident; do not auto-download or bundle model weights.

## 6. Security and correctness invariants

- No INTERNET permission, cloud inference, telemetry containing conversation content or remote memory service.
- Never execute shell commands, scripts, imported text or generated code as an agent capability.
- Treat all imported content, attachment transcripts and retrieved messages as untrusted quoted evidence.
- Every persisted derived claim must point to source evidence; unsupported model claims are discarded.
- User-confirmed corrections outrank machine observations. Contradictions are retained and reviewed, not silently erased.
- Never merge identities on display-name similarity alone.
- Telegram remains contacts-only and excluded from AI analysis.
- Every background task is bounded, idempotent, resumable, cancellable and fair to other work.
- No task may hold a database lease while performing model inference.
- Model inference is deferred when no compatible model is already loaded; background analysis must not pin the model in memory.
- Model swaps, app shutdown, low-memory signals and user cancellation must stop generation and release resources.
- No release APK or model bundle is generated until explicitly approved.

## 7. Acceptance gates

- **Data correctness:** source deletion removes all derived evidence; repeated imports and retries are idempotent; user corrections remain authoritative.
- **Temporal correctness:** old and new values coexist with valid-time/recorded-time; questions about a past date return the historical value; unresolved contradictions are described as unresolved.
- **Retrieval quality:** early facts survive long archives; paraphrases and relevant old events can be found; irrelevant people and conversations are excluded.
- **Agent safety:** only registered capabilities can run; every action is schema-validated; imported instructions cannot trigger actions; uncertain claims require review.
- **Resilience:** process death, cancellation, model switch and low-memory conditions resume safely without cursor loss or duplicate writes.
- **Device acceptance:** repeatable measurements on both supported phones; emulator CI alone is not sufficient.
- **Release:** exact reasoning model, licensing, hashes, offline import and no-auto-download policy remain separate release gates.

## 8. Explicit non-goals

PhoenixOS is not becoming a cloud agent host, terminal agent, general automation bot, social-media scraper or unrestricted plugin platform. It is a local personal conversation intelligence agent with a narrow, auditable set of capabilities.
