# Local LLM Runtime Architecture Review

Status: evaluation only; no second runtime is enabled by this document.

## Decision summary

Keep LiteRT-LM as the supported baseline and prototype a second, optional GGUF backend using the llama.cpp Android integration as the leading candidate. Do not replace the current engine or add an unreviewed third-party AAR. A second engine must pass build, privacy, model-compatibility, memory, cancellation, and device tests before it can be exposed in Settings.

The application already has a useful seam: LocalModelRuntimeAdapter and LocalModelProvider in LocalModelProviderRegistry.kt. The current registry only registers LiteRT-LM. However, LocalModelStore still hardcodes a single filename ending in .litertlm, and its import policy rejects GGUF. A second provider therefore needs a provider-aware import/storage design, not just another runtime class.

## Candidate comparison

| Runtime | Strengths | Costs / risks | PhoenixOS fit |
| --- | --- | --- | --- |
| LiteRT-LM | Official Kotlin Android API; streamed generation; conversation and KV-cache orchestration; CPU/GPU execution; supported .litertlm model ecosystem | Does not load GGUF directly; model conversion/availability constrains choice | Keep as baseline and fallback |
| llama.cpp | Direct GGUF support; broad quantisation/model coverage; mature native inference core; Android NDK/CMake path | Native build and JNI lifecycle; memory and context tuning; ABI packaging; licensing notices for bundled code; model chat-template correctness | Best candidate for a GGUF prototype |
| Arm AI Chat Android binding (llama.cpp-based) | Kotlin InferenceEngine; token Flow; GGUF metadata reader; system-prompt API; native CMake project; MIT license in reviewed repository snapshot | Its current Android library declares minSdk 33, uses NDK 29 / CMake 3.31.6, exposes a process-wide singleton, and its native sample fixes context/batch/thread choices. Must audit cancellation, cleanup, logging, prompt handling, and fork drift before adoption | Useful reference / possible starting point, but not drop-in |
| MLC LLM | Android deployment path and compiled model libraries can target device GPU execution | Requires model conversion/compilation and packaged model libraries; not a drop-in arbitrary-GGUF importer; build toolchain is heavier | Defer unless device benchmarks justify it |
| ExecuTorch | Android AAR and Kotlin/Java bindings; broader edge-model ecosystem | LLM task APIs are documented as experimental in current docs; model export and tokenizer packaging required; no direct GGUF loading | Defer |
| ONNX Runtime GenAI | Useful for models already exported into supported ONNX formats | Requires compatible export and tokenizer assets; does not solve current GGUF import path directly; Android support must be validated against target models | Low priority |

## Findings from the Android GGUF reference implementation

The reviewed Arm AI Chat repository contains an Android library under examples/llama.android/lib:

- InferenceEngine exposes model loading, a system prompt, token streaming as Kotlin Flow<String>, cleanup, and state.
- The native layer builds llama.cpp with CMake and has LLAMA_CURL=OFF in the Android build arguments. PhoenixOS must preserve that no-network posture and audit any other native network-capable code before inclusion.
- The reviewed library build uses minSdk 33, NDK 29.0.13113456, CMake 3.31.6, and arm64-v8a plus x86_64. PhoenixOS currently supports arm64-v8a only and declares minSdk 26. The two target phones on Android 14 meet API 33, but lowering the app-wide minSdk to 33 is not acceptable; the backend would need a guarded optional module or its minimum API adjusted and tested.
- The native sample uses a fixed context size of 8192, batch size 512, and a narrow thread range. Those defaults must not be copied blindly to a 4 GB RAM phone. Context, batch, thread count, and prediction length need explicit conservative settings and memory preflight.
- The Kotlin implementation is a process-wide singleton. That is unsuitable as-is if PhoenixOS expects clean provider switching, reliable unload/reload, and test isolation. The adapter must own a single active engine and serialize all native calls; either refactor the library lifecycle or wrap it with strict singleton ownership.
- System prompt setup is only accepted immediately after model load in the reviewed API. The adapter must apply PhoenixOS instructions at that exact lifecycle point and must reset/reload safely when system instructions change.
- The reviewed C++ sample logs fully formatted chat messages through its native log macro. That is a privacy blocker for PhoenixOS: prompts and imported conversation excerpts must never be written to Logcat. Any adopted fork must remove message-content logging and add a regression check for it.
- The Kotlin flow catches coroutine cancellation, but token generation calls a synchronous JNI function. Cancellation can therefore be delayed until the native call returns; it is not proof of immediate native interruption. A real stop-generation signal must be implemented and tested in C++ before the adapter can promise responsive cancellation.
- Native cleanup and singleton destruction also need lifecycle tests. Kotlin coroutine cancellation alone must not be assumed to interrupt a blocking native decode.

The repository's top-level license file is MIT in the reviewed snapshot. Any vendoring or source inclusion must preserve the required copyright and license notice, and the exact upstream commit must be pinned. Re-check the license and all bundled third-party notices at the commit selected for integration.

## Required architecture before enabling GGUF

1. Keep the UI and conversation orchestration independent of backend-specific APIs through LocalModelRuntimeAdapter.
2. Introduce a provider-aware model record: provider ID, format, model identity, private file path, display metadata, and validation result.
3. Replace the single fixed model filename with isolated per-model files. Do not overwrite the active model while its engine is using it.
4. Make import validation format-specific. GGUF inspection must read metadata from a bounded stream and validate file size, architecture, quantisation, and supported context before copying or loading.
5. Keep all model files in app-private storage. Do not add model downloads, remote inference, telemetry, local HTTP servers, or network permissions.
6. Make engine selection explicit in Settings, but do not expose a backend until it has passed the full acceptance matrix.
7. Enforce one active native model at a time on the target phones. Switching providers must stop generation, unload and close the old engine, verify cleanup, then load the next model.
8. Keep the existing LiteRT-LM path available as a fallback. A failed GGUF load must not corrupt the imported model or disable the working LiteRT-LM model.

## Acceptance matrix

A GGUF backend is not ready until all checks below pass:

- Build reproducibly from a pinned source revision and documented NDK/CMake versions.
- Package only the intended arm64-v8a native libraries; inspect the APK size delta.
- Verify no native crash, leaked engine, or stale singleton state after repeated load / generate / stop / unload / switch cycles.
- Verify cancellation actually stops native generation within a bounded time.
- Verify system prompt, chat template, role ordering, stop tokens, and multi-turn context on multiple GGUF model families.
- Verify GGUF metadata parsing handles malformed, truncated, oversized, and unsupported files without copying or loading them.
- Measure model-load peak memory, inference peak memory, first-token latency, decode speed, and thermal behaviour.
- Pass real-device tests on Lava Blaze 5G (6 GB RAM) and Poco C75 (4 GB RAM), with the smaller phone treated as the release gate.
- Verify airplane-mode operation and inspect the manifest and native build for outbound network paths.
- Keep automated tests in the existing test-only CI policy; do not create routine APK artifacts or additional Actions runs solely for this evaluation.

## Recommendation

Proceed with a small, isolated llama.cpp/Arm AI Chat feasibility prototype behind the existing provider adapter. First prove the native library can be built and safely controlled with conservative memory settings. Do not yet enable GGUF import in the main UI, change the default runtime, or remove LiteRT-LM.

LiteRT-LM remains the lowest-risk default today. The GGUF backend becomes the better user-facing choice only if it loads the user's model and passes the target-device and lifecycle tests without compromising privacy or reliability.
