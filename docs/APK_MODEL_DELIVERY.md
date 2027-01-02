# APK and offline-model delivery contract

Every approved PhoenixOS APK handoff contains three separate files:

1. **Standalone ARM64 APK** — the installable app.
2. **Main conversation AI model** — one exact, validated reasoning-capable LiteRT-LM or GGUF artifact; final selection is pending model-quality and physical-device memory tests.
3. **Whisper speech model archive** — the multilingual Whisper Tiny int8 ZIP accepted by `WhisperTinyModelPack`.

The APK is not a complete AI handoff without both companion model files. List exact filename, byte size, SHA-256 digest, model/runtime version and provenance for each companion file. Model weights are separate from the APK and are never downloaded automatically by PhoenixOS.

## Main AI — reasoning-enabled model required; exact artifact pending validation

The main assistant must use a **thinking-enabled** model. The previously pinned Qwen3 0.6B INT4 No-Think file is comparison-only and is not an acceptable main-model companion. No model is approved yet.

Current candidates to benchmark:
- **LFM2.5 1.2B Thinking INT4**: [litert-community/LFM2.5-1.2B-Thinking](https://huggingface.co/litert-community/LFM2.5-1.2B-Thinking), `LFM2.5-1.2B-Thinking_int4.litertlm`, approximately 736 MB, 4,096-token context, dedicated `thought` channel. Published GSM8K score is 72% on n=100. Licence is LFM Open License v1.0, not Apache-2.0; it includes a commercial-use limitation for organisations above US$10M annual revenue. Measure peak memory on both target phones before approval.
- **Qwen3 0.6B dynamic INT8 Thinking-ON**: [litert-community/Qwen3-0.6B](https://huggingface.co/litert-community/Qwen3-0.6B), `Qwen3-0.6B.litertlm`, approximately 586 MB, Apache-2.0, 4,096-token context. Official template enables thinking by default and emits reasoning on the dedicated thought channel. Published Pixel 8a peak RSS measurements are not proof of Poco C75 suitability.
- **Qwen3 0.6B INT4 Thinking-ON**: [litert-community/Qwen3-0.6B-int4](https://huggingface.co/litert-community/Qwen3-0.6B-int4), `qwen3_0.6b_q4_block32_ekv1280.litertlm`, approximately 347 MB, Apache-2.0. Its embedded template has a documented typed-content incompatibility with LiteRT-LM 0.18.0+ unless overridden; it must not be selected until prompt delivery is proven.
- **Qwen3 0.6B INT4 No-Think**: comparison-only; cannot satisfy the reasoning requirement.

PhoenixOS sets `ThinkingConfig(enableThinking=true, thinkingTokenBudget=768)` and `maxOutputToken=2048` for compatible models. LiteRT-LM sends internal reasoning in `Message.channels["thought"]`; PhoenixOS only displays the separate final message content. The exact selected model must pass prompt/template correctness, multi-step evidence-reasoning fixtures, answer-channel parsing, cold-load and inference peak-memory tests, cancellation/unload recovery, and repeated-turn stability on both Lava Blaze 5G (6 GB) and Poco C75 (4 GB). Do not silently fall back to No-Think. No model is bundled in the APK or downloaded automatically.

## Whisper — multilingual Tiny int8

Sources:
- Pinned model repository revision: https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/tree/65176e2deb88badc814a94058666cadccc29b61c
- Official sherpa-onnx model release archive: https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models
- sherpa-onnx runtime AAR: version 2.0.4, pinned by `scripts/fetch-sherpa-onnx-runtime.sh` and its SHA-256.

The app accepts exactly these five ZIP entries at the root:

| File | Exact bytes | SHA-256 |
|---|---:|---|
| `tiny-encoder.int8.onnx` | 12,937,772 | `d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434` |
| `tiny-decoder.int8.onnx` | 89,855,401 | `d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925` |
| `tiny-tokens.txt` | 816,730 | `b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126` |
| `LICENSE` | 1,063 | `b5d65a59060e68c4ff940e1eddfa6f94b2d68fdf58ed7f4dd57721c997e35e9d` |
| `SHA256SUMS` | manifest | four pinned entries above |

The encoder/decoder are the multilingual INT8 Whisper Tiny models, not the English-only `tiny.en` variant. The included `LICENSE` is the pinned OpenAI Whisper MIT notice. The sherpa-onnx conversion/runtime notices remain included in the app distribution.

After extracting the official sherpa-onnx Whisper Tiny archive, build the app-importable ZIP using the repository helper. This does not download anything:

    bash scripts/build-whisper-model-pack.sh /path/to/extracted/sherpa-onnx-whisper-tiny whisper-tiny-multilingual-int8.zip

The helper copies the pinned OpenAI MIT licence, verifies each source file's exact size and SHA-256, writes the manifest and creates a root-level ZIP. The app installer independently checks the same four hashes, sizes, licence and manifest before activation.

## Offline and licensing rules

- Do not embed large model weights into the APK.
- Do not commit model weights to this public repository.
- Do not add automatic model downloads, remote inference or a network dependency.
- Supply model files as separate handoff attachments; importing remains an explicit user action.
- The exact main-model licence depends on the selected candidate: Apache-2.0 for the Qwen3 candidates; LFM Open License v1.0 for LFM2.5 Thinking. Review redistribution/commercial-use terms before delivery. The sherpa-onnx runtime is distributed under its upstream licence; the Whisper weights carry the OpenAI MIT licence.
- Retain the Apache-2.0 and OpenAI Whisper MIT texts in source and binary distributions.
- A filename or extension is not proof of compatibility. The exact model must pass local runtime load and generation tests with the APK/runtime build being handed off.

## Device acceptance

Target devices:
- Lava Blaze 5G — Android 14, 6 GB RAM.
- Poco C75 — Android 14, 4 GB RAM / 64 GB storage.

The Poco C75 is the strict memory gate. Record cold-load, generation and unload process memory for the main model. Whisper has a separate memory preflight and must not be described as safe alongside a resident main model unless co-residency has been measured. Keep both models user-imported and selectable; do not load both heavyweight runtimes simultaneously by default.

## Integrity gate

Before delivery, run:

    bash scripts/verify-model-delivery.sh app-debug.apk <approved-thinking-model.litertlm> whisper-tiny-multilingual-int8.zip

The verifier currently fails closed for the main model until a reasoning-capable artifact has passed release approval. It still validates the Whisper ZIP and APK structure. After a main model is approved, pin its exact repository revision, filename, byte size and SHA-256 in this contract and verifier, then test the exact file with the release runtime. This is an artifact-integrity check, not proof of model quality or device compatibility.

The exact model files must be tested against the same APK/runtime build being handed off. A checksum match proves file identity, not that the model loads or performs acceptably.
