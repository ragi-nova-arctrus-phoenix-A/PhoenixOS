# APK and offline-model delivery contract

Every user-facing PhoenixOS APK handoff must contain **three separate files**:

1. **Standalone ARM64 APK** — the installable app.
2. **Main conversation AI model** — the exact, tested model file selected for the build. The current evaluation baseline is Qwen3-0.6B in LiteRT-LM `.litertlm` format. The app also supports user-imported `.gguf` files; a GGUF file must not be substituted for the LiteRT-LM baseline without a device-tested compatibility record.
3. **Whisper speech model archive** — a ZIP containing the multilingual Whisper Tiny int8 sherpa-onnx model files accepted by `WhisperTinyModelPack`: `tiny-encoder.int8.onnx`, `tiny-decoder.int8.onnx`, and `tiny-tokens.txt`.

The APK is not a complete AI handoff without both companion model files. List the exact filename, byte size, SHA-256 digest, model/runtime version and provenance for each companion file in the delivery message. Include the import instructions for the main model and Whisper archive.

## Candidate model artifacts and compatibility

### Main AI — Qwen3-0.6B

- Baseline candidate: `Qwen3-0.6B.litertlm`, dynamic INT8, published at about 586 MB, Apache-2.0.
- Official model repository: https://huggingface.co/litert-community/Qwen3-0.6B
- The repository also publishes `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm` at about 328 MiB. It uses dynamic INT4 weights and GPU composite operations; the model card reports higher CPU peak memory for the newer export than the earlier artifact on its benchmark device. Do not select it as the default merely because the file is smaller.
- PhoenixOS currently uses LiteRT-LM 0.19.1. Check the exact model revision and runtime requirements before packaging. The Qwen model card's published memory figures are not measurements on the Lava Blaze 5G or POCO C75.
- Keep the INT8 baseline until both target phones pass repeated cold-load, generation, unload and UI-responsiveness tests. If it fails the POCO memory gate, evaluate the smaller candidate on-device rather than assuming it is safer.

### Whisper — multilingual Tiny int8

Official sherpa-onnx model documentation and release:
- Model documentation: https://k2-fsa.github.io/sherpa/onnx/spoken-language-identification/pretrained_models.html
- Release archive: https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models
- Expected source archive: `sherpa-onnx-whisper-tiny.tar.bz2`.

The published multilingual archive contains the int8 encoder (about 12 MB), int8 decoder (about 86 MB), and tokens file (about 798 KB), alongside other optional files. Build the app-importable ZIP from only the three required files:

```bash
tar -xjf sherpa-onnx-whisper-tiny.tar.bz2
cd sherpa-onnx-whisper-tiny
zip -j ../whisper-tiny-multilingual-int8.zip \
  tiny-encoder.int8.onnx \
  tiny-decoder.int8.onnx \
  tiny-tokens.txt
```

The resulting ZIP must use the exact filenames above. Confirm the archive structure and hashes before handoff; the app's installer validates file names, sizes and archive paths.

## Offline and licensing rules

- Do not embed large model weights into the APK.
- Do not commit model weights to this public repository.
- Do not add automatic model downloads, remote inference, or a network dependency.
- Supply model files as separate handoff attachments/artifacts; import remains an explicit user action through the existing local model import flows.
- Verify source, license and redistribution permission for each exact model artifact before sharing it. If redistribution is not permitted, do not attach an unauthorized copy; report the exact model source and provide a lawful user-obtained file path/instructions instead.
- Never claim a model is compatible merely because its filename or extension looks correct. Run the local runtime load/generation smoke test before describing it as verified.

## Device acceptance

The next APK and its model companions are intended for both supported phones:

- Lava Blaze 5G — Android 14, 6 GB RAM.
- POCO C75 — 4 GB RAM / 64 GB storage.

The POCO C75 is the strict memory gate. Record cold-load, generation and unload process memory for the main model. Whisper has a separate memory preflight and must not be described as safe alongside a resident main model unless co-residency has been measured. Keep both models user-imported and selectable; do not load both heavyweight runtimes simultaneously by default.

## Integrity gate

Before delivery, run:

```bash
bash scripts/verify-model-delivery.sh \
  app-debug.apk \
  Qwen3-0.6B.litertlm \
  whisper-tiny-multilingual-int8.zip
```

The verifier checks the APK using the existing APK verifier, checks the main model's supported extension and import-size bounds, validates the required Whisper archive members and their expected size ranges, and prints SHA-256 digests for all three files. This is an artifact-integrity check, not proof of model quality or runtime compatibility.

The exact model files must be tested against the same APK/runtime build that is being handed off. A checksum match only proves file identity, not that the model loads or performs acceptably.
