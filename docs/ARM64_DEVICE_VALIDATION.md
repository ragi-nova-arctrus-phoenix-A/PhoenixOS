# ARM64 device validation matrix

This document tracks build compatibility and device-specific validation for the two requested Android phones.

## Target devices

| Device | Memory | SoC | Intended ABI | Runtime backend |
|---|---:|---|---|---|
| Lava Blaze 5G | 6 GB | MediaTek Dimensity 700 | `arm64-v8a` | CPU |
| POCO C75 5G | 4 GB | Snapdragon 4s Gen 2 | `arm64-v8a` | CPU |

Both devices are targeted by the same ARM64 APK. The build must not bundle 32-bit ARM or x86 native libraries.

## Automated checks

- Compile and run JVM unit tests.
- Compile Android instrumentation-test sources.
- Assemble the ARM64 ABI split debug APK.
- Inspect the package and confirm that native libraries, when present, are limited to `arm64-v8a`.
- Exercise the model memory preflight with exact-boundary, low-memory, invalid-input, and overflow cases.
- Exercise temporary media cleanup on success, analyzer failure, timeout, and startup cleanup.
- Keep inference on the CPU backend; no GPU/NPU acceleration is assumed.

## Device-specific safety behaviour

- Model loading uses Android's current available-memory and low-memory signals.
- The reserved memory cushion is the greater of 256 MiB or 10% of reported physical RAM. This scales the OS headroom for the 4 GB and 6 GB classes instead of using one fixed reserve on both.
- The on-disk model size is not treated as its runtime memory requirement; preflight estimates 1.5x model size plus the reserve.
- A failed preflight rejects loading before native engine creation. A successful preflight is only an estimate; native model loading can still fail because of model format, runtime support, or transient memory pressure.
- Model import validates the actual streamed byte count against the provider-advertised size when available, enforces the 1 MB–2 GB bound on the copied bytes, and verifies the staged file length before replacing the stored model. Imports are serialized around their shared staging file, and model recovery/removal cannot race an active import. Stale staging cleanup runs only when no import owns the lock. The importer checks free storage before starting, reserves 64 MB for the system, and rechecks the live reserve periodically and immediately before installation so other apps consuming storage cannot silently exhaust the device. The import UI reports copied megabytes and known total size while streaming, with updates throttled to multi-megabyte intervals, and displays the currently available storage alongside the safety reserve. Incorrect metadata or truncated streams are rejected without replacing the previous model. Staging cleanup also runs for cancellation and allocation errors. The import UI catches recoverable allocation failures, refreshes the stored-model state, and reports that the user should free memory before retrying.
- Media staging is bounded and temporary files are removed after success, failure, timeout, or cancellation.

## Physical-device test record

No physical handset is attached to the hosted build environment. Do not mark either phone as physically tested based only on APK assembly, emulator CI, or source-level tests.

For each phone, record the OS build, free memory before load, model file size/quantisation, model-load duration, peak memory if measurable, first-token latency, steady generation speed, and whether the app survives background/foreground transitions. For media, record sample type/size, processing duration, peak memory, battery delta, and cleanup result.

| Check | Lava Blaze 5G | POCO C75 5G |
|---|---|---|
| APK install / launch | Pending physical test | Pending physical test |
| Model load (CPU) | Pending physical test | Pending physical test |
| First-token / steady inference | Pending physical test | Pending physical test |
| Low-memory rejection and recovery | Pending physical test | Pending physical test |
| Image / video / audio media memory | Pending physical test | Pending physical test |
| Battery impact under repeat workload | Pending physical test | Pending physical test |
| Background / foreground stability | Pending physical test | Pending physical test |

A debug APK is for testing and is not a release-signed distribution package.


## Model replacement safety

The runtime does not treat a model's destination path, size, and timestamp as sufficient proof that the same model is still loaded. It records the canonical path, byte length, last-modified timestamp, and a SHA-256 samples of up to 64 KiB from the beginning, middle, and end of the file. This bounded sampling detects same-size replacements even when timestamps are preserved, without hashing the entire model. This samples up to 192 KiB regardless of model size. Before every inference request, the runtime recomputes this bounded identity. If the file is missing, unreadable, or has changed since loading, PhoenixOS unloads the stale engine, clears any draft, and requires the user to load the model again instead of silently reusing stale weights. The fingerprint is computed locally; model contents are never uploaded.

## Runtime memory recovery

- The runtime repeats the Android available-memory and low-memory preflight immediately before every local inference request; memory can fall after the model has been loaded.
- Conversation reset creates a replacement conversation before closing the previous one. Cancellation or creation failure therefore preserves the prior conversation instead of leaving a loaded engine without a usable conversation.
- The reply UI tracks context revisions, cancels obsolete generation jobs when the selected person, conversation, or focus changes, and suppresses drafts from an earlier context. The generate action remains disabled while its reset-and-generate request is active.
- Long local context preparation, active reply generation, model import, and model loading can be cancelled explicitly from the screen. Model-load cancellation is wired to the runtime job; if a native initialization call is blocking, the UI reports the cancellation request and the runtime cleans up when that call returns. Generation cancellation clears partial output, and the runtime's cancellation-safe conversation reset preserves the previous conversation if replacement creation was interrupted. Model import removes its temporary staging file on cancellation and refreshes the stored-model status after the operation stops.
- Context retrieval resolves equal-timestamp duplicate archive rows deterministically in favour of the later input row, matching prompt construction. Malformed unpaired UTF-16 surrogates are replaced in the context copy before display or prompt use.
- Topic hints filter common Hindi/Hinglish filler words as well as English stop words, while preserving meaningful multilingual terms for retrieval summaries.
- Lexical query expansion also connects common school/study, health/doctor, wedding, event, message, friendship, family, close-relative, shopping, and public-transport terms across English, Hinglish, and Devanagari. Base terms from the user's focus are retained before synonym expansion consumes the bounded query-term budget. This remains transparent keyword expansion, not semantic or cloud search.
- If Android reports low-memory conditions or the estimated model footprint plus the RAM-scaled system reserve no longer fits, inference is paused and the existing model remains loaded. Free memory and retry.
- Before inference, the runtime verifies that the imported model still matches the identity recorded at load time. A replaced or modified file causes the stale engine to be unloaded and the user is asked to reload the model. A missing or invalid file requires re-import.
- If native inference raises an out-of-memory error, the runtime cancels the active process, releases the engine/conversation, clears partial output, and asks the user to load a smaller quantised model.
- Model engine construction, native initialization, and conversation creation also handle allocation failures explicitly. A failed initialization is not closed when the runtime library requires that failed engines remain untouched; failures after successful initialization release owned resources. Conversation reset preserves the previous conversation if allocating its replacement fails.
- These checks reduce avoidable memory pressure but cannot guarantee that a native model will fit. Record actual behavior separately on each physical handset; hosted CI does not validate device thermals, battery use, or real-world inference memory.

