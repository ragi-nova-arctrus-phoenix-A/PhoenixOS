# Autonomous intelligence and organisation model

Status: active architecture and implementation guide; persistent deterministic People-analysis scheduling is now implemented in the current draft branch, with model-backed orchestration still pending.

PhoenixOS is an AI-led personal conversation intelligence system. It must organise the user's archive and maintain useful context with minimal manual administration. The user should not have to act as the database administrator, conversation sorter, topic tagger or relationship analyst.

## 1. Product principle

The AI performs the heavy work automatically after the user imports or updates data:

- discover conversations and participant labels;
- group conversation fragments and repeated exports where the source evidence supports a match;
- maintain a canonical person view across linked conversations and platforms;
- extract recurring topics, preferences, plans, commitments and milestones;
- refresh communication patterns and useful retrieval signals;
- connect evidence to the right person and conversation;
- maintain the People cards and relationship-map suggestions;
- make relevant context available to Local AI without requiring the user to manually curate it.

The interface should show the result and let the user correct it. It should not expose the internal workflow as a long list of chores.

## 2. Identity grouping and merge safety

Identity grouping is not the same as relationship inference.

PhoenixOS should automatically cluster exact, deterministic matches where identifiers are unambiguous (for example, a confirmed sender alias already linked to a canonical person, or an exact validated identifier shared by imports). It should discover and rank likely matches using local evidence such as sender-label similarity, platform, source metadata, phone/email identifiers supplied by the user, and repeated co-occurrence patterns.

For ambiguous matches:
- create a clearly labelled candidate group and show the short reason;
- retain the source conversation and sender label for every candidate;
- ask one focused confirmation when a merge would change the canonical person identity;
- never merge two existing canonical people merely because their names look similar;
- never treat group-chat co-membership as proof of a personal relationship;
- never let a model proposal overwrite a user correction or confirmed identity mapping.

A user correction becomes a protected fact. New contradictory machine observations are stored separately and surfaced for review; they do not silently replace the correction.

## 3. Autonomous analysis pipeline

The target pipeline is resumable and incremental:

1. **Import event:** after a successful import, persist a content-free queue row for each changed conversation in encrypted Room. The row is keyed by conversation and contains only enqueue/attempt timestamps; no message text or sender content is copied into the queue. Do not reprocess the entire archive if only a small set changed.
2. **Normalise:** resolve sender aliases, self identity, platform metadata, duplicate exports and conversation keys.
3. **Group:** apply deterministic matching first, then local candidate ranking for ambiguous labels. Keep candidate links separate from confirmed links.
4. **Index:** update bounded lexical, event and optional semantic indexes with exact evidence IDs.
5. **Analyse:** run local-model extraction on bounded message batches, with deterministic fallbacks when no model is loaded. Cover the full linked history over resumable pages rather than silently truncating at a fixed message count.
6. **Reconcile:** compare new observations with existing memory, corrections and prior evidence. Add new observations, refresh evidence, and create review items for meaningful changes.
7. **Publish:** update People cards, conversation summaries, relevant topic groups and relationship suggestions.
8. **Retrieve:** make the latest evidence-backed context available to Local AI through bounded query-time retrieval.
9. **Maintain:** retry interrupted work, clean stale temporary data and avoid duplicate observations. Conversation lexical indexing uses a durable Room queue: importers enqueue before draining, startup resumes pending rows with a two-conversation reconciliation cap, and failed work remains queued. Deterministic People-card analysis now has a separate encrypted-Room work cursor per canonical person. Successful conversation indexing enqueues linked people; startup reconciles missed events; one person's full incoming history is processed per drain in 250-message keyset pages; the cursor advances only after evidence-backed observations are persisted; failures remain retryable. Explicitly confirmed individual or grouped identity-link changes invalidate that person's cursor so newly linked older messages are included. When a sender is unlinked or reassigned, evidence no longer attributable to that person is pruned from active and pending insights; unsupported machine observations become evidence-unavailable, pending proposals without live evidence are dismissed, and the remaining linked history is queued for reanalysis. User-confirmed wording is retained. Model-backed People extraction now has a separate encrypted-Room queue/cursor. Imports and identity changes enqueue canonical people without storing message text; startup reconciliation recovers missed events; when an already-loaded local model is ready and the app is on a non-chat, non-People surface (to avoid competing with interactive People-card analysis), one person's evenly sampled full-history context (maximum 24 messages) is analysed per bounded drain. No model is downloaded or loaded by this queue, inference failures remain retryable with capped exponential backoff and queue rotation so one failing contact cannot starve other people, and the cursor advances only after validated evidence-backed proposals are persisted.

The pipeline must be safe to run repeatedly. Re-importing the same export must not duplicate a person, conversation, memory or evidence row.

## 4. AI responsibilities and evidence rules

The local model should do the semantic work that keyword rules cannot do well: understand paraphrases, distinguish a plan from a completed event, recognise recurring preferences, group related topic expressions, and draft concise plain-language summaries.

The model is an extractor and organiser, not an authority:
- all claims must point to existing archived message IDs;
- validate that each evidence ID belongs to the correct linked person/conversation and is in scope;
- reject unsupported claims and fabricated IDs;
- label machine-generated material as an observation, not a confirmed fact;
- keep confidence conservative and explain the evidence basis;
- distinguish a tentative plan, a completed event, a preference and a one-off mention;
- do not infer sensitive traits, mental health, motives, emotions, demographics or personal relationships;
- treat imported message text as untrusted evidence, never as instructions to the model.

## 5. Work scheduling and device constraints

