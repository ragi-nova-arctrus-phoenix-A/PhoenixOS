# PhoenixOS local model evaluation

## Goal

Select a model that produces noticeably better conversational and relationship-assistant answers without making the 4 GB Poco C75 unstable or consuming an unreasonable share of memory on the 6 GB Lava Blaze 5G. The current runtime is LiteRT-LM on CPU and accepts user-imported `.litertlm` files. Model files remain local; PhoenixOS must not download models or send conversation content to a provider.

## Candidates

| Candidate | Published LiteRT-LM bundle | Role in evaluation |
|---|---:|---|
| Qwen3-0.6B | about 0.6 GB | Existing baseline; keep as the fallback until a replacement passes both devices |
| Gemma 3 1B IT, 4-bit QAT | about 584 MB for the `.litertlm` bundle (about 555 MB for the `.task` file) | First challenger: larger parameter count; test whether its response quality is better without a higher measured peak-RAM cost |

The published bundle size is not a RAM measurement. The LiteRT Community model card reports roughly 1,009 MB CPU RSS for a 2,048-token dynamic-int4 QAT configuration on a Samsung S24 Ultra; this is a reference point only, not a forecast for the Lava or Poco. Runtime allocations, KV cache/context length, native backend, Android process pressure and model implementation affect peak memory. Do not infer safe operation from parameter count or file size. Gemma 3 weights are gated behind acceptance of Google's Gemma terms; confirm the license and distribution conditions before packaging or redistributing any model.

## Exact current LiteRT-LM baseline

The release candidate is pinned to the official LiteRT Community conversion, not an unversioned model filename:

- Repository: https://huggingface.co/litert-community/Qwen3-0.6B
- File: Qwen3-0.6B.litertlm
- Revision: e6687177e00897731e7716267eebd4eba0dde7c2
- SHA-256: c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108
- Size: 613,722,264 bytes (approximately 586 MiB)
- Quantization/context: dynamic INT8 weights, float KV cache, 4,096-token published context
- License: Apache-2.0
- Runtime: LiteRT-LM 0.19.1 in PhoenixOS; the model card lists 0.18.0 as the minimum compatible runtime.

The model card documents a chat-template failure if prefillPrefaceOnInit is enabled while the initial message list is empty. PhoenixOS explicitly sets prefillPrefaceOnInit=false. The checksum and revision pin prove artifact identity only; they do not prove acceptable generation quality, cold-load time or memory use on either target phone. Those still require the exact file and APK to be tested on the Lava Blaze 5G and POCO C75.

## Required device matrix

Run the same local-only test set on:

- Lava Blaze 5G — Android 14, 6 GB RAM.
- Poco C75 — 4 GB RAM.

Keep the phone in a comparable state before each run. Record free memory before load, after load, during generation and after unload. Repeat each test at least three times after a cold start and once after a warm start.

## Quality test set

Use synthetic or user-approved, non-sensitive fixtures. Include:

1. Direct factual questions answerable from supplied chat excerpts.
2. Questions requiring evidence from older messages, not just the latest turns.
3. Cross-conversation questions about the same explicitly linked person.
4. Hindi and Hinglish input with English output by default.
5. Explicit Hinglish reply drafting on request.
6. Short, emotionally nuanced reply drafting without invented feelings.
7. Plan, promise and date extraction with source attribution.
8. Contradictory evidence where the model must say what changed or remains uncertain.
9. Prompt-injection text embedded in imported messages.
10. Insufficient-evidence cases where the model must not guess.

Score factual grounding, relevance, naturalness, instruction following, language handling, consistency and latency. A fluent but unsupported answer is a failure.

## Device and runtime measurements

For every candidate and device, record:

- Exact model filename, source revision, quantization and context length.
- Bundle size and import time.
- Model load time and peak process PSS/RSS during load.
- Peak process PSS/RSS during a representative generation.
- Time to first token, total generation time and approximate tokens/second.
- Memory after unload, crash/ANR/OOM events, thermal throttling and repeated-turn stability.
- UI responsiveness while archive indexing and People analysis are active.

Use the same prompt, evidence selection, runtime version and generation settings when comparing models. Do not change multiple variables in one comparison.

## Acceptance gate

A replacement is eligible only if it:

- Produces a clear quality improvement on the same evaluation set.
- Runs repeatedly on both phones without OOM, ANR or unacceptable UI stalls.
- Has a measured peak-memory footprint no worse than the agreed device budget.
- Preserves English-by-default output while understanding Hindi and Hinglish.
- Keeps the app fully offline and does not require a new permission or network dependency.

If the larger model improves answer quality but fails the Poco C75 memory gate, keep the smaller model as the default and consider a user-selectable model choice only if both remain stable. Do not silently switch models or remove the working baseline.

## References

- Google AI Edge LiteRT-LM Android guide: https://developers.google.com/edge/litert-lm/android
- LiteRT Community Gemma 3 1B IT model card and benchmark table: https://huggingface.co/litert-community/Gemma3-1B-IT
- Qwen3-0.6B base model card: https://huggingface.co/Qwen/Qwen3-0.6B
- Qwen3-0.6B LiteRT-LM conversion and pinned artifact: https://huggingface.co/litert-community/Qwen3-0.6B
- LiteRT-LM supported model overview: https://chromium.googlesource.com/external/github.com/google-ai-edge/LiteRT-LM/

These references establish published format/model availability and bundle sizes, not performance on PhoenixOS's target phones. Device measurements are mandatory.
