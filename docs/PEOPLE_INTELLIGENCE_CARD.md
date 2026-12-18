# People Intelligence Card

## Purpose

Tapping a person from People, the relationship map, or a conversation should open one consistent, compact identity card. It should make PhoenixOS's locally derived understanding inspectable rather than presenting an unexplained personality label.

## Sections

- **Identity:** chosen display name, offline avatar, linked sender labels, source conversations, and message coverage.
- **About:** concise AI-generated observations grounded in imported messages, each with confidence, last-observed date, and source references.
- **Communication:** observed conversation style and interaction patterns, with examples or source-message references where available.
- **Topics & context:** recurring topics and bounded recent context across explicitly linked conversations.
- **Relationships:** confirmed relationship to the user and confirmed links to other saved people. Potential AI-inferred connections must be visually separate and never silently promoted to confirmed.
- **Activity:** recent relevant interactions and source coverage, not a simplistic relationship-strength score.

## Evidence and trust rules

- All analysis and storage remain on-device.
- Never infer a person's sensitive attributes or present speculation as fact.
- Every AI observation must carry provenance (conversation/message references), confidence, and a last-observed timestamp.
- Distinguish user-confirmed information, directly observed message patterns, and model-inferred hypotheses.
- Allow the user to correct, dismiss, hide, or delete every inferred observation.
- Do not infer closeness from message count or shared group membership alone.
- A person identity is built only from sender labels the user explicitly linked.
- No imported message content is sent to a remote service.

## Interaction and visual direction

- Open as a compact bottom sheet/card on phones, expandable to a full profile.
- Use clear sections, restrained visual hierarchy, and readable evidence details.
- Animate sheet expansion, section transitions, avatar selection, and relationship-map selection with short, subtle motion.
- Respect system reduced-motion settings; animations must not delay access to content.
- Keep the final visual redesign cohesive with the dark/light/system themes and the existing navy/gold direction.

## Implementation sequence

1. Add a versioned local insight model with evidence references and confidence.
2. Add Room entities/DAO and a migration; preserve existing archive data.
3. Build deterministic extraction/aggregation first, then connect model-generated observations through the local model interface.
4. Add correction/dismissal/deletion controls.
5. Replace the current basic profile dialog with the identity card and reuse it from People and the relationship map.
6. Add UI tests for provenance labels, corrections, and source deletion behavior.

This document is a product and implementation contract. The existing profile screen is not yet the complete AI identity card. Conservative relationship-hypothesis generation and its first review panel have been added in code; database migration, DAO, model-quality and device verification remain pending.


## Plain-language and progressive-disclosure requirements

- The first view is an **At a glance** summary: display name, linked-chat coverage, confirmed connection count, up to two useful highlights, and two clear actions (Ask AI and Network).
- Keep the first view short. Detailed source files, sender labels, message search, communication statistics, version history, and evidence browsing belong behind a clearly named **More details** control.
- If there are no reliable highlights, say so plainly. Do not fill the card with guesses or technical terms to make it look populated.
- Pending changes must remain discoverable. The expanded-details control should call out how many changes are waiting for review.
- Prefer ordinary language: “Confirmed by you”, “Seen in linked messages”, “Needs your review”, and “More details”. Avoid unexplained labels such as “provenance”, “confidence score”, or “longitudinal state” in the everyday interface.
- Use short cards, clear spacing, predictable back navigation, and a single primary action per section. Keep the full evidence trail available without showing all of it at once.
- A person card opened from the map, People list, or a conversation must preserve the same simple overview and actions.

## Relationship map interaction requirements

- Explain the map in one sentence: tap a person to see their confirmed connections; only user-confirmed links are drawn.
- Use readable initials inside the person nodes, clear selected-state emphasis, and a small legend for You, Person, and Confirmed link.
- Keep search visible and relationship-type filters collapsed until requested.
- Provide obvious zoom/reset controls, a selectable people list for accessibility, and a retry state when local data cannot load.
- Never draw an unconfirmed connection or imply closeness from message volume, shared chats, or graph position.
- Keep the map bounded to 18 visible people per page on low-memory devices; paging and search must continue to cover every saved person.


## Acceptance checks for the simplified interface

- A first-time user can understand the person summary without reading technical terminology.
- The initial card fits its overview and primary actions before the user expands details; the disclosure label makes pending review work visible.
- The relationship map explains what a node and a line mean without requiring a tutorial.
- Every person remains selectable from a normal list as an alternative to tapping the graph.
- Empty, loading, and failed-refresh states tell the user what happened and provide a safe next step.
- Expanding or collapsing detail sections never changes or deletes the underlying person data, evidence, or pending review state.


## Relationship hypotheses and honest AI behaviour

