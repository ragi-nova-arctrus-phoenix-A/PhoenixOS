# Local LLM Runtime Architecture and Integration Status

Last updated: 2026-12-19

## Decision

PhoenixOS now has two provider paths behind the same Local AI chat contract:

- **LiteRT-LM** for user-imported .litertlm bundles.
- **llama.cpp** for user-imported .gguf files.

The provider router keeps the chat UI, conversation retrieval, prompt policy, response formatting and persisted chat sessions shared. It unloads the currently active model before loading a model from another provider. Only one model should be resident at a time.

LiteRT-LM remains the safer baseline until the new native GGUF engine passes compilation and both target-device acceptance checks.

## Implemented in the current development branch

- Pinned the official ggml-org/llama.cpp source as a Git submodule at commit `b8cf501a3b19f7c474770e1af8dc87d58af4f9de`.
- Added an arm64-v8a CMake build integrated into the PhoenixOS app module. It uses NDK 29.0.13113456 and CMake 3.31.6, with the app's existing minSdk 26 preserved.
- Built the native target from the upstream Android binding's JNI sample, adapted to the PhoenixOS Kotlin runtime adapter.
- Disabled OpenMP, llamafile, backend dynamic loading, GGML RPC, CUDA, Vulkan, OpenCL, SYCL, OpenSSL, subprocess support, connect/download tools, embedded UI, server, tools, examples and native test targets. KleidiAI CPU kernels are enabled for arm64.
- Reduced the initial GGUF context window to 2,048 tokens and batch size to 128, with a maximum 384 generated tokens per turn. These are conservative starting values, not final performance claims.
- Added an atomic native cancellation flag checked between prefill batches and token-generation steps. Kotlin cancellation signals the native flag; cancellation latency is bounded by the current native decode operation, not instantaneous.
- Removed explicit system-prompt, user-prompt and formatted-chat logging from the JNI bridge. Native logging is compiled at error-only threshold. Never add conversation text to Android logs.
- Added a bounded GGUF header validator (magic, version and tensor/metadata count limits) before accepting an import. The native loader remains responsible for architecture, tensor and quantisation compatibility.
- Added independent app-private storage slots for one .litertlm and one .gguf model, preserving the historical LiteRT-LM filename for existing installs.
- Added Settings engine selection and a Stop control in Local AI chat.
- Added tests for GGUF header validation, provider selection and dual-format import policy.
- Moved the Local AI chat UI outside a constant-false visibility guard. The previous APK's missing chat screen was caused by the chat content being nested inside `if (false)`; the code correction is present in this branch.

## Native implementation constraints

- The upstream sample uses process-wide native llama.cpp state. PhoenixOS therefore reuses one GGUF runtime instance and serializes all native calls. Do not instantiate multiple active llama.cpp engines.
- The runtime sets the PhoenixOS system prompt immediately after model load and replays it when a conversation is reset.
- Prompt prefill and generation are bounded. Context shifting is inherited from the upstream Android binding and must be exercised on real models before increasing context size.
- The GGUF import limit is 2 GB. Load preflight estimates runtime allocation at 1.5x the file size plus system reserve. Once the model is resident, inference uses a separate 512 MB minimum free-memory reserve (scaled to total RAM) rather than incorrectly counting the full model allocation a second time. These are guardrails, not guarantees against native OOM.
- The current GGUF profile is CPU-only. GPU acceleration is not enabled.
- llama.cpp model loading is a synchronous native operation and cannot be interrupted mid-call by coroutine cancellation. The Settings UI labels this as a cancel request and unloads safely when the native load step returns. Generation cancellation is handled separately between native decode batches and token steps.
- The app still declares no INTERNET permission. Native build options disable GGML RPC and non-CPU backends, OpenSSL, subprocess support, connect/download tools, embedded UI, the server and dynamic backend loading; the Android manifest still declares no INTERNET permission. Keep all model inference local.

## Important correctness fixes made while adapting upstream code

- The upstream sample's user-prompt accounting could advance the context position using the original token count after truncation, and its stop position added the user prompt length twice. PhoenixOS now uses the accepted token count and sets the generation stop position to current position plus the prediction budget.
- Oversized user turns are bounded by the context remaining after the system prompt. The GGUF path preserves the chat-template prefix and the tail containing the latest question instead of truncating away the end of the user's request. Context shifting also adjusts the stop position so the configured generation-token budget is not accidentally extended.
- Native unload now guards partially initialised model/context handles and clears pointers after freeing them.
- Prompt content is never logged by the adapted JNI bridge.

## Current verification status

**Not yet verified.** No Gradle native build, APK build, emulator test or physical-device test has been run for this branch. The native code and Kotlin adapter are implementation work in progress until compiled and tested.

## Required release gates

1. Clone with submodules enabled; verify the exact pinned llama.cpp commit is present.
2. Compile the arm64 native library with the declared NDK and CMake versions.
3. Run all unit tests and instrumentation tests, including the new GGUF parser/provider tests.
4. Verify APK contains only intended arm64 native libraries and measure the APK-size delta.
5. Verify no prompt, system instruction, imported message or generated answer appears in Logcat.
6. Test load, prompt, multi-turn, Stop, unload, reload, switch-to-LiteRT, switch-back-to-GGUF and repeated close cycles.
7. Test multiple GGUF architectures/chat templates and reject unsupported formats with a clear message.
8. Measure model-load peak memory, inference peak memory, first-token latency, token rate, thermal behaviour and low-memory failure recovery.
9. Pass on Lava Blaze 5G (6 GB RAM) and Poco C75 (4 GB RAM), with Poco C75 as the release gate.
10. Verify airplane-mode operation and inspect the merged manifest and native build for outbound network functionality.
11. Keep routine APK artifacts disabled. The approved one-time ARM64 APK build remains a separate release gate.

## Recommendation

Keep both provider paths in the architecture, but do not call GGUF release-ready until the native build and device gates pass. If the 4 GB phone cannot reliably run the chosen GGUF quantisation, retain the provider but show a clear memory/compatibility explanation and recommend a smaller model rather than risking app instability.
