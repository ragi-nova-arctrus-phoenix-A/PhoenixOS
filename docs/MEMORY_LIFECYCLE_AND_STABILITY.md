# Memory lifecycle and stability audit

Status: implementation hardening in progress. This document records ownership rules and verification gates; it is not a claim that the app is leak-free.

## Resource ownership rules

- The Activity/Compose root owns one LocalModelRuntimeAdapter. It is created with the application context and closed from the root DisposableEffect.
- Each inference runtime owns its single-thread dispatcher, coroutine scope, mutex, native engine/model handles and generation state. Runtime close must cancel active generation, serialize cleanup behind native work, release native handles, cancel its scope and close its dispatcher.
- The routing runtime owns its provider instances and state collector. Only one provider may retain a loaded model. Switching providers unloads the previous provider before the new provider is loaded.
- Room remains owned by LocalDatabase; screens must use bounded DAO queries and must not retain database cursors or unbounded result lists.
- Temporary media is owned by the media-processing operation. Decoders, streams, recognizers and temporary files must be closed/deleted in finally or equivalent lifecycle cleanup.

## Changes in this cycle

- LiteRT-LM generation is now explicitly cancelled when its runtime is closed, matching the GGUF runtime's shutdown cancellation behaviour.
- Both inference engines now use a shared post-load memory reserve. Once model weights are resident, inference no longer incorrectly asks Android to have the model's full estimated allocation free for a second time.
- The pre-load model memory estimate remains separate and conservative. Android low-memory state always blocks inference, even if a raw free-memory number appears sufficient.
- Native GGUF logging no longer prints the user-selected model file path.
- Video-frame bitmaps are now released if scaling fails, and GIF frame bitmaps are released even if ML Kit labeler creation fails.
- Screenshot OCR recognizers, PDF renderers/pages, image labelers, video retrievers and temporary media streams already use explicit cleanup paths; repeated cancellation/failure profiling remains necessary.
- GGUF and LiteRT continue to serialize native operations and release model resources on unload/provider switch.

## Memory and lifecycle rules for further work

1. Never keep a Context, Activity, View, Fragment, or Compose callback in a process-global singleton. Use application context only for long-lived runtime services.
2. Never create a model engine, decoder, ML Kit recognizer, audio player, cursor, stream or executor without a clear owner and a deterministic close path.
3. Every generation/import/media job must be cancellable. A cancelled operation must not publish partial chat output or keep a stale screen alive.
4. Bound every retained buffer: chat response, prompt/context, media staging, OCR text, transcript, import preview and database page.
5. Do not cache full images, videos, audio or decoded bitmaps in long-lived UI state. Keep compact derived observations and release temporary content after processing.
6. Model switching must unload the prior model before the next engine allocates weights. Never keep both LiteRT and GGUF models resident to make switching appear instant.
7. A low-memory signal must block new inference. Native out-of-memory failure must unload the affected model and clear partial output.
8. Avoid repeated full-string copies for token streaming where possible; update UI at a bounded cadence and retain only the capped response.
9. Navigation away from an active operation must either cancel it or deliberately transfer ownership to a longer-lived service. No accidental Activity retention.
10. Cleanup catches may suppress ordinary close exceptions so remaining handles can be released, but must not swallow fatal VM errors.

## Verification still required

- Compile Kotlin and native C++ with the pinned NDK/CMake toolchain.
- Run all unit tests, including both inference memory-policy suites and GGUF JNI/privacy source checks.
- Exercise repeated load → generate → reset → unload → switch provider → close cycles, including cancellation during generation and app navigation.
- Check process memory and native heap before/after repeated cycles; verify memory returns near baseline after unload and app idle/GC, allowing for allocator caching.
- Stress imports and media processing with large files and repeated cancellation; verify no persistent temporary files or retained bitmaps.
- Test on Poco C75 (4 GB) first as the strict memory gate, then Lava Blaze 5G (6 GB). Record peak PSS/native heap, model load time, generation stability, OOMs and crash logs.
- Repeat the tests after screen navigation and background/foreground transitions.

A successful unit test or successful APK build alone is not proof of leak-free behaviour. Device profiling and repeated lifecycle tests are mandatory before the final APK.


## Durable background-work fairness

- Import indexing and People analysis are persisted as small cursor/retry rows; message bodies are fetched only in bounded keyset pages from the encrypted archive.
- Deterministic conversation indexing and deterministic People analysis use capped exponential retry windows (two minutes initially, six hours maximum).
- Failed work is rotated to the queue tail and is temporarily ineligible, so one bad item cannot monopolise each bounded drain.
- Cancellation leaves the current cursor unadvanced and is not treated as a processing failure. The next startup/import reconciliation can safely resume from the last committed batch.


## Model-backed People analysis fairness and database cleanup
- The model-backed People queue is separate from deterministic archive indexing. Reconciliation discovers up to 256 eligible contacts per pass; duplicate enqueue is INSERT-OR-IGNORE and preserves an existing cursor, retry backoff and queue position.
- One bounded page of up to eight incoming messages is processed for one person per drain. Successful evidence persistence advances the message-ID cursor and rotates that person to the back of the queue. Failed work retains capped exponential backoff. This prevents the most recently active person from monopolising reconciliation.
- The model queue waits for an already-imported and loaded compatible model. It does not download weights. It yields while the user is actively generating a chat response and resumes automatically when idle.
- Conversation-memory deletion triggers must exist for both fresh and upgraded databases. Schema version 23 installs them on Room onCreate and migration 22→23; older migration paths retain the same IF-NOT-EXISTS trigger definitions.
- Source-removal tests cover both fresh-database trigger installation and version-22 upgrade behaviour. Physical-device memory and deletion stress tests remain release gates.
