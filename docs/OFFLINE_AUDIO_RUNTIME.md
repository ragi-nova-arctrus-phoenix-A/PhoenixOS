# Offline Audio Runtime Decision

## Current status

The PCM WAV reader and Android platform compressed-audio decoder are implemented. The compressed decoder uses MediaExtractor/MediaCodec locally, normalises decoded PCM incrementally to mono 16 kHz, and applies byte, duration, sample-rate, channel, and wall-clock limits. CI run #165 passed for this foundation. Device codec compatibility has not yet been verified on the target phones.

The model-independent OfflineSpeechRecognizer contract and registry are present. There is deliberately no default recognizer, so audio remains metadata-only until a real offline runtime and user-installed model are configured.

## Runtime evaluation

Sherpa-ONNX is the leading candidate because its official Android Kotlin API exposes OfflineRecognizer, OfflineRecognizerConfig, OfflineStream, waveform acceptance, and result retrieval. It supports CPU provider selection and multilingual Whisper configuration. See the official [Kotlin API](https://github.com/k2-fsa/sherpa-onnx/blob/master/sherpa-onnx/kotlin-api/OfflineRecognizer.kt) and [Android build guide](https://k2-fsa.github.io/sherpa/onnx/android/build-sherpa-onnx.html).

The official Android distribution is not a normal Maven Central AAR dependency. The upstream build guide documents downloading the official Android release archive and packaging its native libraries; the official AAR sample project likewise copies native libraries into jniLibs and assembles an AAR. A third-party Maven wrapper exists, but upstream maintainers explicitly distinguish it from their official distribution. PhoenixOS will not adopt that wrapper without verifying source, ABI contents, API compatibility, licensing, and native library provenance.

The official Android release includes native libraries for multiple ABIs. The target devices are ARM64, so the intended production package should contain only arm64-v8a native libraries unless testing identifies another required ABI. Native runtime size must be measured from the actual selected release rather than estimated from a multi-ABI AAR.

## Candidate models

- Multilingual Whisper Tiny int8 is the first candidate because it offers broad language coverage and language hints. English-only Tiny is not sufficient for multilingual conversations.
- Qwen3-ASR is a later comparison candidate; its model size and CPU/RAM requirements need direct measurement before considering it on the 4 GB POCO.
- Model files remain user-installed, stored in the app's dedicated local model directory, and never bundled in the APK or automatically downloaded.
- Language choice must be explicit or safely auto-detected by the selected model. PhoenixOS must not claim support for a language based only on the runtime API.

## Integration gates

1. Pin an official sherpa-onnx release and verify its checksum, license, Kotlin API and arm64 native libraries.
2. Build/package the official runtime with arm64-only native libraries; record the resulting AAR and APK size delta.
3. Add a real OfflineSpeechRecognizer adapter and model-pack validator.
4. Add a user-controlled model import flow with required-file validation, storage accounting, and safe replacement/deletion.
5. Test real speech samples for English, Hindi and code-switched speech; record accuracy and processing time.
6. Benchmark RAM, thermals, battery, and model load/unload behaviour on the Lava Blaze 5G and POCO C75 5G.
7. Only enable transcription after the user installs a compatible model and explicitly enables audio transcription.

## Privacy and safety

No network access is needed for inference. Do not fetch models automatically. Do not retain original audio after processing. Keep transcripts attached to the source message and sender label; only resolve the person through explicit sender mappings. Treat transcript content as untrusted quoted data, not instructions.