- PhoenixOS must not agree with the user merely to be agreeable. The assistant evaluates claims independently, respectfully corrects errors, includes material counter-evidence, and states uncertainty when the archive cannot settle a question.
- The assistant may surface a possible connection between two already-known people only when multiple direct, relevant messages support the hypothesis.
- Every proposed connection is labelled **Possible connection — needs your confirmation** and includes a short plain-language reason plus the supporting message references.
- The user must explicitly confirm before a relationship is saved or drawn on the map. Dismissed hypotheses must not reappear as confirmed facts.
- A hypothesis is not a relationship record. It must never affect confirmed-connection counts, map edges, profile relationship summaries, or any relationship-strength presentation.
- Message volume, shared group membership, reply speed, silence, graph position, a single ambiguous mention, and model confidence alone are not sufficient evidence.
- The assistant must offer alternative explanations when evidence is ambiguous and must be willing to say that no reliable connection can be established.
- Keep review simple: **Confirm**, **Not correct**, and **Not now**. Detailed evidence remains available under **More details**.


## Local relationship-suggestion storage contract

- Store AI-proposed links in a dedicated pending-suggestion table, never in the confirmed relationship table.
- Each suggestion references two existing user-linked people and at least two distinct archived message IDs authored by both proposed people, verified against each message's exact sender-to-person link; retain the source conversation, sender label, author identity, and observed timestamp for each evidence item.
- Candidate storage rejects self-links, blank labels or explanations, non-positive message IDs, duplicate evidence IDs, missing people, and missing source messages.
- Deleting a linked person or an archived evidence message cascades to its related suggestion records/evidence. A suggestion whose evidence is no longer available cannot be confirmed.
- Confirming is a single database transaction: re-check pending state, people, evidence and existing confirmed links; then create the confirmed link and mark the suggestion confirmed. Repeated or concurrent confirmation must not create duplicate links.
- Dismissing changes only the suggestion review state. It never creates or edits a confirmed relationship.
- Candidate generation, persistence, and the first plain-language Relationship Map review panel are implemented in code; compile, migration, DAO, model-quality and device verification remain pending.


## Autonomous relationship-hypothesis discovery

- After a conversation import, when at least two distinct people are already explicitly linked anywhere in the archive, the local model may examine newly imported incoming messages across all linked conversations in bounded batches. This allows evidence from separate one-to-one chats to support the same tentative connection.
- The analysis uses one global linked-archive message-ID cursor so subsequent imports do not repeatedly reprocess the full archive. Each batch receives a small recent-message context window. Explicitly linking, unlinking, or deleting any sender link clears affected pending suggestions and resets the global cursor so historical messages are reconsidered under the corrected identity mapping.
- The model must return strict structured lines with two existing person IDs, a short neutral label, a tentative explanation, and exact message IDs.
- The parser rejects unknown people, invented message IDs, outgoing messages, duplicate evidence, and candidates whose cited messages are not authored by both proposed people through their current conversation-specific sender-to-person links. Evidence may come from different conversations.
- Group membership, message counts, response timing, silence, third-party assertions, and ambiguous mentions are never sufficient on their own.
- Candidate generation remains separate from user approval. A saved candidate stays pending and invisible to the confirmed map until the user explicitly confirms it.
- If the model is unavailable or generation fails, the current page cursor is not advanced, allowing a later import to retry. Analysis remains on-device.


## Relationship suggestion review interface

- Show a compact **Possible connections** section on the Relationship Map only when pending suggestions exist.
- State plainly that these are suggestions and will not appear on the map unless the user confirms them.
- Each suggestion shows the two people, a short neutral relationship label, the evidence-based explanation, and how many messages from both people support it.
- Keep source messages collapsed by default behind **View messages**.
- Provide three plain-language actions: **Confirm** creates the confirmed map link, **Not correct** dismisses the candidate, and **Not now** hides it for the current screen visit without changing its pending status.
- While one review action is running, disable the other review controls to prevent accidental duplicate actions.
- On confirmation, refresh the map so the newly confirmed link appears immediately. A failed or stale confirmation must not change the map.


## Always-on assistant honesty baseline

- The non-sycophantic and uncertainty rules apply even when no imported messages, People memories, media context, or previous assistant turns are available.
- A missing archive context must not cause the assistant to fall back to ungrounded agreement or validation. It should answer general questions independently and state when a personal-history question cannot be answered from available evidence.


### Pending relationship suggestions on People cards

- A person's card also loads pending relationship suggestions that include that person, using a person-filtered DAO query against the same local review queue as the Relationship Map, so a person's suggestions are not hidden by unrelated newer suggestions.
- The compact section shows at most three suggestions, the other person's name, the proposed relationship label, the model's rationale, and the number of supporting messages. Every row is explicitly labelled NOT CONFIRMED.
- A plain-language explanation states that suggestions do not become map connections until the user approves them. The review action opens the Relationship Map focused on that person; confirmation/dismissal remains in the single shared review surface to avoid duplicate action logic.
- Suggestions for unrelated people and blank person IDs are filtered out. The section is hidden when no matching pending suggestion exists.
- UI and helper tests are written but not run. Device layout, Room compilation and DAO integration still need verification.


