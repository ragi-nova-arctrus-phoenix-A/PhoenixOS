# APK and offline-model delivery contract

Every approved PhoenixOS APK handoff contains three separate files:

1. **Standalone ARM64 APK** — the installable app.
2. **Main conversation AI model** — the exact selected Qwen3 0.6B INT4 No-Think LiteRT-LM artifact.
3. **Whisper speech model archive** — the multilingual Whisper Tiny int8 ZIP accepted by `WhisperTinyModelPack`.

The APK is not a complete AI handoff without both companion model files. List exact filename, byte size, SHA-256 digest, model/runtime version and provenance for each companion file. Model weights are separate from the APK and are never downloaded automatically by PhoenixOS.

## Main AI — selected Qwen3 0.6B INT4 No-Think

- Repository: https://huggingface.co/litert-community/Qwen3-0.6B-int4
- Pinned repository revision: `6aa2daf8aba4aa456797fb8040b36a3948bcfda7`
- File: `qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm`
- Exact size: **347,251,840 bytes** (about 331.2 MiB).
- SHA-256: `2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139`
- Quantization: dynamic INT4, block size 32, FP32 activations.
- Maximum KV cache length: 1,280 tokens; prefill signatures: 8, 64, 128, 256, 512 and 1,024.
- Runtime: LiteRT-LM; PhoenixOS currently pins `com.google.ai.edge.litertlm:litertlm-android:0.19.1` and uses the CPU backend.
- Licence: Apache-2.0, as declared by the conversion repository and inherited from Qwen/Qwen3-0.6B.

This is the user-selected lower-footprint No-Think variant. Its prompt format is baked into the artifact and closes an empty `<think>` block before generation. The model card documents it as suited to fast, direct responses and notes that it is less suitable for complex multi-step reasoning or mathematics than the thinking-enabled file. Do not silently replace it with the standard INT8 or thinking-enabled model. Evaluate actual People-analysis quality on representative, non-sensitive test archives before release.

The model card's reported on-device measurements are from a Galaxy S26, not either PhoenixOS target phone; they are not evidence of performance or memory safety on the Lava Blaze 5G or Poco C75. The app's Kotlin configuration uses the same LiteRT-LM Engine/Conversation API shape shown in the model card and keeps `prefillPrefaceOnInit=false`. Exact load and generation still must be tested with runtime 0.19.1 on the target devices.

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
- The Qwen3 conversion/model is Apache-2.0; the sherpa-onnx runtime is distributed under its upstream licence; the Whisper weights carry the OpenAI MIT licence.
- Retain the Apache-2.0 and OpenAI Whisper MIT texts in source and binary distributions.
- A filename or extension is not proof of compatibility. The exact model must pass local runtime load and generation tests with the APK/runtime build being handed off.

## Device acceptance

Target devices:
- Lava Blaze 5G — Android 14, 6 GB RAM.
- Poco C75 — Android 14, 4 GB RAM / 64 GB storage.

The Poco C75 is the strict memory gate. Record cold-load, generation and unload process memory for the main model. Whisper has a separate memory preflight and must not be described as safe alongside a resident main model unless co-residency has been measured. Keep both models user-imported and selectable; do not load both heavyweight runtimes simultaneously by default.

## Integrity gate

Before delivery, run:

    bash scripts/verify-model-delivery.sh app-debug.apk qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm whisper-tiny-multilingual-int8.zip

The verifier checks the exact Qwen3 INT4 No-Think filename, size and SHA-256, verifies the five ZIP entries and every pinned Whisper checksum, then runs the existing APK verifier and prints SHA-256 digests. This is an artifact-integrity check, not proof of model quality or device compatibility.

The exact model files must be tested against the same APK/runtime build being handed off. A checksum match proves file identity, not that the model loads or performs acceptably.
