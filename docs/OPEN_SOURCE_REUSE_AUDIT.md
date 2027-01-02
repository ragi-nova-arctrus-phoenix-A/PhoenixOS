# Open-source reuse and compatibility audit

Last reviewed: 2027-01-02

This document records upstream code reviewed for possible reuse in PhoenixOS. A
project being public or popular is not sufficient reason to import it: code must
fit the existing Android architecture, build toolchain, offline boundary,
licensing and data-provenance requirements.

## Adopted adaptation

### Llamatik — local RAG MMR retrieval

- Upstream: https://github.com/llamatik/Llamatik
- Reviewed revision: `3f2b66d25c73d81b96f4cfa1db70f600a5cbe66c`
- Source: `sdk/src/commonMain/kotlin/com/llamatik/sdk/rag/VectorStore.kt`
- Licence: MIT; copyright notice and licence text are retained in
  `third_party/licenses/LLAMATIK-MIT.txt`.
- Adaptation: the maximal-marginal-relevance (MMR) reranking pattern is adapted
  for PhoenixOS People-memory selection. The upstream implementation uses
  embedding cosine similarity and vector candidates; PhoenixOS currently has
  lexical memory terms on this path, so the adaptation uses token-set cosine
  relevance and Jaccard redundancy. It keeps confirmed user facts in a higher
  priority tier and uses DAO order as a deterministic final tie-breaker.
- No Llamatik dependency, runtime, networking, web tools, model downloader,
  proprietary asset, or branding is imported.

## Reviewed but not imported wholesale

### Hermes Agent

- Upstream: https://github.com/NousResearch/hermes-agent
- Licence: MIT.
- Useful patterns: separated turn phases, bounded iteration/repetition guardrails,
  explicit cancellation, context-compaction commit fences and memory flush before
  context loss.
- Not directly portable: the primary agent loop is Python and the repository
  includes terminal, browser, remote provider, gateway and plugin surfaces that
  are outside PhoenixOS's Android-only local trust boundary. Port small, isolated
  algorithms only when a corresponding Android use case exists.

### Llamatik SDK / Agent Platform

- Upstream: https://github.com/llamatik/Llamatik
- Licence: MIT for source code; brand assets and selected third-party assets are
  separately excluded.
- Useful patterns: typed agent events, explicit tool registries, workflow steps,
  and MMR retrieval.
- Not imported wholesale: its current SDK toolchain targets Kotlin/JVM 21 and
  newer Kotlin/Android Gradle versions than PhoenixOS's pinned JDK 17 toolchain.
  Its platform module includes HTTP/web-search functionality. Its simple
  persistent-memory example serializes a limited role/content transcript and
  does not preserve PhoenixOS's evidence provenance, corrections or Room
  lifecycle. PhoenixOS keeps its own model/runtime and database architecture.

### Letta, Graphiti, Mem0 and LangGraph

- Reviewed as architectural references for stateful agents, temporal knowledge
  graphs, memory extraction/reconciliation and human-in-the-loop workflows.
- Their main implementations or deployment paths are predominantly server,
  Python, TypeScript or service-oriented. No remote database, cloud inference,
  API key, hosted memory service or framework dependency is approved for
  PhoenixOS. Port individual data structures/algorithms only after an Android
  implementation and migration review.

### Google AI Edge Gallery

- Upstream: https://github.com/google-ai-edge/gallery
- Reviewed revision: `8f9a716bf518fd67a0dc288293e71fbc55cdb625`.
- Licence: Apache-2.0.
- Useful as an authoritative Android on-device inference and model interaction
  reference. Its `SensitiveDataGuard` demonstrates fail-closed, per-conversation
  consent, serialized permission decisions, and re-consent before sensitive data
  is shared with third-party skills. Its typed dispatcher and execution-context
  attachment are useful references for PhoenixOS's future in-process capability
  registry.
- Do not import its MCP, remote skill, web search/fetch, JavaScript execution or
  external URL loading paths. Existing PhoenixOS LiteRT-LM integration is
  retained; do not copy UI or model-management flows without checking their
  compatibility with PhoenixOS's user-import-only model policy.

## Reuse rules

1. Verify the exact source revision and licence before copying or adapting code.
2. Keep required copyright and licence notices with adapted source.
3. Prefer small pure Kotlin algorithms over wholesale framework imports.
4. Do not import remote execution, terminal, browser, cloud memory, analytics,
   auto-download or outbound message features.
5. Preserve source attribution for imported-message evidence and user corrections.
6. Run the focused unit tests and the controlled test-only workflow after each
   meaningful adaptation. A green run on an earlier commit does not verify a
   later adaptation.