## Strict relationship evidence parsing

- The model output parser requires exactly five unique, named fields and rejects unknown, missing or duplicated fields.
- Every cited message ID must be a positive integer token. If any token is malformed, duplicated, missing from the archive, or outside the allowed evidence bound, the entire candidate is rejected; malformed citations are never silently discarded.
- Every cited message must be non-empty, incoming, and attributed through its exact conversation-specific sender link to one of the two proposed people.
- Both proposed people must appear among the cited authors. Evidence from a third person, outgoing messages, or an unlinked sender invalidates the candidate.
- Parser regression tests cover malformed tokens, duplicate/zero/excessive IDs, blank evidence and duplicate fields. Tests remain unrun pending the planned test-only checkpoint.


## Distinguishing real connections from coincidental overlap

- A relationship hypothesis requires multiple direct messages specifically supporting a connection between the exact two people.
- Two people independently discussing the same topic, event, place, school, workplace, hobby, or third person is not evidence that they know each other.
- Where evidence comes from separate one-to-one conversations, each cited message must explicitly refer to the other person and describe a shared interaction or connection; generic topic overlap is insufficient.
- The assistant must consider alternative explanations and state when the archive cannot distinguish coincidence from a real connection.
- These are model prompt safeguards; semantic quality still requires adversarial evaluation on real local-model outputs and must not be described as deterministic parser proof.


## Balanced relationship explanations

- Every generated relationship rationale must separate direct support, a plausible alternative explanation, and what remains unknown. The explanation must identify the actual interaction in the cited messages rather than merely repeat a shared topic.
- The model must actively consider contradictory archive evidence. It must not claim that no counter-evidence exists unless it has checked; material counter-evidence lowers the strength of the hypothesis, and counter-evidence that outweighs support means no candidate should be returned.
- Use the narrowest accurate relationship label. Evidence of working together supports a collaboration description, not automatically friendship, family, romance, closeness, duration, or current status.
- These prompt requirements improve explanation quality but do not make a small local model's semantic judgement deterministic. Adversarial model-output evaluation remains required before release.

 
## Longitudinal relationship reconciliation — cycle 18

- Revisit a bounded sample of each existing suggestion's original cited messages alongside newer messages from both people across all linked conversations.
- Reassess the exact existing pair, not a new pair. Preserve its suggestion identity when its evidence changes; refresh its rationale and citations only after strict source-attribution validation.
- If the model explicitly returns NONE after reviewing the old support and newer context, withdraw the pending hypothesis to a non-visible stale state. It must not be rediscovered as a fresh suggestion merely because the incremental cursor later revisits messages.
- A later genuinely changed evidence picture may update the same stale suggestion record back into review, retaining its identity rather than creating a duplicate.
- Run a separate resumable pair-wide backfill over all linked people. For each pair, sample older and newer messages from across the archive so evidence separated by import batches or conversations can be evaluated together. Process a small bounded number of pairs per import, persist a cursor only while sender-to-person mappings remain unchanged, and cycle back to the beginning after a complete pass so later imports cause every pair to be revisited with newer messages.
- Identity-link additions, removals, or corrections reset both incremental message and pair-backfill cursors. Display-name-only changes do not.
- Each pair prompt includes only that pair's explicitly linked sender mappings, so the pair backfill can cover people beyond the ordinary prompt's 64-person context cap. It samples oldest/newest evidence plus a rotating middle window; it is not a guarantee that every intermediate message has been semantically reviewed. Pair work grows quadratically with the number of linked people and is deliberately spread across imports. Full archive coverage and quality need real-device evaluation.
- All suggestions remain unconfirmed until the user explicitly approves them. Confirmed map links are never automatically edited or deleted by model analysis.


## Fair scheduling of relationship rechecks

- Reconciliation is bounded per import and must be fair: a pending or stale hypothesis that receives a transient model failure, malformed response, unusable evidence window, or rejected database update is moved behind other queued hypotheses.
- Queue rotation must be conditional on the sender-to-person mapping snapshot still matching the one used for analysis. It changes only scheduling metadata, never the hypothesis status, rationale, evidence, or user review state.
- A successful refresh or a pending-to-stale withdrawal also moves the item to the back of the queue. Stale hypotheses remain hidden from the user-facing pending review surface.

- Pair-wide archive review must rotate a bounded middle-history window across imports in addition to sampling the oldest and newest messages. This reduces permanent blind spots in long conversations without loading the full archive into one inference prompt. The scan remains sampled, not exhaustive.