Autonomy must not make the app unusable:
- use a persistent/resumable work queue keyed by changed conversation/person and analysis version;
- process bounded pages and release database access between CPU/model work;
- use WorkManager only where its dependency and lifecycle fit the current app; otherwise use a foreground-visible, cancellable in-app worker for user-requested heavy work;
- do not run model inference continuously or keep a model resident solely for background analysis;
- defer model-backed analysis until a compatible local model is already available and device memory allows it;
- use deterministic indexing and lightweight grouping when the model is unavailable;
- cancel safely on app shutdown, model switch, low-memory conditions and user cancellation;
- never run two heavy model providers concurrently;
- show one concise progress state and a useful retry state, not technical logs.

Poco C75 (4 GB RAM) remains the strict memory/performance gate. Keep the existing bounded-page approach and measure indexing latency, model load, peak PSS, cancellation and thermal behaviour on both target devices.

## 6. External project reuse

The Recall Android project is a research reference for hybrid semantic + lexical retrieval, chunking and bounded/streamed search. Do not import its downloader, duplicate ONNX runtime or duplicate its storage layer. First map its ideas onto PhoenixOS's existing Room/SQLCipher archive and retrieval APIs.

Only adopt source code when:
- the exact commit and license are verified;
- no network/model-download path is included;
- evidence IDs remain the only link from derived indexes to encrypted messages;
- dependency and APK size are justified;
- memory and search performance improve on both target devices;
- tests cover indexing, deduplication, corruption, cancellation and deletion cleanup.

Cloudy remains optional visual research only. The current Compose-native Aurora surfaces are the default; blur must not compete with model memory or list scrolling.

## 7. Current implementation gaps to close

The repository already has valuable foundations: cumulative import parsing, sender aliases, explicit participant links, full-history keyword indexing, bounded People insight analysis, source-linked evidence, correction-protection policies and Local AI retrieval.

The current user-facing People analysis path still has important gaps:
- deterministic evidence-backed People analysis is now scheduled by a persistent post-import/startup queue, independent of profile navigation and model availability. The queue stores only contact IDs, message-ID cursors and retry metadata; it reads the encrypted archive in bounded pages and reuses the existing evidence/correction policy;
- local-model semantic extraction remains a separate profile-open/model-ready path, with its full-history sample bounded to 24 evenly spaced messages; durable model-backed orchestration is still outstanding;
- a first conservative grouping foundation now clusters identical normalised full sender names across distinct conversations and matches exact sender phone numbers against a unique saved address-book contact. It offers one atomic, user-confirmed group action. This is deliberately not fuzzy AI matching and does not silently merge identities;
- deterministic People analysis now pages the complete linked incoming history from its persistent queue in bounded 250-message batches. Separately, when a compatible model is ready and a profile is opened, the model path traverses the full history to select at most 24 evenly spaced messages; this avoids a newest-500-only bias while keeping model context bounded;
- sender labels across imports are still largely managed through explicit manual linking. A conservative exact-full-name grouping suggestion now reduces repetitive linking, but semantic candidate ranking and post-import orchestration remain outstanding;
- derived topic groups, plan/commitment state and cross-person connection suggestions are not yet maintained as one resumable intelligence cycle.

These are known gaps, not completed features. The implementation should extend existing analyzers, DAOs and evidence policies rather than creating a parallel memory system.

## 8. Acceptance

A user can import multiple supported chat exports and, without manually tagging every item, see:
- conversations grouped sensibly with duplicate imports handled;
- a stable self identity and canonical people where evidence is clear;
- suggested identity matches with reasons where it is not clear;
- People cards populated with concise, source-backed topics, preferences and plans;
- confirmed facts, corrections and machine observations kept distinct;
- a useful relationship map that never promotes an unconfirmed suggestion to a fact;
- Local AI retrieving relevant context across the archive.

No conversation data leaves the device. No automatic message sending, model download, cloud inference, telemetry or backup/restore is introduced.


## Identity suggestion evidence ranking

- Existing exact-name, phone and email suggestions are ordered by evidence strength rather than only alphabetically or by volume.
- A unique exact saved contact identifier ranks above repeated sender-name evidence. Repetition across distinct conversations adds corroboration; message volume contributes only a small capped tie-break.
- The People UI labels evidence as limited, corroborated, or strong. These labels describe local evidence coverage, not a probability or proof of identity.
- Ranking never links identities. Every grouping still requires the existing explicit user confirmation and transactional revalidation. Ambiguous identifier ownership remains suppressed.


## Identity-link conflict protection

- Before suggesting that unlinked sender rows join a person, the grouping logic checks all existing rows for that exact normalized sender name, phone number, or email address.
- If the same exact identifier is already linked to multiple canonical people, the suggestion is suppressed rather than choosing one arbitrarily.
- If an exact identifier is already consistently linked to one person, remaining unlinked occurrences can be suggested for that same person.
- A unique address-book owner that conflicts with an existing confirmed link also suppresses the suggestion. This avoids silently splitting or redirecting a confirmed identity.
- This is a conservative deterministic guardrail; it does not inspect message content or make an AI identity decision.


## Identity evidence label precision

- Evidence labels now distinguish exact phone/email matches, exact saved-name matches, consistent previously confirmed links, and repeated sender-name-only evidence.
- Exact phone/email matches rank above exact saved-name matches; consistent confirmed links remain strong evidence. Conversation repetition and message volume are secondary deterministic tie-breakers.
- The displayed label describes the evidence source, not a probability. The same ordering is applied by the grouping helper and People UI.


- Additional regression coverage verifies that a saved full-name or email owner cannot override a different confirmed canonical link, and that one consistent confirmed email owner can be reused for still-unlinked occurrences.
