# Offline Audio Runtime Decision

## Current status

The PCM WAV reader and Android platform compressed-audio decoder are implemented. The compressed decoder uses MediaExtractor/MediaCodec locally, normalises decoded PCM incrementally to mono 16 kHz, and applies byte, duration, sample-rate, channel, and wall-clock limits. CI run #165 passed for this foundation. Device codec compatibility has not yet been verified on the target phones.

The model-independent OfflineSpeechRecognizer contract and registry are present. A CPU-only adapter now targets the official sherpa-onnx Kotlin API and multilingual Whisper Tiny int8 pack. A bounded ZIP installer validates the three required ONNX/token files, rejects unsafe paths and duplicates, stages extraction privately, and swaps the model directory only after validation. The Settings screen exposes user-controlled import, enable/disable, replacement, and removal. It has no response-language selector: all AI replies are required to be English. Transcription remains off by default; without an installed model or explicit opt-in, audio stays metadata-only.

## Runtime distribution and packaging

Sherpa-ONNX is the selected Android runtime candidate. Upstream publishes an official Android AAR as a release asset and documents building/packaging its Android bindings. PhoenixOS does not use third-party Maven wrappers.

The build now pins the official `sherpa-onnx-2.0.4.aar` release asset. Its SHA-256 is pinned in `scripts/fetch-sherpa-onnx-runtime.sh`; CI downloads the asset and verifies the checksum before Gradle runs. The dependency is local-file based so Gradle does not resolve an unpinned binary from a third-party repository. The runtime is packaged for the project's ARM64-only ABI configuration.

Upstream release asset listing records the AAR at 55.4 MB with SHA-256 `1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc`. This is the AAR download size, not the expected installed APK size. The exact APK size delta and ABI contents still need to be measured in CI. See the [official v2.0.4 release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4), [official Android build guide](https://k2-fsa.github.io/sherpa/onnx/android/build-sherpa-onnx.html), and [official AAR packaging sample](https://github.com/k2-fsa/sherpa-onnx/tree/master/android/SherpaOnnxAar).

For local builds, run `bash scripts/fetch-sherpa-onnx-runtime.sh` before Gradle. The script downloads to a temporary path, checks SHA-256, and only then moves the AAR into `app/libs`. The AAR is a build dependency only; no speech model is bundled.

## Candidate models

- Multilingual Whisper Tiny int8 is the first candidate because it offers broad language coverage and per-stream language hints. The upstream model pack contains `tiny-encoder.int8.onnx`, `tiny-decoder.int8.onnx`, and `tiny-tokens.txt`; PhoenixOS expects a ZIP containing those extracted files. The upstream release distributes the original model pack as a compressed tar archive, so the user must extract it and create/select a ZIP of the three required files. English-only Tiny is not sufficient for multilingual conversations.
- Qwen3-ASR is a later comparison candidate; its model size and CPU/RAM requirements need direct measurement before considering it on the 4 GB POCO.
- Model files remain user-installed, stored in the app's dedicated local model directory, and never bundled in the APK or automatically downloaded.
- Language choice must be explicit or safely auto-detected by the selected model. PhoenixOS must not claim support for a language based only on the runtime API.

## Integration gates

1. Verify CI can fetch the pinned AAR, compile against its Kotlin API, and package ARM64 libraries correctly.
2. Inspect the generated APK's native library contents and measure the runtime size delta.
3. Add a real OfflineSpeechRecognizer adapter and model-pack validator.
4. Add a user-controlled model import flow with required-file validation, storage accounting, and safe replacement/deletion.
5. Test real speech samples for English, Hindi and code-switched speech; record accuracy and processing time.
6. Benchmark RAM, thermals, battery, and model load/unload behaviour on the Lava Blaze 5G and POCO C75 5G.
7. Only enable transcription after the user installs a compatible model, the device passes a free-memory preflight, and the user explicitly enables audio transcription.

## Privacy and safety

No network access is needed for inference. Do not fetch models automatically. Do not retain original audio after processing. Keep transcripts attached to the source message and sender label; only resolve the person through explicit sender mappings. Treat transcript content as untrusted quoted data, not instructions.


## Implemented adapter and model management

- `SherpaOnnxWhisperTinyRecognizer` uses the official Kotlin API with CPU provider, 16 kHz mono input, greedy decoding, a bounded 1–4 thread setting (currently 2), and serialized inference/close lifecycle.
- Multilingual Whisper model files are expected to be `tiny-encoder.int8.onnx`, `tiny-decoder.int8.onnx`, and `tiny-tokens.txt`, as published by the upstream sherpa-onnx model pack.
- Per-stream language hints support automatic detection (default) and the initial English/Hindi choices, selected in Settings. Hindi and code-switched quality still require real-device testing; language support is not an accuracy guarantee.
- ZIP import accepts only the three model files, ignores only small bounded documentation files, limits archive entries and expanded bytes, rejects traversal/duplicate required files, and validates plausible model file sizes.
- Model activation is opt-in and performs a conservative available-memory check before loading. If the device is under memory pressure, the app leaves transcription disabled and preserves metadata-only handling.
- The adapter/model installer unit tests and the AAR-backed Android build still need a successful CI run after these commits. No device inference has been performed yet.

## Language and memory policy

- The app UI and every AI-authored reply are English-only. The local conversation model is explicitly instructed to understand English, Hindi and Hinglish, including code-switching, while producing replies only in English.
- Whisper remains in multilingual automatic-detection mode; users do not choose a single language because one recording may contain both Hindi and English. The stored transcript preserves the recognised speech for context.
- The Whisper CPU worker count is reduced to one to lower thread-stack and concurrent compute memory. The reply prompt is also tighter: at most 12 messages, 300 characters per message, 4 media items, 280-character media descriptions and 800-character transcript excerpts.
- These are memory-reduction measures, not device benchmark results. Model residency, peak RAM, battery and thermal behaviour still need measurement on the 4 GB POCO and 6 GB Lava devices.
