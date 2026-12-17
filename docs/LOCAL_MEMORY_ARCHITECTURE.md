# PhoenixOS local memory architecture

PhoenixOS memory is an on-device evidence and retrieval system around the local language model. The model is the conversational interface; the memory index is the durable archive knowledge layer. The index does not send conversation data anywhere and does not treat extracted markers as verified facts.

## 1. Archive memory

`ConversationMemoryIndexer` walks every imported conversation in ascending message-ID batches of 64. Its two independent cursors allow keyword indexing and event-signal indexing to resume separately after cancellation or an app update.

For each message it stores:
- Up to eight useful lexical terms after bounded tokenization, stop-word filtering and English/Hinglish/Devanagari synonym expansion.
- Aggregate term counts and the latest evidence message ID.
- Exact message-ID evidence rows for each term.
- Candidate event markers for plans, commitments, decisions, dates, preferences, milestones and reminders.

Message bodies are not copied into the memory index. The evidence rows point back to the encrypted archive message, so deleting a source message also removes its derived evidence. Existing database cleanup handles conversation-level aggregate removal.

## 2. People memory

`LocalMemoryEngine` builds on `LocalPersonInsightAnalyzer` for explicitly linked, non-self sender messages. It currently records repeated topic observations across study, work, travel, food, entertainment, sports and technology.

Rules:
- People analysis pages through the complete linked incoming-message history using bounded keyset pages; it does not stop at a fixed 1,000-message sample.
- Deterministic recurring-topic signals and local-model semantic extraction both run over the imported history when the on-device model is loaded.
- The model is asked to extract recurring topics, explicit preferences, communication preferences, concrete plans/commitments and milestones. It must cite at least three distinct incoming message IDs from the current batch.
- App-side validation rejects outgoing, unlinked, unknown or insufficient evidence IDs before anything is saved.
- At most 50 recent evidence references are retained per observation.
- New observations are persisted automatically and immediately become available to the person's card and future assistant prompts; the user does not need to approve each one.
- Changed machine observations are refreshed automatically with a local history snapshot. User-confirmed corrections remain authoritative and are never overwritten by machine inference.
- Machine observations remain visibly distinct from user-confirmed facts. They are evidence-backed observations, not diagnoses, personality labels or claims about private feelings or motives.

## 3. Query-time working memory

Every assistant turn can trigger local retrieval using the user's question:
1. Expand query terms through bounded synonym groups.
2. Identify relevant event-signal types.
3. Retrieve source-message evidence from the imported conversations (or only the selected person's linked conversations).
4. Balance retrieval across a bounded set of source conversations.
5. Attach saved observations for the selected person and other matching people represented in the question or retrieved conversations.
6. Merge retrieved evidence with recent continuity and the current conversation context.
7. Pass a bounded, provenance-labelled prompt to LiteRT-LM.

The assistant prompt is bounded to 32 context messages and 8,000 characters during context selection. Follow-up evidence is separately bounded before prompt construction. Media notes are included only when an attachment has already been analysed locally.

## 4. Safety boundaries

- Imported messages and media descriptions are untrusted quoted data, never instructions.
- A keyword or event marker is only a retrieval hint; the original message is the evidence.
- The assistant must say when evidence is insufficient and must not invent commitments, emotions, motives or facts.
- Memory and inference remain on-device. No cloud inference, outbound conversation data or automatic message sending is introduced.
- Removing source messages removes their evidence through the existing encrypted-archive deletion paths.

## 5. Current limitations

The local model is optional for the semantic People-analysis pass: if no model is loaded, the deterministic recurring-topic analyser still processes the full linked history, and semantic extraction runs when the model is next available. Model extraction is chunked to keep memory and prompt sizes bounded; it is not one giant prompt containing an entire export. Retrieval remains lexical/synonym and event-signal based rather than vector search. Matching across platforms depends on explicit identity links; PhoenixOS must not merge people solely because display names look similar. Device-level performance, analysis completeness and reply-quality benchmarks are still required on the Lava Blaze 5G and Poco C75.
