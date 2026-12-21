# APK and offline-model delivery contract

Every user-facing PhoenixOS APK handoff contains three separate files:

1. **Standalone ARM64 APK** — the installable app.
2. **Main conversation AI model** — the exact tested Qwen3-0.6B LiteRT-LM artifact, Qwen3-0.6B.litertlm.
3. **Whisper speech model archive** — the multilingual Whisper Tiny int8 ZIP accepted by WhisperTinyModelPack. It contains the three model files plus the required OpenAI MIT licence and SHA-256 manifest.

The APK is not a complete AI handoff without both companion model files. List exact filename, byte size, SHA-256 digest, model/runtime version and provenance for each companion file. Model weights are separate from the APK and are never downloaded automatically by PhoenixOS.

## Main AI — pinned Qwen3-0.6B LiteRT-LM

- Repository: https://huggingface.co/litert-community/Qwen3-0.6B
- File: Qwen3-0.6B.litertlm
- Exact repository revision: e6687177e00897731e7716267eebd4eba0dde7c2
- SHA-256: c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108
- Exact size: **613,722,264 bytes** (about 586 MiB / 614 MB).
- Quantization: dynamic INT8 weights, float KV cache; published context length 4,096 tokens.
- Model repository licence: Apache-2.0.
- Minimum published LiteRT-LM runtime: 0.18.0; PhoenixOS pins 0.19.1.

The official model card documents that this INT8 artifact is the earlier CPU-friendlier option. The newer 328 MiB dynamic-INT4 export uses GPU composite operations and reports higher CPU peak memory on its benchmark device; do not select it simply because it is smaller. Those benchmark figures are not measurements on the Lava Blaze 5G or POCO C75.

The model card documents a chat-template edge case if prefillPrefaceOnInit=true is used with an empty message list. LiteRT-LM's default is false; PhoenixOS must keep that default and always provide its system instruction. Re-check this when changing the runtime or conversation configuration.

## Whisper — multilingual Tiny int8

Sources:
- Model files: https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/tree/65176e2deb88badc814a94058666cadccc29b61c
- sherpa-onnx release archive: https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models
- Runtime AAR: sherpa-onnx 2.0.4, pinned by scripts/fetch-sherpa-onnx-runtime.sh and its SHA-256.

The app accepts exactly these five ZIP entries at the root:

- tiny-encoder.int8.onnx — 12,937,772 bytes
- tiny-decoder.int8.onnx — 89,855,401 bytes
- tiny-tokens.txt — 816,730 bytes
- LICENSE — exact OpenAI Whisper MIT licence, 1,063 bytes
- SHA256SUMS — four pinned SHA-256 entries for the files above (excluding the manifest itself)

After extracting the official sherpa-onnx Whisper Tiny archive, build the app-importable ZIP using the repository helper. This does not download anything:

    bash scripts/build-whisper-model-pack.sh /path/to/extracted/sherpa-onnx-whisper-tiny whisper-tiny-multilingual-int8.zip

The helper copies the pinned OpenAI MIT licence, verifies each source file's exact size and SHA-256, writes the manifest and creates a root-level ZIP. The app installer independently checks the same four hashes, sizes, licence and manifest before activation.

## Offline and licensing rules

- Do not embed large model weights into the APK.
- Do not commit model weights to this public repository.
- Do not add automatic model downloads, remote inference, or a network dependency.
- Supply the model files as separate handoff attachments; import remains an explicit user action.
- The Qwen model is Apache-2.0; the sherpa-onnx runtime AAR is Apache-2.0; the Whisper Tiny weights are derived from OpenAI Whisper and the import ZIP carries the exact upstream MIT licence.
- The app includes the Apache-2.0 and OpenAI Whisper MIT texts in app/src/main/assets/licenses/; retain them in binary/source distributions.
- Never claim a model is compatible merely because its filename or extension looks correct. The exact model must pass local runtime load/generation tests on the release build.

## Device acceptance

The model companions are intended for:
- Lava Blaze 5G — Android 14, 6 GB RAM.
- POCO C75 — Android 14, 4 GB RAM / 64 GB storage.

The POCO C75 is the strict memory gate. Record cold-load, generation and unload process memory for the main model. Whisper has a separate memory preflight and must not be described as safe alongside a resident main model unless co-residency has been measured. Keep both models user-imported and selectable; do not load both heavyweight runtimes simultaneously by default.

## Integrity gate

Before delivery, run:

    bash scripts/verify-model-delivery.sh app-debug.apk Qwen3-0.6B.litertlm whisper-tiny-multilingual-int8.zip

The verifier checks the exact Qwen file size/hash, verifies the five ZIP entries and every pinned Whisper checksum, then runs the existing APK verifier and prints SHA-256 digests. This is an artifact-integrity check, not proof of model quality or device compatibility.

The exact model files must be tested against the same APK/runtime build being handed off. A checksum match proves file identity, not that the model loads or performs acceptably.
