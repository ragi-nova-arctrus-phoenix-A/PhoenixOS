# PhoenixOS local model evaluation

## Goal

Select a model that produces useful conversational and relationship-assistant answers without making the 4 GB Poco C75 unstable or consuming an unreasonable share of memory on the 6 GB Lava Blaze 5G. PhoenixOS accepts user-imported local model files only. Model files remain local; the app must not download models or send conversation content to a provider.

## Current selected baseline

The user-selected LiteRT-LM baseline is Qwen3 0.6B INT4 No-Think:

- Repository: https://huggingface.co/litert-community/Qwen3-0.6B-int4
- Pinned revision: `6aa2daf8aba4aa456797fb8040b36a3948bcfda7`
- File: `qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm`
- SHA-256: `2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139`
- Exact size: 347,251,840 bytes (about 331.2 MiB)
- Quantization: dynamic INT4, block size 32, FP32 activations.
- Context/cache: maximum KV cache length 1,280 tokens; prefill signatures 8, 64, 128, 256, 512 and 1,024.
- Licence: Apache-2.0.
- Runtime: LiteRT-LM 0.19.1 in PhoenixOS, CPU backend.

This is the explicitly selected lower-footprint, direct-answer variant. Its prompt format is baked into the artifact and closes an empty `<think>` block. The model card notes that it is faster and shorter-answer oriented but less suitable for complex multi-step reasoning or mathematics than the thinking-enabled Qwen3 file. This limitation is important for People analysis: evaluate older-history retrieval, cross-chat synthesis, evidence discipline and uncertain-relationship handling with realistic non-sensitive fixtures. Do not silently switch to another artifact if the No-Think model is weak on a task.

The model card shows a CPU peak RSS around 1.03 GB for this file on a Samsung Galaxy S26. That is a reference measurement only, not a forecast for the Lava Blaze 5G or Poco C75. Published bundle size is not a substitute for device memory measurements.

## Other candidates and trade-offs

| Candidate | Published bundle | Status |
|---|---:|---|
| Qwen3 0.6B INT4 No-Think | 347,251,840 bytes | Selected baseline; must pass real-device and People-analysis quality tests |
| Qwen3 0.6B INT4 thinking-enabled | about 347 MB | Comparison candidate only; different baked prompt behaviour and greater reasoning potential |
| Qwen3 0.6B standard dynamic INT8 | 613,722,264 bytes | Earlier alternative, not the selected release companion |
| Gemma 3 1B IT, 4-bit QAT | about 584 MB for the `.litertlm` bundle | Possible quality challenger only after confirming exact runtime support, device memory and Google's Gemma terms |

Do not infer safe operation from parameter count or file size. Runtime allocations, KV cache/context length, native backend, Android process pressure and model implementation affect peak memory. Gemma weights are gated behind Google's Gemma terms; confirm the licence and distribution conditions before packaging or redistributing any model.

## Runtime compatibility notes

- PhoenixOS pins `com.google.ai.edge.litertlm:litertlm-android:0.19.1`.
- The app uses the LiteRT-LM `Engine`, `Conversation`, `ConversationConfig` and `sendMessageAsync` API shape shown in the selected model card's Kotlin example.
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

If the No-Think baseline is not capable enough for People analysis, benchmark the thinking-enabled or larger candidate separately and report the memory/quality trade-off. Do not silently substitute it or remove the working baseline.

## References

- Google AI Edge LiteRT-LM Android guide: https://ai.google.dev/edge/litert-lm/android
- Selected Qwen3 0.6B INT4 No-Think model card and pinned artifact: https://huggingface.co/litert-community/Qwen3-0.6B-int4
- Qwen3-0.6B base model card: https://huggingface.co/Qwen/Qwen3-0.6B
- LiteRT-LM supported model overview: https://github.com/google-ai-edge/LiteRT-LM

These references establish published format, model availability and artifact metadata, not performance on PhoenixOS's target phones. Device measurements are mandatory.
