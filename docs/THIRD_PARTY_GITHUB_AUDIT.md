# Third-party GitHub component and feature audit

Review date: 2026-12-19

This is an engineering shortlist, not an approval to import every candidate. PhoenixOS is local-only, ARM64-focused and memory-constrained. A dependency is only useful if it improves a real capability without adding unacceptable APK size, native heap pressure, attack surface, network behaviour or maintenance burden.

## Summary decisions

| Candidate | Potential use | Decision |
|---|---|---|
| skydoves/Cloudy | Compose blur and liquid-glass visual effects | Evaluate only; do not add as a dependency yet |
| vishistv/recall-android | On-device semantic + keyword/hybrid retrieval | Strong research candidate; do not add wholesale yet |
| asg017/sqlite-vec | SQLite vector index | Defer; pre-v1 and Android native packaging/maintenance cost |
| ggml-org/whisper.cpp | Offline speech recognition | Do not add now; PhoenixOS already has sherpa-onnx Whisper Tiny integration |
| kaisoapbox/kaiboard | Android Whisper integration example | Reference only; redundant with current speech runtime |

## 1. UI effects — skydoves/Cloudy

Repository: https://github.com/skydoves/Cloudy

The project documents Jetpack Compose surface blur, backdrop blur, liquid-glass and shader-driven effects. Its README describes GPU-backed rendering on newer Android versions and CPU fallback paths on older versions. The repository license is Apache-2.0.

Why it is interesting:
- It could provide a more realistic glass treatment than a simple translucent fill.
- It is Compose-focused and supports Android 12+ GPU blur paths.
- It exposes effect state and fallback states.

Risks:
- The published version documented in the README is 1.0.0-alpha01, so it is not a mature dependency to adopt without validation.
- Backdrop blur and liquid-glass shaders can add render work and offscreen composition. Applying them to lists, chat rows or graph nodes could harm scrolling and battery.
- A CPU fallback may allocate or process bitmaps, which is undesirable while a local model is resident.
- The library adds another dependency and version/compatibility surface.

Recommendation:
- Keep the default PhoenixOS Aurora look Compose-native: static layered translucent surfaces, thin borders, soft violet/cyan/plum gradients and subtle highlights.
- Make blur an optional experiment only on fixed, non-scrolling surfaces, behind a feature flag and opaque fallback.
- Before adding Cloudy, compare frame time, dropped frames, allocations, native/graphics memory and battery on Poco C75 and Lava Blaze 5G. If the result is not clearly good, do not ship it.

## 2. Semantic retrieval — vishistv/recall-android

Repository: https://github.com/vishistv/recall-android

Recall describes an on-device semantic, keyword and hybrid search library for Android. Its README describes sentence-aware chunking, a quantized MiniLM model through ONNX Runtime, vectors stored with Room/SQLite, full-text search and reciprocal-rank fusion. Its license is Apache-2.0.

Why it is interesting:
- PhoenixOS currently has lexical/synonym and event-signal retrieval, but not vector retrieval.
- The hybrid search approach is relevant: exact lexical matches and semantic similarity complement each other.
- It uses local inference and has a small public API with tests.
- Its implementation documents bounded chunking, incremental upserts and streaming from SQLite when memory is more important than speed.

Risks:
- It pulls in ONNX Runtime Android native code and a separate embedding model. The README describes a 23 MB quantized MiniLM model; that is additional model storage and resident memory.
- Its sample downloader uses network URLs. PhoenixOS must not use that path or fetch a model automatically.
- The current project already includes sherpa-onnx and LiteRT-LM/llama.cpp native runtimes, so duplicate native runtime weight and model residency must be measured.
- A brute-force in-memory vector matrix may not be appropriate for large conversation archives on a 4 GB phone.
- Integrating the library wholesale could create a second indexing/ownership system beside the existing conversation memory indexer.

Recommendation:
- Treat this as the most promising feature research candidate, not an immediate dependency.
- First benchmark the existing retrieval pipeline and define a small EmbeddingProvider interface.
- Prototype with an explicitly imported, locally stored, checksum-validated embedding model; no network downloader.
- Store vector rows alongside existing evidence IDs and encrypted message references. Never copy raw message bodies into a parallel unencrypted index.
- Prefer paged/streamed search or a bounded top-k implementation over retaining the full vector corpus in RAM.
- Compare relevance, indexing time, APK delta, model storage, peak PSS and search latency on both phones before deciding whether to adopt its code or only its design.

## 3. SQLite vector extension — asg017/sqlite-vec

Repository: https://github.com/asg017/sqlite-vec

The README describes a small C SQLite extension supporting float, int8 and binary vectors. The README explicitly warns that it is pre-v1 and may have breaking changes.

Why it is interesting:
- Could keep vector storage close to the SQLite archive and avoid an always-resident in-memory matrix.
- Has a small C implementation and supports metadata/partition columns.

Risks:
- Pre-v1 stability and native Android ABI integration require careful validation.
- PhoenixOS uses SQLCipher; extension loading, binary compatibility, encryption interactions and distribution must be tested rather than assumed.
- It does not solve embedding generation, model lifecycle or semantic quality by itself.

Recommendation:
- Defer until the retrieval architecture is designed and benchmarked. First establish whether a bounded Room/SQLite table and streamed top-k implementation is sufficient.

## 4. Offline speech recognition — ggml-org/whisper.cpp

Repository: https://github.com/ggml-org/whisper.cpp

The project is MIT-licensed and supports Android, CPU inference, quantized models and a C API. Its README publishes rough memory figures: Tiny around 273 MB, Base around 388 MB, Small around 852 MB, Medium around 2.1 GB and Large around 3.9 GB.

