# PhoenixOS local memory architecture

PhoenixOS memory is an on-device evidence and retrieval system around the local language model. The model is the conversational interface; the memory index is the durable archive knowledge layer. The index does not send conversation data anywhere and does not treat extracted markers as verified facts.

## 1. Archive memory

`ConversationMemoryIndexer` walks every imported conversation in ascending message-ID batches of 64. Its two independent cursors allow keyword indexing and event-signal indexing to resume separately after cancellation or an app update.

For each message it stores:
- Up to eight useful lexical terms after bounded tokenization, stop-word filtering and English/Hinglish/Devanagari normalization.
- Aggregate term counts and the latest evidence message ID.
- Exact message-ID evidence rows for each term.
- Candidate event markers for plans, commitments, decisions, dates, preferences, milestones and reminders.

Message bodies are not copied into the memory index. The evidence rows point back to the encrypted archive message, so deleting a source message also removes its derived evidence. Existing database cleanup handles conversation-level aggregate removal.

## 2. People memory

`LocalMemoryEngine` builds on `LocalPersonInsightAnalyzer` for explicitly linked, non-self sender messages. It currently records repeated topic observations across study, work, travel, food, entertainment, sports and technology.

Rules:
- A topic needs at least three separate authored messages.
- Per-message analysis is capped at 4,000 characters.
- At most 50 recent evidence references are retained per observation.
- Every observation keeps exact source message and conversation references.
- The prompt labels these as observed patterns, not personality traits, feelings, motives or relationship facts.

A user-confirmed correction is authoritative. New evidence or a changed machine observation becomes a pending review proposal. It does not silently replace the active wording. Dismissed observations are not automatically revived.

## 3. Query-time working memory

Every assistant turn can trigger local retrieval using the user's question:
1. Expand query terms through bounded synonym groups.
2. Identify relevant event-signal types.
3. Retrieve source-message evidence from the imported conversations (or only the selected person's linked conversations).
4. Balance retrieval across a bounded set of source conversations.
5. Merge retrieved evidence with recent continuity and the current conversation context.
6. Pass a bounded, provenance-labelled prompt to LiteRT-LM.

The assistant prompt is bounded to 32 context messages and 8,000 characters during context selection. Follow-up evidence is separately bounded before prompt construction. Media notes are included only when an attachment has already been analysed locally.

## 4. Safety boundaries

- Imported messages and media descriptions are untrusted quoted data, never instructions.
- A keyword or event marker is only a retrieval hint; the original message is the evidence.
- The assistant must say when evidence is insufficient and must not invent commitments, emotions, motives or facts.
- Memory and inference remain on-device. No cloud inference, outbound conversation data or automatic message sending is introduced.
- Removing source messages removes their evidence; existing encrypted archive deletion and database-wipe controls remain the source of truth.

## 5. Current limitations

This is an explainable lexical/synonym and event-signal memory system, not semantic vector search. It does not yet generate model-written long-term summaries. People topic analysis currently uses a bounded recent linked-message window during workspace preparation; the archive keyword/event index itself is incremental across the full imported conversation history. Assistant chat transcripts are not yet persisted as separate sessions across app restarts. Device-level performance and reply-quality benchmarks are still required on the Lava Blaze 5G and Poco C75.
