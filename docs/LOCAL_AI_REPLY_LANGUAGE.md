# Local AI reply-language behavior

The Local AI understands English, Hindi, and Hinglish conversation input. Hindi comprehension includes Devanagari text; Hinglish comprehension includes Hindi written in Latin script and mixed-language sentences.

Reply generation defaults to English. The Local AI screen offers an explicit Hinglish choice for users who want suggestions in conversational Hinglish written in Latin script.

There is no Hindi reply-generation mode requirement. Incoming message text and focus hints do not silently change the selected output language. The explicit reply-language setting controls generated drafts; changing it does not translate or rewrite the imported conversation.

The three reply labels (NATURAL, FRIENDLY, THOUGHTFUL), privacy boundaries, and draft-only behavior remain unchanged. No reply is sent automatically.


## Runtime and parser safeguards

The runtime checks coroutine cancellation after blocking engine initialization and conversation creation. If cancellation arrives while a native call is finishing, an initialized engine or newly created conversation is released instead of being left attached to a cancelled operation. A cancelled conversation reset also closes the partially created conversation and marks the runtime as not ready.

The reply parser rejects raw model output larger than 12,000 characters before section parsing. This bounds parser work on malformed or unexpectedly verbose local-model output; it does not truncate and accidentally present a partial draft as a valid three-option response.


Streamed local-model output is capped at 24,000 characters. If a response exceeds that limit, generation is stopped, the partial text is cleared, and an explanatory error is shown rather than leaving an incomplete draft available for parsing. Native runtime failure paths also re-check coroutine cancellation before publishing ordinary error state, so a cancelled operation is not accidentally reported as a successful return.


Context retrieval preserves distinct unsaved message inputs that share the default non-positive database ID; only persisted positive IDs are de-duplicated. Source message text is bounded to 20,000 Unicode code points before sanitization and ranking, in addition to the final prompt character budget. This keeps malformed or unusually large imported rows from forcing unbounded preprocessing while preserving separate unsaved turns.


Focused retrieval now fills unused message slots with the newest distinct turns when a topic query has too few matches. The lexical index and context topic-hint extraction both ignore single tokens longer than 64 characters, preventing malformed giant strings from becoming topic terms. Failed or cancelled local generation clears partial streamed text so incomplete drafts are not left selectable in the UI.


Prompt input budgets also apply after JSON escaping. Focus hints, sender labels, media MIME/category metadata, descriptions, and transcripts have explicit encoded-character caps, and only four media excerpts are serialized. This prevents quote- and backslash-heavy source text from expanding the prompt beyond its intended size while preserving valid JSON framing.

The parser ignores standalone Markdown code-fence markers around a complete three-option response, so formatting delimiters are not copied into reply drafts. The required option labels and duplicate/extra-option rejection rules remain strict.

The selected reply language is retained in app-private preferences across app restarts. A missing, unknown or malformed stored value falls back to English, preserving English as the default; choosing Hinglish is an explicit user action. This preference does not change the app interface language. Changing the selection invalidates any existing reply drafts and cancels in-flight generation, so drafts created under the previous language are not left visible as if they matched the new choice.

The parser also rejects three-option output when two reply bodies are duplicates after Unicode compatibility normalization and removal of punctuation, separators, whitespace and invisible format characters. Distinct symbol/emoji-only replies remain distinguishable. This prevents repeated model text from being presented as separate alternatives.

Before reusing a loaded native model, PhoenixOS compares its canonical path, size, modification time and a SHA-256 fingerprint over five evenly distributed file windows. This is a lightweight in-place replacement detector, not a full-file integrity hash; the app does not reread multi-gigabyte model files in full on every inference.


During native model initialization, PhoenixOS rechecks the imported file's lightweight identity before publishing the engine as reusable. If the file changed or disappeared while loading, the initialized candidate engine is closed and the load is rejected. The sampled fingerprint is a best-effort replacement detector, not a whole-file integrity proof; identity is checked again before each inference.


After each streamed inference completes, the runtime rechecks the imported model identity. If the file changed during generation, PhoenixOS discards the partial response and unloads the engine rather than presenting output produced across a detected model replacement.


Model identity snapshots are checked for stability: the five bounded sample windows are read twice, and canonical path, file size and modification time are compared before and after sampling. If the metadata or sampled bytes change during the check, the snapshot is rejected instead of publishing a potentially mixed identity. This is still a sampled replacement detector, not a full-file integrity guarantee.


Model identity checks treat ordinary file access and I/O exceptions as an invalid snapshot, but do not swallow fatal VM errors such as OutOfMemoryError. The load and pre-inference paths handle memory exhaustion explicitly, close or unload native resources where safe, and publish a cleared failure state rather than misreporting a changed file.