Why it is interesting:
- Official Android support and CPU-only inference.
- Could provide an alternative to sherpa-onnx for speech recognition.

Recommendation:
- Do not add it now. PhoenixOS already has a sherpa-onnx adapter and multilingual Whisper Tiny int8 model-pack path. Adding another speech engine would duplicate native runtime code and increase APK size and memory pressure.
- Revisit only if target-device tests show a concrete accuracy, speed or compatibility gap that sherpa-onnx cannot meet.

## 5. Android Whisper example — kaisoapbox/kaiboard

Repository: https://github.com/kaisoapbox/kaiboard

This is an Android offline speech-recognition keyboard built around whisper.cpp and is BSD-3-Clause licensed.

Recommendation:
- Reference only for Android microphone/Whisper lifecycle patterns if a gap appears. It is not a useful dependency for PhoenixOS because the existing speech runtime is already sherpa-onnx based and the keyboard-specific integration is not needed.

## Integration policy for future GitHub code

1. Prefer official upstream projects and small, isolated components over copying a whole application.
2. Inspect source, release activity, issue history, Android support, license and transitive dependencies before importing.
3. Pin a release/commit; never depend on a floating branch for a shipped component.
4. Preserve upstream notices and include the exact license text in the app/repository notices.
5. Remove network download/update helpers from any adopted component. Models must be user-imported or otherwise provisioned locally through an explicitly approved offline path.
6. Do not give imported code access to conversation contents beyond the narrow API it needs.
7. Add tests around resource ownership, cancellation, bounds, corruption and failure cleanup.
8. Measure APK size, Java heap, native heap, PSS, frame time, battery and thermal behaviour on both target devices.
9. Keep the original PhoenixOS feature implementation available until the replacement has passed regression tests.
10. Do not merge or vendor a candidate solely because it looks promising in a README or demo.

## Current recommendation

The best immediate external-code opportunity is not adding more native AI engines. It is studying Recall's hybrid retrieval architecture and Cloudy's visual techniques while keeping PhoenixOS's implementation small and controlled. Implement the Aurora surface system with Compose-native drawing first. Prototype semantic retrieval behind an interface and evaluate it against the existing archive index. Keep sherpa-onnx as the current speech engine unless device tests demonstrate a real reason to change.


## 6. Compose graph visualization references — relationship-map follow-up (2026-12-29)

The user-provided Star Rail Ties reference prompted a focused review of graph-rendering repositories. These are implementation references, not approved dependencies.

| Candidate | Useful patterns | Decision |
| --- | --- | --- |
| [justdeko/kuiver](https://github.com/justdeko/kuiver) | Compose Multiplatform directed graphs, hierarchical/force-directed/custom layouts, node/edge selection, edge labels, pan/zoom | Research patterns only. Its README explicitly labels the project beta; PhoenixOS does not need a general-purpose graph engine for its bounded honeycomb. |
| [KarpiLabs/kmp-graphine](https://github.com/KarpiLabs/kmp-graphine) | Semantic zoom, focused path highlighting/dimming, minimap/zoom controls, edge routing and canvas interaction | Research semantic zoom and focus dimming only. Small project footprint (2 stars and 34 commits at review) makes adoption unjustified without deeper maintenance/API and device evaluation. |
| [joaonart/KotlinFlow](https://github.com/joaonart/KotlinFlow) | Compose Canvas node rendering, panning/zoom, custom nodes, edge labels, auto-layout and minimap; MIT licence | Not a fit as a dependency: it is a node editor/workflow builder with drag-to-connect/editing features PhoenixOS does not need. |

Current decision:
- Keep the existing Compose Canvas implementation. It already supports the honeycomb, selection, bounded node count, paging, pan/zoom and accessible list alternative.
- Borrow only the lightweight interaction ideas: selected-path emphasis, dim unrelated nodes when a focal person is selected, and reveal labels/details progressively when zoom permits.
- Do not add a force-directed simulation or general node editor. Their editing/layout features are unrelated to a stable social map and may add unnecessary allocations, animation work and dependency surface.
- Any future prototype must benchmark frame time, allocations and memory on the 4 GB Poco C75 and 6 GB Lava Blaze 5G before adoption.


## 7. yTies upstream source and code-reuse permission check — 2026-12-29

- The supplied Trailblazer page is part of catforest studio's yTies project. The studio catalogue describes yTies as a character relationship web in which voice lines become readable threads, with datasets for Genshin Impact, Honkai: Star Rail and Zenless Zone Zero.
- The catalogue links to the deployed site but does not expose a yTies GitHub source link. The linked developer GitHub profile exposes four public repositories; yTies is not among the listed public repositories. No source repository, LICENSE file or reuse grant for yTies was located in the publicly linked material reviewed.
- Therefore **do not copy, scrape and transplant, or vendor yTies implementation code/assets** on the basis of the deployed page alone. A public webpage is not a software licence. If the maintainer later publishes a source repository or grants permission, re-audit the exact commit, licence, assets, datasets, attribution and dependency licences before reuse.
- We can independently implement the observed interaction concepts: focal-person dossier, directional relationship evidence, voice-line/message provenance, contextual relationship labels, expandable evidence, and network-to-profile navigation. PhoenixOS's domain rules remain different: private chat evidence, no assumption that mentions prove a relationship, local-only data, user-confirmed relationship links, and no use of game artwork/voice assets.
- Reference: https://catforest.dev/ (yTies catalogue entry); https://github.com/maosensen (developer profile). This audit records a no-code-copy decision, not a finding that the upstream source is definitively unlicensed; its source/licence status is simply not publicly established by the links checked.
