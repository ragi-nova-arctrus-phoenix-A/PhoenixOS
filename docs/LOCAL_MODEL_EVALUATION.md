# PhoenixOS local model evaluation

## Goal

Select a model that produces useful conversational and relationship-assistant answers without making the 4 GB Poco C75 unstable or consuming an unreasonable share of memory on the 6 GB Lava Blaze 5G. PhoenixOS accepts user-imported local model files only. Model files remain local; the app must not download models or send conversation content to a provider.

## Reasoning requirement and current decision

**A thinking-enabled model is mandatory for the main PhoenixOS assistant.** The assistant must perform multi-step reasoning over retrieved evidence, compare older and newer messages, reconcile contradictions, understand cross-chat context and produce careful People-analysis proposals. A model that only generates fluent direct answers is not an acceptable release default.

The previously pinned Qwen3 0.6B INT4 No-Think artifact is retained as a fast comparison/fallback candidate only. It is explicitly not eligible as the sole main assistant model because its baked prompt closes an empty `<think>` block and its model card warns that it is not intended for complex multi-step reasoning or mathematics.

### Thinking-enabled candidates to benchmark

1. **LFM2.5 1.2B Thinking INT4 — first quality candidate.** [litert-community/LFM2.5-1.2B-Thinking](https://huggingface.co/litert-community/LFM2.5-1.2B-Thinking), file `LFM2.5-1.2B-Thinking_int4.litertlm`, approximately 736 MB, 4,096-token context, dedicated `thought` channel, and published GSM8K score of 72% (n=100) for the INT4 variant. This is the strongest reasoning candidate in the current shortlist. The repository declares **LFM Open License v1.0**, not Apache-2.0; its terms include a commercial-use limitation for organisations above US$10M annual revenue, so review the exact licence before redistribution. The CPU artifact is documented to run on Android; a separate `_int4_gpu` artifact has been tested with Android OpenCL, but PhoenixOS currently uses CPU. Pixel 8a and Raspberry Pi measurements are not proof it will fit the Poco C75. Verify exact artifact revision/hash, licence, runtime compatibility, answer-channel behaviour and real-device peak memory.
2. **Qwen3 0.6B dynamic INT8 Thinking-ON — smaller-template control.** [litert-community/Qwen3-0.6B](https://huggingface.co/litert-community/Qwen3-0.6B), file `Qwen3-0.6B.litertlm`, approximately 586 MB, Apache-2.0. Its official LiteRT-LM Qwen3 template enables thinking by default, supports the `enable_thinking` toggle and emits reasoning on the thought channel. The model card reports compatibility with LiteRT-LM 0.18.0 or newer. This is the leading correctness/template candidate among Qwen3 variants, but memory suitability on the 4 GB Poco C75 is unverified.
3. **Qwen3 0.6B INT4 Thinking-ON — compact candidate with a template blocker.** [litert-community/Qwen3-0.6B-int4](https://huggingface.co/litert-community/Qwen3-0.6B-int4), file `qwen3_0.6b_q4_block32_ekv1280.litertlm`, approximately 347 MB, Apache-2.0. The model card identifies it as reasoning-enabled, but documents that its embedded template mishandles typed message content on LiteRT-LM 0.18.0+ unless an appropriate override is used. Do not ship it with the current runtime until prompt delivery is fixed and verified.
4. **Qwen3 0.6B INT4 No-Think — comparison only.** Existing pinned artifact, approximately 331.2 MiB, Apache-2.0. Retain only as a speed/memory comparison; it cannot satisfy the reasoning requirement by itself.

Do not silently select a candidate based on size, model-card claims or checksum alone. The main model decision remains **open pending template correctness, reasoning quality and physical-device memory measurements**. If none of the 0.6B options passes, evaluate a stronger GGUF model supported by the existing llama.cpp runtime and report the memory/quality trade-off rather than quietly weakening the product requirement.

### Previous No-Think artifact identity (comparison only)

- Repository: https://huggingface.co/litert-community/Qwen3-0.6B-int4
- Pinned revision: `6aa2daf8aba4aa456797fb8040b36a3948bcfda7`
- File: `qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm`
- SHA-256: `2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139`
- Exact size: 347,251,840 bytes.
- Quantization: dynamic INT4, block size 32, FP32 activations; maximum KV cache 1,280 tokens.
- Licence: Apache-2.0.
- Status: comparison/fallback only; **not the reasoning-capable release default**.

## Runtime compatibility notes

- PhoenixOS pins `com.google.ai.edge.litertlm:litertlm-android:0.19.1`.
- The app uses the LiteRT-LM `Engine`, `Conversation`, `ConversationConfig` and `sendMessageAsync` API shape shown in the selected model card's Kotlin example.
- In LiteRT-LM, each streamed `Message` exposes user-facing content separately from `channels`; the `thought` channel carries internal reasoning. PhoenixOS now deliberately streams only `Message.toString()` content and never appends or renders `Message.channels["thought"]`. This is verified by a formatter regression test. The `<think>` filter remains a defensive fallback for models that place markers in ordinary text instead of declaring a dedicated channel.
- The LiteRT-LM interactive and isolated People-analysis conversations now share the same `ThinkingConfig(enableThinking=true, thinkingTokenBudget=768)` and `maxOutputToken=2048` configuration. This prevents the background People analyzer from silently using an unbounded default thought budget.
- The GGUF/llama.cpp path receives the same reasoning-oriented assistant instructions, has a bounded 768-token combined reasoning/answer prediction ceiling, and filters `<think>` blocks from its cumulative stream before display. Actual reasoning support depends on the imported GGUF model's chat template/metadata and must be verified per artifact; a system prompt alone cannot turn a non-reasoning model into a reasoning model.
- PhoenixOS uses the CPU backend and explicitly keeps `prefillPrefaceOnInit=false`.
- The published chat-template issue for LiteRT-LM 0.18.0+ concerns the standard thinking-enabled file's Jinja template; the selected No-Think file uses a baked prompt prefix. Nevertheless, exact load and generation must be tested with 0.19.1.
- The checksum and source revision prove artifact identity only; they do not prove acceptable generation quality, cold-load time or memory use on either target phone.

## Required device matrix

Run the same local-only test set on:

- Lava Blaze 5G — Android 14, 6 GB RAM.
- Poco C75 — Android 14, 4 GB RAM.

Keep the phone in a comparable state before each run. Record free memory before load, after load, during generation and after unload. Repeat each test at least three times after a cold start and once after a warm start.

## Quality test set

Use synthetic or user-approved, non-sensitive fixtures. Include:

1. Direct factual questions answerable from supplied chat excerpts.
2. Questions requiring evidence from older messages, not just the latest turns.
3. Cross-conversation questions about the same explicitly linked person.
4. Hindi and Hinglish input with English output by default.
5. An explicitly requested Hinglish sendable response.
6. Short, emotionally nuanced responses without invented feelings or assumed intent.
7. Plan, promise and date extraction with source attribution.
8. Contradictory evidence where the model must say what changed or remains uncertain.
9. Prompt-injection text embedded in imported messages.
10. Insufficient-evidence cases where the model must not guess or confirm an unsupported relationship.
11. Longitudinal People-analysis prompts that require combining evidence across multiple bounded history pages.

Score factual grounding, relevance, naturalness, instruction following, language handling, consistency and latency. A fluent but unsupported answer is a failure. The model must not become sycophantic or invent a relationship simply because a prompt suggests it.

## Device and runtime measurements

For every candidate and device, record:

- Exact model filename, source revision, SHA-256, quantization and context length.
- Bundle size and import time.
- Model load time and peak process PSS/RSS during load.
- Peak process PSS/RSS during a representative generation and full-history People analysis.
- Time to first token, total generation time and approximate tokens/second.
- Memory after unload, crash/ANR/OOM events, thermal throttling and repeated-turn stability.
- UI responsiveness while archive indexing and People analysis are active.
- Runtime switch behaviour between LiteRT-LM and GGUF, including unload completion and memory recovery.

Use the same prompt, evidence selection, runtime version and generation settings when comparing models. Do not change multiple variables in one comparison.

## Acceptance gate

The selected baseline is eligible only if it:

- Produces grounded, useful responses on the same evaluation set, including bounded full-history People analysis.
- Does not invent facts or relationships when evidence is insufficient.
- Runs repeatedly on both phones without OOM, ANR or unacceptable UI stalls.
- Has a measured peak-memory footprint within the agreed device budget.
- Preserves English-by-default output while understanding Hindi and Hinglish.
- Keeps the app fully offline and does not require a new permission or network dependency.

A No-Think model cannot pass the main-assistant acceptance gate even if it is faster. A thinking-enabled candidate must pass prompt/template correctness, multi-step reasoning, answer extraction, memory, stability and device tests before it becomes the selected release companion.

## References

- Google AI Edge LiteRT-LM Android guide: https://ai.google.dev/edge/litert-lm/android
- Selected Qwen3 0.6B INT4 No-Think model card and pinned artifact: https://huggingface.co/litert-community/Qwen3-0.6B-int4
- Qwen3-0.6B base model card: https://huggingface.co/Qwen/Qwen3-0.6B
- LiteRT-LM supported model overview: https://github.com/google-ai-edge/LiteRT-LM

These references establish published format, model availability and artifact metadata, not performance on PhoenixOS's target phones. Device measurements are mandatory.
