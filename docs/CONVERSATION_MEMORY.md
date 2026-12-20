# Local conversation memory

## Current implementation

PhoenixOS now has a resumable, local-only indexing path for imported conversation history.

- Messages are read in ascending database-ID batches of 64.
- A per-conversation cursor records the last indexed message ID, so later passes continue from the last completed point rather than rescanning the archive.
- The index extracts a small set of multilingual lexical topic signals from each message.
- Each term occurrence stores the exact source message ID and timestamp. The original message remains the source of truth; message text is not copied into a separate memory summary.
- The 10→11 database migration adds deletion triggers that decrement the indexed-message count and recalculate term counts/evidence pointers when an archived message is removed, avoiding stale aggregate signals.
- Index and evidence rows are stored in the existing SQLCipher-encrypted Room database.
- A focused context request can retrieve older messages associated with the user's focus terms. If no focus is supplied, the latest incoming message is used as the retrieval hint.
- Cross-chat person context indexes conversations only after the user has explicitly linked the sender labels. Historical group-chat results are filtered to the selected person's sender labels plus the user's own outgoing messages.
- A separate evidence-linked signal index marks candidate plans, commitments, decisions and date mentions using conservative English, Hindi and Hinglish phrase patterns. These markers store only the signal type, confidence and source message ID; they are not verified facts.
- Questions about plans, promises, decisions or dates can retrieve matching older source messages in both conversation and explicitly linked People context.
- Event signals use a separate resumable cursor. When a future app version introduces a new signal index, it can backfill already-imported histories without deleting the existing keyword index or rescanning the entire archive into memory.
- The context engine still applies a bounded selection. The reply prompt preserves up to eight recent turns and samples older selected evidence across the available time span, within a 12-message prompt budget.

## Important limitations

This is an extractive keyword and phrase-signal index, not a semantic understanding system. Event markers are candidate retrieval hints only; a phrase match does not prove that a plan happened, a commitment was fulfilled, or a decision remained current. It can find recurring words and retrieve messages that share those words, but it does not yet reliably understand paraphrases, implied meaning, plans, dates, decisions, sarcasm, or long-term relationship changes. Topic signals are retrieval hints, not claims about a person's personality or intent.

Persistent AI-generated summaries, event/plan extraction, contradiction handling, confidence scoring, and richer semantic retrieval remain future work. The app must keep source-message provenance for every derived observation and must never silently overwrite user-confirmed information.

## Resource and privacy policy

Indexing runs on-device on bounded batches and does not require loading the entire archive or an AI model into memory. Conversation content and the derived index remain in the encrypted local database. No cloud AI, remote processing, analytics, or message sending is involved. Indexing is currently initiated when the user prepares local context for a conversation or a manually linked person thread.


## Analysis bounds

Keyword extraction, signal detection, and query expansion operate on bounded text windows: at most 20,000 characters per message and 4,000 characters per query. This prevents unusually large imported messages or pasted questions from causing unbounded lexical-analysis work. The index remains extractive: terms and candidate signal types point back to original message IDs and do not replace source messages or create factual summaries. Text beyond the analysis window is not used for these lexical hints.

## Prompt-budget fairness

When a focused topic retrieves older evidence, recent conversation turns receive first access to the final character budget. The remaining budget is shared across the other selected evidence rather than allowing one unusually long historical message to consume the entire prompt. Short messages leave their unused share available to later candidates. This preserves immediate continuity while keeping older topic evidence when space permits.

Focus relevance scoring counts each configured English/Hinglish/Hindi synonym family once per message, rather than awarding extra weight when a message repeats several equivalent terms. Separate concepts in the user's focus still contribute independently. This keeps lexical ranking from mistaking synonym repetition for stronger evidence.


## Durable queue recovery and retry fairness

- Successful WhatsApp, Meta, Android SMS and screenshot imports enqueue conversation indexing. Startup reconciliation also finds conversations whose newest message is ahead of the persisted index cursor.
- Conversation indexing, deterministic People analysis and model-backed People analysis use separate durable queues. Queue rows contain identifiers/cursors/retry metadata only; message text remains in the encrypted archive.
- Each drain is capped, reads are keyset-paged, and analysis yields between pages so a large archive does not monopolise the UI or hold a database lease during CPU work.
- Failed deterministic indexing and deterministic People analysis now use the same bounded exponential retry schedule as model-backed People analysis: first retry after two minutes, doubling to a six-hour cap.
- A failed item is moved to the tail of its queue when its retry is recorded. It is not eligible until its backoff expires, preventing one malformed or repeatedly failing conversation/person from occupying every bounded drain and starving unrelated work.
- Cancellation is not recorded as a failure; the durable cursor remains unchanged and the item can resume later.
- Retry metadata never stores exception text, imported message content, or local file paths.

- Queue completion is conditional on the persisted indexing cursor reaching the newest message ID at the moment the row is deleted. If a new message arrives after the indexer's final empty read but before completion, the queue row remains for another drain instead of losing the import-triggered work.
