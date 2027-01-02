# Current verification correction — 2027-01-02

- PR #256 (`work/explicit-mention-matching-foundation-2026-12-29`) remains open and draft, stacked on PR #254. The latest code head `2f0cf188120204cfaf6f1a88b5b3a69ef108190f` is mergeable against its current base.
- The earlier 2026-12-29 note below saying run #52547110568 was still running is superseded: the run has now completed successfully. All 13 workflow steps passed, including ARM64 GGUF native compilation, checksum-verified sherpa-onnx fetch, merged-manifest/local-only policy checks, Kotlin unit tests, instrumentation-source compilation, emulator instrumentation, and release/model-delivery checker syntax validation.
- The run was test-only. It did not build a release APK or publish a model/release artifact. Emulator tests do not replace physical-device validation.
- Reviewed the mention scan pagination against the DAO query: `contactMessagesPage` orders by `receivedAt DESC, id DESC`, and the integration advances both cursor fields from the last row, so equal-timestamp messages are not skipped.
- The feature remains intentionally limited to exact, unambiguous name/confirmed-alias references in incoming messages authored by the selected person. It is not relationship evidence and does not create map edges. Results are recomputed on profile open; persistence/reviewable relationship integration remains future work pending migration and provenance design.
- No schema migration, new dependency, network capability, model inference, release APK, model package, or physical-device acceptance was added in this verification update.

Historical 2026-12-29 snapshots below are retained as originally recorded; this entry supersedes only their stale run-status statements.

# Current consolidated status — 2027-01-02

> This is the live project snapshot. Historical work logs remain below and are intentionally preserved. A green run on an earlier head does not verify later code changes.

## Current integration and stacked feature work

- Consolidated candidate: [PR #247](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/pull/247), branch `integration/phoenixos-safe-union-2026-12-21`, based on `main`. It is open, non-draft and GitHub currently reports mergeable=true; current head `1964da5eeae1a63acd7e16b32024ee5408c1cbb2`, 172 commits and 131 changed files. This is not a final release sign-off. Recheck branch-protection/review requirements before any merge; do not bypass them.
- Follow-on feature stack is separate from PR #247 and currently includes open PRs #249–#256. The dependency chain runs #249 → #250 → #251 → #252 → #253 → #254, with #255 and #256 based on #254. PR #255 is non-draft; PR #256 remains draft. All are unmerged. Keep stack order intact and do not merge a child ahead of its parent.
- PR #256 integrates exact, conservative person-name/confirmed-alias references into People profiles. Baseline test-only run [#52547110568](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/52547110568) passed all 13 steps on the pre-optimization code head.
- A follow-up optimisation compiles mention aliases and Unicode-boundary regexes once per profile scan and reuses the matcher across 250-message pages. The new regression test checks reuse across pages and preserves each message's ID, conversation key and author attribution. Current code head before the documentation-only update: `c45dc5e89a06f27357934b3ad6f2a0f1fae2f65d`; test-only run [#935](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53283846370) is pending. Do not mark the optimisation verified until all jobs pass. The subsequent checklist/PR-description commit is documentation-only and excluded from CI path filters.
- The successful baseline test workflow compiles ARM64 GGUF native code, fetches the checksum-verified sherpa-onnx runtime, checks the merged manifest and strict local-only policy, runs Kotlin unit tests, compiles instrumentation tests, runs emulator instrumentation and validates release/model-delivery checker syntax. Test-only workflow does not publish a release APK or model artifact.
- The relationship evidence and focal-map batch (#254) preserves evidence author/conversation attribution, fixes the old global first-64-contact false negative by scoping identity validation to the bounded evidence page, and emphasises the selected person plus confirmed neighbours. It does not infer message recipients or turn group membership into relationships.
- Mention evidence remains deliberately separate from relationship evidence: exact references are shown as references, not relationship edges; ambiguous aliases, self-mentions, fuzzy matches and substring matches are rejected. No mention creates or confirms a relationship. Results are currently derived on profile open, not persisted in a dedicated table.
- PR #250 records the Hermes-led agent adoption plan and memory correctness work. Continue adopting only Android-safe, local capabilities after auditing the existing architecture; do not introduce remote execution, terminal access, unsafe plugins or cloud message processing.

## Product and release requirements still open

- PhoenixOS remains Android-only, local/offline and privacy-focused. No active INTERNET permission, cloud inference, telemetry, automatic model download or automatic message sending is acceptable.
- The main assistant must use a thinking-enabled model. Qwen3 0.6B INT4 No-Think is comparison/fallback only and is not acceptable as the sole release model. The thinking-enabled candidate decision remains open pending exact artifact/template verification, reasoning-quality evaluation and device-memory testing.
- Both GGUF and LiteRT-LM remain supported. Model weights stay outside the APK and are imported by the user; no automatic download or bundled model weights.
- Whisper Tiny multilingual int8 ZIP remains a separately imported companion pack pinned to `csukuangfj/sherpa-onnx-whisper-tiny` revision `65176e2deb88badc814a94058666cadccc29b61c`, with pinned file integrity and licence notice.
- Telegram remains contacts-only and excluded from AI analysis. Instagram/Meta and WhatsApp chat imports remain supported. Imports are cumulative; full-history work must remain bounded, resumable and evidence-linked.
- English remains the default assistant language; Hindi/Hinglish can be understood, and Hinglish output is used only when explicitly requested for a sendable response.
- Backup/restore and app lock remain suspended. No privacy tagline is added. No release APK or model delivery bundle is to be generated without explicit user approval.
- Physical-device acceptance remains outstanding on Lava Blaze 5G (Android 14 / 6 GB) and Poco C75 (4 GB): imports, People analysis, model switching, reasoning quality, cancellation, repeated load/unload, memory pressure, leaks and UI stability.
- Final exact phoenix icon artwork still requires the original image to be re-uploaded for verification.

- PR #255 has a separate hardening follow-up: the `@alias` detector now rejects tokens embedded in email-like text and refuses evidence without a conversation key. Regression coverage was added; test-only run [#937](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53283987742) is pending on the code head.
- PRs #255 and #256 both modify `.github/workflows/test-only.yml`. When consolidating the sibling branches, preserve both branch allowlist entries and both sets of source/test path filters to avoid a workflow-file merge conflict.
## Current next actions

1. Complete and inspect run #935 on the compiled mention matcher follow-up; fix any failures before marking PR #256 verified.
2. Continue the People Intelligence stack in dependency order, then review the full stack against PR #247 before consolidation. Keep master checklist history append-only.
3. Audit the existing database schema/migrations before designing persistent mention evidence or any further memory/relationship tables.
4. Resolve the thinking-enabled model candidate and complete physical-device acceptance before release readiness.
5. Recheck PR #247 branch protection/review status and ensure every child PR is either integrated or deliberately excluded; do not bypass required approvals.

## Work log — 2026-12-26

- Updated the physical-device plan for both LiteRT-LM and GGUF, repeated load/unload, cancellation, memory pressure, offline import, cumulative archive analysis and evidence-confirmed relationships.
- Inspected the active main ruleset and identified the precise review requirements blocking PR #247. Branch-protection details are not available through the integration, but the active repository ruleset is readable.
- Compared changed-path sets for PRs #189, #201, #202 and #224–#246 against the consolidated candidate. No unique paths remain except `ReplySuggestionsCard.kt` in #245/#246, which is intentionally excluded.
- Inspected the UI work described in PR #246 against the candidate: compact People profiles with expandable “More about” details, evidence-backed empty states and unconfirmed suggestions, Aurora glass surfaces, Map/List relationship presentation and confirmed-only map links are present in the candidate. The Aurora surface deliberately avoids blur, shaders and continuous animation.
- Recovered the latest explicit model decision from prior project work: Qwen3 0.6B INT4 No-Think. Found the existing delivery script and documentation incorrectly pinned to standard INT8 Qwen3; updated the delivery contract, verifier and physical-device plan to the exact INT4 artifact, revision, size and SHA-256.
- Removed documentation-only paths from the test-only workflow filter so checklist, README, feature inventory, device-plan and model-contract edits do not consume another full Android CI run. Code, tests, native runtime, model-verifier script and workflow changes still trigger verification.
- Commit `8c67fd3bfaf86d2b7cd30b6b39c2d888ca4d8969` updated the delivery verifier, model contract, device plan, master checklist and CI path filters. Follow-up commit `732fad6f178ff3cf395f10af75a386f6190114a2` records the exact model source revision in the verifier and triggered run #890.
- No release APK, model weights or downloadable artifact was generated.


1. Re-polled run #887 and inspected every job step; all passed. No release APK or artifact was generated.
2. Confirmed PR #247 head `b1329a1`, 112 commits ahead/zero behind, 129 changed files. GitHub reports mergeable=true but mergeable_state=blocked. PR has no submitted reviews; branch protection endpoint returned an access-denied response, so the exact blocker remains to be identified through available GitHub UI/API signals.
3. Rewrote the PR description to remove stale contradictory CI claims and record the current implementation, validation, product decisions and remaining release gates.
4. Updated the current status at the top of this master checklist. All older historical records remain below unchanged.

- Consolidated candidate: [PR #247](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/pull/247), branch `integration/phoenixos-safe-union-2026-12-21`, based on `main`. Current head: `b1329a1233e9c132d7fc3726ceea1a4648e60532`; 112 commits ahead of `main`, zero behind, 129 changed files. Latest test-only run #887 passed all workflow steps. PR remains open pending merge-state/branch-protection resolution and final integration review.
- Chat-first cleanup: removed three permanently disabled UI branches (redundant setup hero, manual context selector and Explore tiles), removed reply-suggestion UI and obsolete callbacks/state/helpers. The main screen is a normal multi-turn chat, defaults to all linked conversations, and offers a visible focused-person scope with a “Use all chats” reset.
- Chat visibility instrumentation scrolls to the prompt, checks the no-model first-run state and asserts that reply suggestions are absent. Workspace loading has an explicit error/retry surface and disables chat input/send after a load failure; blank exception messages receive a safe fallback.
- Whisper Tiny ZIP installer now enforces exactly five approved root-level entries, rejects nested/unexpected/duplicate entries and excessive entry counts, and has regression tests for malformed archives.
- Latest full test-only run #885 on commit `3c3d3efdef48eb71bcd4738684141fa9d63450ab`: ARM64 GGUF native compilation, sherpa-onnx checksum verification, merged-manifest local-only enforcement, all Kotlin unit tests, instrumentation-source compilation and all 29 emulator instrumentation tests passed (29/29). The workflow still concluded failure because `scripts/verify-gguf-runtime-source.sh` used a literal substring check that treated the app manifest's intentional `tools:node="remove"` INTERNET permission-removal directives as an active INTERNET request. This is a checker false positive, not evidence that the manifest grants network access. Commit `7ff85af20ddf4c750184c535bae5507cb5d13df2` changes the checker to parse XML and honor the removal directive; the workflow path filter is being updated to rerun this policy check whenever that checker changes.
- CI gap found during this pass: `.github/workflows/test-only.yml` path filters did not include `DurableAnalysisQueueDaoTest.kt`, so test-only changes to that instrumentation file alone would not trigger the workflow. The filter is being corrected and the next run will verify the corrected queue test on the new head.
- No release APK has been built or uploaded. Test-only instrumentation creates ephemeral debug/test APKs on the emulator; it does not build a release APK or publish artifacts. The one-time release workflow remains separately gated by `[phoenixos-one-time-apk]`.

## Work log — 2026-12-25

1. Re-polled test-only run #885 (`51643537558`) on head `3c3d3ef`. Native ARM64 compilation, checksum verification, strict manifest check, Kotlin unit tests, instrumentation compilation and the emulator suite all passed. The emulator executed 29 tests with zero failures.
2. Retrieved the failing unit-tests job log and isolated the sole failure to the final static source-policy script, not Android compilation or tests. `verify-gguf-runtime-source.sh` searched for the literal INTERNET permission string, which is also present in the app manifest's `tools:node="remove"` directives. The script therefore rejected the intended removal rule.
3. Commit `7ff85af20ddf4c750184c535bae5507cb5d13df2` updates the source checker to parse XML, reject only active INTERNET declarations, and require the explicit removal directive. This preserves the local-only guard while avoiding the false positive.
4. Updated the test-only workflow path filter so edits to `scripts/verify-gguf-runtime-source.sh` trigger verification. A fresh run on the corrected head is required before PR #247 can be marked ready or merged.
5. No release APK, model weights, or downloadable artifact was generated. Physical-device testing and exact external model-package verification remain outstanding.

## Work log — 2026-12-24

1. Rechecked PR #247 metadata and CI run #882 rather than relying on the stale PR description. Confirmed PR open/draft, 105 commits, 129 changed files; no merge has been performed.
2. Retrieved the completed emulator job log. Confirmed 28/29 instrumentation tests passed; only `DurableAnalysisQueueDaoTest.failedWorkBacksOffAndDoesNotStarveOtherConversationsOrPeople` failed. All preceding native, checksum, manifest, Kotlin unit and instrumentation compile steps passed.
3. Inspected `ArchiveDao.kt` queue ordering. The observed `person-c` item was older queued work, so the test must finish that item's full 20-message paging before asserting that newly queued person-d work rotates behind person-e.
4. Commit `f147aeb369330c4838f9d798a804a6ead169cffb` made an incomplete test reorder: it removed the person-c final-page completion block while leaving only its comment. The subsequent emulator failure exposed the mistake; no production DAO behavior was changed.
5. Commit `3ac87b9aae6779b2c2e9a05dbe8abd308b1eaf79` restores the person-c final-page context assertions and calls `completePersonModelInsightWork` before creating/checking the person-d/person-e fairness scenario. Fresh emulator verification is pending.
6. Found that the test-only workflow path filter omitted the durable queue instrumentation test. Correcting the filter is part of this batch so future test-only edits reliably run CI.

## Product behaviour and user effort

- The home destination is a chat-first assistant. Importing is available from Chat; model selection/import is available in Settings. The user should not have to configure manual context selectors, build People cards, run analysis commands or understand model internals.
- Imports trigger cumulative archive indexing, identity organisation and evidence-backed People analysis in the background. Full linked incoming histories are processed through durable bounded message-ID pages, not a fixed last-12/last-24 sample.
- Exact unambiguous phone/email matches may be linked automatically. Name-only or conflicting identity/relationship claims remain reviewable and require confirmation.
- GGUF and LiteRT-LM remain supported as separate user-imported model formats. Only one heavy runtime should be resident at a time; shutdown, cancellation and post-load memory reserve protections remain release gates.
- Model weights are not bundled into the APK and are never downloaded automatically. AI processing stays on-device; no conversation content is sent to cloud services.

## Current release gates

- Verify the supported Compose assertion and workspace-load error/retry regression in the full test-only suite on the current branch head. Do not count cancelled or superseded runs.
- Verify fresh database creation and migrations, source deletion, evidence cleanup, durable queue retry/fairness and startup recovery on the current head.
- Stress-test GGUF and LiteRT-LM load, generate, cancel, unload, switch and low-memory behaviour. Profile repeated use for leaks and stale native/runtime resources.
- Complete real import and UI checks on Lava Blaze 5G (Android 14 / 6 GB RAM) and POCO C75 (4 GB RAM).
- Verify the separate Qwen3-0.6B LiteRT-LM file and multilingual Whisper Tiny int8 ZIP for exact compatibility, licence, hashes, integrity and offline import. Keep both outside the APK.
- Re-upload and verify the exact user-supplied purple phoenix icon artwork; the currently tracked art is an earlier placeholder.
- Telegram remains contacts-only and excluded from AI analysis. Backup/restore remains suspended indefinitely; app lock remains paused; Discord remains out of scope.

---

# PhoenixOS Master Project Checklist

> **Source of truth:** This is the canonical, version-controlled project checklist. Progress reports and future chat handoffs must use this file rather than abbreviated or reconstructed lists.
>
> **Update rule:** Update this checklist in the same work stream as the implementation it tracks. Mark an item `[x]` only when the implementation exists and the relevant verification has passed. Use `[~]` for partial implementation or implementation awaiting required verification. Keep `[ ]` for pending work. Never infer completion from code presence alone.
>
> **Status legend:** `[x]` implemented and verified; `[~]` partial / awaiting verification; `[ ]` pending or not verified; `[D]` deferred indefinitely by explicit product direction and excluded from active implementation.

## 1. Core app experience, navigation and visual design

### Main structure
- [x] Collapsible navigation drawer foundation
- [x] Local AI landing screen and initial workspace
- [~] User-first AI experience: PhoenixOS automatically imports, creates provisional People cards, performs safe exact phone/email matching, indexes and analyses histories in the background, and maintains evidence. Users are never expected to understand model formats, queues, tokens or manual tagging; only genuinely ambiguous identity/relationship decisions require confirmation.
- [~] Model setup is non-technical: detect compatible file format automatically, prefer/load an already imported model when memory gates allow, and explain the one-time model-file selection in plain language. No auto-download or cloud inference.
- [~] Guided Local AI setup checklist for imported history, linked people and loaded local model (PR #132 adds state-driven next steps; CI/device test-only verification passed; device verification pending)
- [x] Tile-based navigation between major sections
- [x] Appearance settings foundation
- [~] Final navigation structure and transitions (PR #197 replaces bottom tabs with the agreed ChatGPT-style side drawer; destination transitions remain animated; responsive/device verification pending)
- [~] Natural multi-turn Local AI conversation interface (PR #197 replaces the reply-card workflow with an ongoing local-model chat; transcript persistence and model-context rehydration are implemented and test-only CI passed; device verification pending)
- [~] Unified Aurora Dark × Glassmorphism visual language across screens (shared violet/cyan/plum palette, translucent surfaces, layered dark backdrop and rounded component shapes added in PR #197; CI and device visual verification pending)
- [~] Shared animated section introductions and Aurora theme roles across People, Relationship Map, Chat, Communication Profile and Settings; global cards use translucent surfaces and shared rounded shapes; top bar is translucent and section titles remain animated (test-only run `50077889203` passed unit tests and instrumentation-source compilation; device verification pending)
- [~] Local AI home now uses the chat-first Aurora surface, simplified assistant copy, optional context controls and a persistent multi-turn chat; workspace loading/error states remain explicit (test-only run `50077889203` passed unit tests and instrumentation-source compilation; device verification pending)
- [~] Local AI workspace destinations now use icon-led translucent navigation tiles with clearer tap affordance; People manager has an animated first-person empty state, and Conversation Archive has animated loading/empty states with archive rows withheld until loading completes (CI and device test-only verification passed; device verification pending)
- [~] Relationship Map selected-person detail panel now enters/exits with a fade-and-expand transition and animates its content-size changes; selected-profile details remain limited to confirmed neighbours and retain direct profile navigation (CI and device test-only verification passed; device verification pending)
- [~] People profile dialog now animates content-size changes as its evidence, contact details and message sections expand or filter; profile summary stat tiles animate sizing changes while preserving the existing profile navigation and confirmation boundaries (CI and device test-only verification passed; device verification pending)
- [~] Full coordinated UI redesign to match approved option 4 (Aurora Dark × Glassmorphism: violet/cyan/plum accents, layered dark surfaces, translucent section cards, side-drawer navigation and removal of privacy-marketing copy; PR #197 first coordinated pass committed, full-screen visual/device acceptance pending)
- [~] Consistent navigation behaviour on phone and larger screens (side drawer is now the primary navigation; large-screen layout and device acceptance remain pending)

### Main screens
- [~] Local AI — primary home and conversation workspace (PR #197 makes the multi-turn conversation the main surface, collapses source inspection, removes redundant setup/promo panels, and keeps chat available without an imported context; final device visual test-only verification passed; device verification pending)
- [x] People — identities and linked participants
- [x] Relationship Map — interactive network
- [x] Chat — imported conversations and archive (renamed from Conversations)
- [x] Communication Profile — communication and writing-style intelligence
- [x] Settings — appearance, local model, integrations and data controls

### Branding and appearance
- [~] Current repository phoenix artwork is an earlier concept placeholder, not the exact purple icon later supplied on 2026-12-17; re-upload and commit the exact original before the final icon pass
- [~] Launcher resource names, adaptive and round variants exist; exact artwork and installed-icon verification on a target device remain pending
- [x] Adaptive icon variants
- [x] Round icon variant
- [x] Branded Android 12+ splash theme and pre-Android 12 launch background added
- [~] Dark theme (Aurora Dark palette and layered translucent surfaces implemented; visual acceptance on target devices pending)
- [~] Light theme (theme-aware light palette and Follow device/Dark/Light setting implemented; visual acceptance pending)
- [~] Follow-system appearance (setting is implemented; device verification pending)
- [~] Typography and spacing consistency (shared shape system, consistent section spacing and typography hierarchy applied to the main navigation surfaces; app-wide visual audit pending)
- [x] Correct image cropping and sharpness (square phoenix artwork preview checked)
- [~] Polished icons and component styling (drawer icons, selected states, shared shapes and translucent surfaces updated; launcher/icon artwork and full app audit pending)
- [~] Purposeful animations and transitions (destination-level AnimatedContent transitions, animated onboarding, section introductions, map selection and profile/People interactions; device visual acceptance pending)
- [~] Reduced-motion support (Compose animations use the Android animation-duration scale; explicit accessibility acceptance remains pending)
- [~] Accessibility and touch-target checks (relationship map now exposes a screen-reader summary and labelled zoom controls; full app-wide audit remains pending)
- [~] Relationship map visual semantics: remove spokes that visually implied unconfirmed user-to-person relationships; render layout rings, confirmed person-to-person edges only, improve centre text contrast, and explain the distinction to screen readers (regression test added; device test-only verification passed; device verification pending)
- [x] One-time Local AI welcome/onboarding card with import, model setup and People steps
- [~] First-run explanation and connector capability disclosures added; permission/accessibility wording audit pending

## 2. People, identities and relationship intelligence

### Identity management
- [x] Persistent identity database foundation
- [x] Create people manually
- [x] Link sender labels from imported conversations
- [~] Suggest contact-to-chat matches from imported phone numbers with explicit user confirmation (PR #109; CI/device test-only verification passed; device verification pending)
- [x] Rename people
- [x] Unlink sender labels
- [x] Prevent fuzzy/name-only automatic identity merging
- [x] Automatically create provisional People cards for usable imported senders
- [x] Automatically attach only unique exact phone/email matches to one saved person
- [x] Self-identity filtering foundation
- [ ] Verify self-exclusion across every relevant screen and analysis
- [~] Identity correction tools include rename, explicit sender linking/unlinking, profile deletion and avatar changes; broader cross-export correction audit pending
- [~] Explicit participant-overlap matching and phone-number suggestions exist without automatic merging; edge-case validation across differently named exports pending

### Profiles and avatars
- [x] People profile foundation
- [x] Offline avatar placeholders
- [~] Import contacts from a user-selected vCard (.vcf) address-book export (PR #108 adds local vCard import; device test-only verification passed; device verification pending)
- [D] Personal-photo upload is not part of the agreed first-release avatar scope; offline changeable avatar placeholders are implemented
- [x] Choose and change an offline avatar placeholder from the People profile controls
- [~] Reset avatar (reset-to-default action added in PR #103; test-only verification passed; device verification pending)
- [x] Individual relationship profiles
- [~] Detailed per-person timelines (profile message history now groups entries by local calendar day; richer event-level timeline remains pending)
- [~] Use a one-row lookahead for accurate profile-history has-more state and reject stale pagination results after profile switches (PRs #89/#90; consolidated test-only run `49897695573` passed; physical-device test-only verification passed; device verification pending).
- [~] People profiles show paginated message history, day grouping, platform/source provenance, search and confirmed-neighbour links; richer event-level summaries remain future work
- [~] Filter full linked-history search by imported platform (PR #131 adds platform chips and SQL-level filtering before pagination; test-only CI passed; physical-device test-only verification passed; device verification pending)
- [~] Show original platform alongside each message in the person timeline (PR #133 adds platform provenance to timeline previews; CI/device test-only verification passed; device verification pending)
- [~] Summarize imported source-file coverage by platform on each People profile (PR #134 adds deduplicated platform coverage counts; CI/device test-only verification passed; device verification pending)
- [~] Show deduplicated exported-message totals and latest import date per platform in People profiles (PR #142 extends source coverage without presenting import dates as interaction activity; CI/device test-only verification passed; device verification pending)
- [~] Local AI automatically prepares a cross-chat person briefing with recurring topics and evidence-backed plans; a separate persistent activity-summary panel remains future work

### Relationship intelligence
- [x] Manual relationship creation
- [x] Confirmed relationship storage
- [x] Relationship Map foundation
- [x] Honeycomb/network map foundation
- [~] Interactive honeycomb map (hexagonal nodes and guides, confirmed relationship edges, tap selection, pan/zoom, search/filter and bounded 18-person pages; CI/device visual acceptance pending)
- [~] Represent the full confirmed network through bounded pages and off-page connection notices; device acceptance pending
- [~] Confirmed links store a relationship label and optional note; no unvalidated numeric relationship-strength score is presented
- [x] Distinguish confirmed relationships from inferred possibilities (only manually confirmed person-to-person links are drawn; no inferred link is presented as fact)
- [~] Confirmed relationships are distinguished from suggestions and source-linked People insights show evidence; broader relationship-confidence presentation remains pending
- [~] Evidence-backed relationship hypotheses may be proposed from explicitly linked people and separate message evidence; they remain unconfirmed until the user reviews them. Only confirmed links are drawn as map facts. Background isolated inference currently requires LiteRT-LM; GGUF chat is supported but its separate-context background inference remains pending.
- [~] Zoom and drag (PR #111 adds pinch/drag pan, zoom controls, reset and transformed hit-testing; CI/device test-only verification passed; device verification pending)
- [~] Screen-reader access to relationship map (summary and zoom labels implemented; confirmed-connection counts now exclude duplicate, malformed and missing-person records, with regression coverage; full app-wide accessibility and device test-only verification passed; device verification pending)
- [~] Search people on map (name search and direct-neighbour expansion already present; test-only verification passed; device verification pending)
- [~] Filter relationships by confirmed relationship label (PR #110 adds filter chips and filtered graph projection; CI pending)
- [~] Tap a person to open their profile (direct map-to-People profile navigation added in PR #105; CI pending)
- [~] Tap a connection to inspect details (existing edge selection opens its confirmed label, note and creation date; PR #140 adds direct navigation to either endpoint profile; device test-only verification passed; device verification pending)
- [~] Manual corrections and hiding (existing relationship records can be edited; PR #146 adds a confirmation step before deleting a manually confirmed link and direct edit/remove actions from edge details; corrected-head test-only CI passed on run `49885692104`; physical-device verification remains pending)
- [~] Navigate larger networks in bounded 18-person pages (PR #130 adds paged map projections and Previous/Next controls; test-only CI passed; physical-device test-only verification passed; device verification pending)
- [~] Indicate confirmed links that continue across map pages (PR #135 adds a deduplicated off-page connection notice; CI/device test-only verification passed; device verification pending)
- [~] Larger-network layout uses bounded 18-person pages, stable ordering and off-page link notices; target-device performance pending
- [~] Relationship inference is restricted to evidence-backed, reviewable suggestions and never presented as fact before user confirmation; broader longitudinal inference and GGUF isolated analysis remain pending.

### Conversation archive
- [x] Persistent conversation archive
- [x] Conversation search
- [x] Message-history retrieval
- [x] Per-conversation message search foundation
- [~] Date filters (controls exist in the archive; visual/device verification remains pending)
- [x] Conversation archive includes imported message history and source-file provenance
- [x] Archive search, platform/date filters, order control, source removal and per-conversation actions

## 3. Intelligence Card and evidence-backed insights

### Observation generation
- [x] Insight database and DAO foundation
- [x] Deterministic local insight analyzer
- [x] Evidence records linked to source messages
- [x] Evidence display in People profiles
- [~] Keep evidence lists readable in People profiles: show three supporting messages initially and allow explicit expansion to all evidence; reset expanded state when switching profiles; UI test-only verification passed; device verification pending
- [x] Minimum evidence threshold for recurring-topic observations
- [x] Manual correction of observations
- [x] Dismiss observations
- [x] Delete observations
- [x] Protect user-confirmed observations from silent replacement
- [x] Evidence refresh foundation
- [~] Actual local-model-generated summaries (opening a selected person's Local AI workspace can automatically generate a concise relationship briefing using linked history, saved People memories, confirmed relationship links and plan/reminder evidence; model/device quality evaluation pending)
- [~] Evidence-backed recurring-topic insights and a 16-signal communication-style profile exist; broader realistic-dataset quality evaluation pending
- [~] Richer relationship context (Local AI now receives user-confirmed relationship-map links and the existing People-card memories; broader relationship inference remains intentionally evidence-gated)
- [~] People insights show supporting evidence and review state; calibrated confidence language and realistic-dataset evaluation remain pending
- [~] People profile is the shared identity and evidence surface and is linked from Local AI and Relationship Map; cross-screen consolidation polish pending
- [~] Regression tests cover evidence thresholds, source deletion and review transitions; realistic opt-in dataset quality evaluation pending

### Reviewable insight updates
- [x] Store proposed updates separately from confirmed observations
- [x] Show visible new-update indicator
- [x] Present existing and proposed observations side by side
- [x] Show supporting evidence for proposed change
- [x] Provide **Accept update**
- [x] Provide **Keep current**
- [x] Preserve previous accepted versions
- [x] Avoid repeatedly showing a dismissed proposal without genuinely new evidence
- [~] Evidence history and proposed-update review actions exist; remaining visual/accessibility polish pending
- [~] Latest release-readiness test-only run `50090972295` passed unit tests, instrumentation-source compilation and APK-verifier shell syntax; emulator execution and physical-device acceptance remain pending

**Invariant:** Confirmed user corrections must never be silently overwritten by machine-generated changes.

## 4. Writing-Style Identity Check

This is separate from ordinary reply generation.
- [x] Establish baseline from messages confirmed to have been written by the user (explicitly approved outgoing messages only)
- [x] Persist Approve/Reject/Uncertain review decisions through a single-flight save path, refresh the trusted baseline from saved data, preserve the queue on failure, and provide safe Undo (PR #27 behavior; consolidated test-only run `49896232742` passed).
- [x] Analyse vocabulary (per-message vocabulary variety)
- [x] Analyse punctuation
- [x] Analyse sentence structure
- [x] Analyse message structure and length
- [x] Analyse emoji usage
- [x] Analyse abbreviations and informal phrasing
- [~] Analyse tone and recurring writing habits (recurring measurable signals exist; a dedicated tone model remains pending)
- [~] Maintain a persistent encrypted local writing-style profile snapshot containing aggregate metrics and a versioned one-way fingerprint of approved message IDs; refresh after Approve/Reject/Uncertain/Undo and rebuild when the approved sample set changes (unit and migration regression tests added; test-only verification passed; device verification pending)
- [x] Analyse TXT chat exports through the supported WhatsApp import/review path
- [x] Analyse screenshots through the reviewed OCR sample path
- [x] OCR screenshot text
- [~] Support other appropriate imported formats (plain-text paste is supported, one outgoing message per line, capped at 2,000)
- [x] Compare samples against confirmed-user baseline (only explicitly approved outgoing messages; selected conversation excluded)
- [x] Highlight differences across 16 measurable style signals
- [x] Show example messages and per-signal baseline/sample values
- [D] No authorship probability is shown from heuristic style differences; only measurable signal differences and evidence volume are presented to avoid false certainty
- [x] Avoid treating difference as proof another person wrote something
- [x] Show evidence-volume indicator based on message counts only; do not present it as author probability
- [x] Writing-style review offers explicit Approve action for trusted outgoing messages
- [x] Writing-style review offers explicit Reject action
- [x] Writing-style review offers explicit Uncertain action
- [x] Approve/Reject/Uncertain decisions refresh the trusted baseline and persisted writing-style profile
- [x] Confirmed writing identity is not silently rewritten; decisions are explicit and undoable
- [x] Keep processing on-device; pasted samples are analysed in memory and are not archived

## 5. Local AI, models and conversation intelligence

### Context engine
- [x] Local context-engine foundation
- [x] Bounded context preparation
- [x] Topic retrieval
- [~] Filter common Devanagari function words, pronouns and low-information modifiers from local lexical indexing and query expansion (expanded regression coverage in PR; test/CI test-only verification passed; device verification pending)
- [x] Recent conversation continuity
- [x] Cross-conversation context foundation
- [~] Persistent local archive memory index (PR #197 incrementally indexes all imported conversations with source-linked keyword evidence and plan/commitment/decision/date/preference/milestone/reminder markers; test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Model-backed People analysis processes the complete linked history through resumable sequential batches of at most eight messages; no fixed 24-message sample. Reconciliation covers up to 256 eligible people per pass; duplicate enqueue preserves retry state and queue position; successful pages rotate fairly. DAO instrumentation regression added; latest emulator run had 4 failures under correction, so current-head verification is pending.
- [~] Evidence-backed people memory builder (PR #197 automatically refreshes existing People cards when opened with the local model loaded; model sees existing confirmed/observed memories, validates every candidate against at least three linked incoming messages, and queues changed claims for review; test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Query-time memory retrieval for every assistant turn (PR #197 retrieves relevant evidence across linked conversations using lexical/synonym and event-signal matching; test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Linked-person context in the assistant prompt (the assistant uses existing People-card memories, user-confirmed relationship-map links and linked cross-chat history; selecting a person automatically prepares context and can generate a plain-English briefing; quality evaluation pending)
- [D] Vector embeddings are excluded from the first-release low-memory target profile; explainable lexical/synonym/event retrieval is used, while People-card insights and selected-person briefings provide local summaries
- [~] Full archive indexing, event-signal retrieval and cross-chat briefings are implemented; topic-evolution quality evaluation remains pending
- [~] Persistent assistant chat-session history across app restarts (encrypted Room sessions, transcript rehydration, 100-turn cap and source-deletion cleanup implemented in PR #197; latest CI/device verification pending)
- [~] Open a selected People profile directly in Local AI context preparation (PR #136 adds a profile-to-Local-AI handoff with explicit person selection; CI/device test-only verification passed; device verification pending)
- [~] Jump from a People profile to the correct paged relationship-map node (PR #138 adds a profile-to-map handoff that clears filters, selects the person and opens their map page; CI/device test-only verification passed; device verification pending)
- [~] Show direct confirmed neighbours in the selected relationship-map node details (PR #139 adds a bounded, name-sorted neighbour preview with profile navigation; CI/device test-only verification passed; device verification pending)
- [~] Connect People intelligence to Local AI (cross-chat reply context now includes a bounded set of user-confirmed notes and active observations with surviving evidence; surfaced to the user and framed as fallible hints)
- [~] Validate context relevance and prevent unrelated information leaking into prompts (Local AI allows inspection, search and direction filtering of every prepared message before generation; broader relevance evaluation remains pending)
- [~] Clarify preview-only filtering and show visible/total prepared message counts in Local AI; UI test-only verification passed; device verification pending

### Reply generation
- [D] Canned/offline starter reply interface removed by product direction; local model conversation is the primary interaction
- [D] Three-style Natural/Friendly/Thoughtful reply controls retired; the assistant drafts one message only when explicitly requested
- [D] Three-alternative reply workflow removed by product direction; reply drafts remain available only when explicitly requested inside the assistant conversation
- [D] Three-reply prompt sampling and labelled-option parsing retired with the reply-suggestion workflow; normal chat context uses the assistant-context and follow-up prompt paths
- [~] Natural multi-turn local assistant conversation seeded with imported history and query-specific memory retrieval (PR #197; encrypted per-context transcript persistence and model rehydration added; test-only CI passed on commit befaec8 (unit tests + instrumentation source compilation))
- [~] Persist assistant turns and restore active chat sessions (encrypted Room storage, per-context restoration and model rehydration implemented; bounded retention and source-deletion cleanup covered by regression tests; device verification pending)
- [~] Improve response quality (shared compact system instruction now applies consistently after model load and conversation reset; assistant prompts prioritise direct, natural, specific answers, cross-chat evidence, confirmed-vs-observed distinctions and a single requested draft in the normal assistant conversation; test-only verification pending)
- [ ] Benchmark Qwen3-0.6B against Gemma 3 1B 4-bit (published LiteRT-LM bundle about 557 MB) on both target devices for answer quality, peak RAM, load time, latency and sustained stability; bundle size is not a RAM measurement and no model switch is approved until both phones pass (see `docs/LOCAL_MODEL_EVALUATION.md`)
- [~] The approved-message writing-style profile is supplied to Local AI context prompts; realistic model-quality evaluation pending
- [~] Use relationship context appropriately (assistant receives saved People memories and explicitly confirmed relationship-map links; no unconfirmed relationship is asserted)
- [~] Clear no-model, loading and runtime-error states exist; generative fallback without a loaded local model is intentionally not claimed
- [~] Prompt/parser regression tests cover bounded and multilingual contexts; realistic target-model evaluation pending model/device validation

### Model runtime
- [x] Model-agnostic provider architecture
- [x] LiteRT-LM integration foundation
- [x] CPU inference support
- [x] Streaming generation
- [x] Model loading and unloading
- [x] Memory-release behaviour
- [x] User-selected model import
- [x] Private model storage
- [x] `.litertlm` recognition
- [x] `.gguf` recognition
- [x] `.safetensors` recognition
- [x] Unsupported-format rejection
- [x] Models excluded from APK
- [x] No automatic model downloads
- [x] Bounded prompt construction
- [x] Untrusted-message and prompt-injection safeguards
- [x] Provider registry foundation
- [x] Memory preflight foundation
- [ ] Verify real model loading on target devices
- [ ] Speed and memory benchmarks
- [ ] Reply-quality evaluation
- [~] Settings supports importing, replacing, loading, unloading and removing user-selected LiteRT-LM and GGUF models; native/provider/device validation remains pending
- [~] LiteRT-LM and GGUF providers are implemented in source; GGUF native compilation, real-model load/generate/cancel/unload and provider-switch validation remain release gates
- [D] Model conversion is excluded; PhoenixOS accepts supported user-selected .litertlm and .gguf files and rejects unsupported formats
- [~] LiteRT-LM and GGUF format/device/storage preflight checks exist; per-model quality/performance profiles await target-device measurements
- [~] Runtime failures are surfaced without cloud fallback or fabricated responses; model retry/quality acceptance remains pending device testing

### Media context
- [x] Bounded media descriptions and metadata context foundation
- [~] On-device image, document, video and optional audio transcription processors are integrated with bounded excerpts; target-device quality/performance checks pending
- [x] Media context uses bounded extracted text/descriptions and references; original media files are not embedded wholesale into assistant prompts
- [ ] Test media processing and memory use on target phone

## 6. Messaging platform integrations

### Telegram
- [~] Telegram policy investigation: contacts-only import is implemented. Telegram Desktop can export cloud chat history as JSON/HTML, but that technical export route does not grant rights to import or process it. Message-history archive/search and AI/ML use remain separately gated pending review of Telegram's content-licensing terms and the explicit, informed, affirmative and continuing consent exception for every relevant participant in the specific chat/context.
- [~] Direct Telegram account connection is not implemented. A user's own export is not sufficient consent for other participants; any future route requires a compliant, participant-consented design.
- [~] Telegram message history, live updates, attachments and sending are not implemented; any future message-history route remains subject to the specific participant-consent gate.

### WhatsApp
- [~] Reconcile incremental WhatsApp re-imports: preserve the archive's actual message time range, deduplicate messages across changed exports, and replace stale per-message media filename pointers when a later export changes attachment names (regression tests added; test-only verification passed; device verification pending)

- [x] Export TXT parsing foundation
- [x] Snapshot import
- [x] Duplicate-safe import foundation
- [x] Participant identification
- [x] ZIP media matching foundation
- [~] WhatsApp re-import deduplication, time-range reconciliation and stale attachment-pointer replacement are implemented; large-export verification pending
- [~] Conversation matching uses participant and content overlap rather than relying only on filenames; edge-case validation pending
- [D] Direct WhatsApp account sync excluded; user-selected export import is the supported path
- [~] ZIP media matching, image analysis, document text extraction, video descriptions and optional local audio transcription are implemented; device acceptance pending
- [~] Duplicate-safe import paths and regression coverage exist; large real-export verification pending
- [x] Clearly distinguish imported export history from live account sync (no live sync is claimed)

### Google Messages / Android Messages
- [D] Direct SMS-provider access is excluded so Google Messages can remain the default; user-selected SMS Backup & Restore XML snapshot import remains supported
- [~] Investigate supported history access (user-selected SMS Backup & Restore XML snapshot import added; no direct Google Messages access, default SMS role, MMS or RCS)
- [D] Live SMS/RCS updates excluded; Android XML snapshot import only
- [x] Respect Android SMS/RCS restrictions; no SMS role or SMS/RCS permissions are requested
- [x] Do not claim unsupported RCS access or sending (SMS export UI explicitly excludes MMS/RCS, live updates and sending)

### Other platforms
- [~] Import Instagram and Messenger text from user-selected Meta messages JSON exports (PR #112 adds per-thread import; PR #113 adds multi-file selection with per-file failure isolation; device test-only verification passed; device verification pending)
- [D] Instagram account/API connection excluded; user-selected Meta export import is the supported path
- [D] Discord integration dropped by product direction
- [x] Capability-based connector registry and explicit status/limitations UI are implemented
- [x] Connector capability UI distinguishes export history, live updates, attachments and sending; unsupported capabilities are not presented as available
- [x] Connector status UI distinguishes implemented export import from unavailable live account capabilities

## 7. Privacy, security and data control

### Core privacy
- [x] Local-only architecture foundation
- [x] SQLCipher encrypted database foundation
- [x] Android Keystore-backed key storage
- [x] Explicit import flow
- [x] Import provenance foundation
- [x] Temporary media safeguards
- [~] Android Keystore-backed database key lifecycle fails closed on missing/corrupt keys; full-wipe key destruction and isolated instrumentation coverage added; run `50090972295` passed unit tests and instrumentation-source compilation; emulator execution pending
- [~] Settings full conversation-data wipe uses Android device-credential re-authentication plus an exact ERASE confirmation; it removes the encrypted Room database, SQLite sidecars, wrapped key/Keystore alias and PhoenixOS-owned temporary media while preserving installed AI/speech models, original export files and appearance preferences. Key destruction is blocked while any database file remains; unit/instrumentation coverage is added, with emulator/device execution pending. The older custom-password/model-removal helper remains dormant and is not exposed in the UI.
- [x] Sources are imported only through user-selected file pickers with explicit import confirmation; source-level revocation is supported
- [~] Per-source revocation (PR #117 adds transactional deletion with shared-message retention, message-derived evidence cleanup, sender projection refresh and explicit confirmation; PR #118 adds a pre-confirmation unique/shared-message impact preview with atomic recheck; test-only run `49815098420` passed; device test-only verification passed; device verification pending)
- [~] Per-conversation deletion (implementation added in PR #102; latest test-only CI passed on commit 79898f3 (unit tests + instrumentation source compilation))
- [~] Per-conversation assistant transcript reset added without deleting imported messages or source provenance; CI verification pending
- [D] Separate in-app lock is not part of the agreed first-release scope; rely on Android device security and encrypted local storage
- [~] No cloud logging/reporting SDK is declared; final source-level log audit remains pending
- [x] Android backup disabled; backup/restore remains suspended indefinitely
- [~] Bounded parsers, ZIP path/size checks and explicit malformed-input errors exist; full adversarial corpus audit pending
- [~] Import size/count bounds, IO dispatching and resumable bounded memory indexing exist; target-device stress test pending
- [~] Staged model replacement, idempotent archive insertion and per-batch indexing checkpoints exist; crash-injection verification pending
- [~] Versioned Room migrations and migration regression tests exist; latest emulator execution pending
- [x] No analytics SDK or analytics permission is declared in the app module
- [x] No Internet permission or cloud-AI client is declared; model inference remains on-device
- [x] No Internet permission or remote conversation storage client is declared
- [~] Scoped temporary cache maintenance (Settings reports PhoenixOS-owned temporary processing cache and can clean stale files; imported data, models and encrypted database are excluded)
- [x] No advertising SDK or ad permission is declared
- [x] No third-party crash-reporting SDK is declared
- [x] App manifest requests no network or messaging permissions; cleartext traffic is disabled

### Database and restore safety

> **Product direction (2026-12-15): Backup and restore are suspended indefinitely.** Do not implement, extend, expose, test, or schedule backup/restore workflows, startup recovery coordination, or restore fault-injection work unless the user explicitly reinstates them. Existing groundwork is inert and must not be represented as a usable feature. Continue unrelated privacy work such as source revocation and local data deletion.
- [D] Durable restore journal primitive (suspended; excluded from mainline integration)
- [D] Recovery planner primitive (suspended; excluded from mainline integration)
- [D] Rollback-key custody primitive (suspended; excluded from mainline integration)
- [x] Database file-set fingerprint observer
- [x] Process-wide maintenance gate
- [x] Coroutine-scoped lease API
- [x] Repository-wide production Kotlin database-access audit (all 55 `app/src/main/java` Kotlin files scanned; every discovered `LocalDatabase.get` call is inside `DatabaseAccess.scope.withAccess`; no alternate direct Room accessor call was found)
- [~] Enforced Room accessor lease marker bound to the exact process-wide gate (a separately constructed gate cannot authorize Room access; latest CI revalidation pending)
- [x] Controlled Room close-for-maintenance hook (PR #19; process-gate identity enforced and isolated close/reopen instrumentation test passed in run `49253015505`)
- [x] Fail-fast detection of reentrant lease requests that would deadlock (PR #21; regression tests for ACCESS→MAINTENANCE, MAINTENANCE→ACCESS and nested MAINTENANCE passed in unit/instrumentation run `49253015505`)
- [~] Exclusive maintenance gate, controlled Room close/reopen hook and lifecycle instrumentation coverage exist; latest emulator execution pending
- [D] Startup recovery before Compose
- [D] Full restore coordinator
- [D] Database and wrapped-key pair validation
- [D] Preserve SQLite sidecars consistently
- [D] Crash/fault-injection testing at every restore phase
- [D] Verify rollback after interrupted installation
- [D] Backup/restore workflows (suspended indefinitely; do not resume without explicit user approval)

## 8. Build, testing and release quality

- [x] Automated Android CI workflow
- [x] Clean-checkout build foundation
- [x] Unit-test workflow
- [x] Database migration instrumentation workflow definition
- [~] Regression suite passed on latest head in test-only run `50090972295`; no APK task or artifact upload
- [~] Migration, deletion, key lifecycle (including full-wipe key destruction) and assistant-session instrumentation tests compile in test-only run `50090972295`; emulator execution pending
- [~] Reliable emulator instrumentation execution (PR #22; replaces the failing UTP install path with explicit ADB installs; latest validation pending)
- [~] Parser, import, ZIP matching and media regression tests exist; unit tests passed on latest head in run `50090972295`
- [~] Runtime, prompt, memory and model-import regression tests exist; device inference and quality evaluation pending
- [~] Encrypted-key, database maintenance, source deletion, self-identity profile/AI exclusion and full-wipe coverage added; unit tests passed and instrumentation sources compiled in run `50090972295`; emulator/device execution pending
- [D] Restore/recovery fault-injection tests
- [ ] Physical-device testing
- [ ] Lava Blaze 5G testing (6 GB RAM / 128 GB storage)
- [ ] Additional device compatibility testing
- [ ] CPU performance checks
- [ ] Memory benchmarks
- [ ] Battery and background-work checks
- [ ] Startup performance
- [ ] UI visual verification
- [ ] Accessibility checks
- [~] Standalone ARM64 APK release gate checks ZIP integrity, signature, package ID, SDK levels, versionCode 2 / versionName 0.2.0, native ABI and ZIP alignment; shell syntax passed in run `50090972295`; actual APK verification pending
- [ ] Final release validation

## Current implementation / verification notes

- Google Messages / Android Messages feasibility: Android exposes SMS/MMS through the Telephony provider, but Google Play generally requires an app to be the default SMS handler for sensitive SMS access unless a documented exception applies. RCS access is restricted to privileged/system or authorized OEM/carrier integrations; ordinary third-party apps must not claim RCS history or sending. PhoenixOS remains an archive/intelligence companion and has not requested the SMS role or added SMS/RCS permissions. See `docs/GOOGLE_MESSAGES_INTEGRATION_FEASIBILITY.md` and the official Android default-handler, Telephony and AOSP IMS single-registration documentation.

- Telegram/TDLib feasibility review: TDLib supports Android and Java/JNI, asynchronous updates, encrypted local storage, and paginated chat history. However, Telegram API Terms of Service section 1.5 prohibits using, accessing, or aggregating Telegram platform data for AI/ML model development, enhancement, or deployment. Because PhoenixOS uses local AI on conversation content, do not add a connector that sends Telegram data into prompts, summaries, indexes, writing-style analysis, or other intelligence features until written clarification/permission or a reviewed compliant architecture is obtained. No TDLib dependency or connector code has been added. See `docs/TELEGRAM_INTEGRATION_FEASIBILITY.md` and the official terms at https://core.telegram.org/api/terms.

- PR #3 is merged into `main`; its pre-merge CI passed. Post-merge `main` run `49229189560` passed on retry. An earlier instrumentation attempt failed while installing the split APK, before tests began.
- PRs #4–#14 remain part of the stacked, unmerged feature chain (except PR #3). Their latest recorded CI runs passed; PR #14's corrected syntax commit was validated successfully.
- PR #15 contains the distinct ACCESS / MAINTENANCE lease marker and accessor guard. Its earlier instrumentation attempt failed before tests began because the emulator could not install the ABI split APK. The CI packaging fix now builds one universal APK for emulator runs; latest-head CI is being rerun after process-gate identity enforcement; previous unit tests passed before the later identity hardening.
- PR #16 moves People analysis outside DB access leases. Its branch now includes the updated PR #15 base through a history-preserving merge commit; latest-head CI is being rerun after process-gate identity enforcement.
- PR #17 adds this canonical checklist and links it from the repository README. Its branch has been synchronized with the updated PR #16 base.
- PR #18 moves bounded WhatsApp TXT reading/parsing to `Dispatchers.IO`; moves communication-style and writing-style comparisons to `Dispatchers.Default`; and changes conversation-memory indexing to use short per-batch database leases, keeping token extraction, signal classification and context ranking outside the lease. Latest-head run `49237311169` passed unit tests but failed before instrumentation tests ran: UTP/ddmlib could not install the APK and reported a contradictory split-installer/API-level error. Treat instrumentation coverage as unverified.
- PR #19 adds a maintenance-only `LocalDatabase.closeForMaintenance()` hook, records the open database name to prevent singleton file switching, and adds an isolated Android instrumentation test for close/reopen. It also carries PR #18's short-batch indexing and CPU lease-boundary fixes. Its latest branch head is `bc328ec897d8e30251908eb1dd40d0c360f558a9`; run `49237390596` passed unit tests but failed before instrumentation tests ran because UTP could not install the APK. Do not mark the lifecycle verified until the close/reopen test runs successfully.
- PR #20 was closed without merging because its `fix/**` branch did not match the repository's push-triggered CI branch filter. PR #21 supersedes it on a `feature/**` branch; it adds fail-fast guards against nested lease requests that would deadlock on the caller's own lease, with three bounded-time regression tests. Run `49239061641` passed unit tests but failed before instrumentation tests ran due to the same UTP/ddmlib APK-installation failure. The implementation is not fully verified until instrumentation tests pass.
- PR #22 (`fix/reliable-emulator-instrumentation-install`) adds a deterministic emulator test path: build both APKs, install each with `adb install`, then invoke `AndroidJUnitRunner` directly. First CI run `49245963663` booted the emulator and built both APKs, but the runner action executes script lines in separate shell invocations; a multi-line boot-wait loop therefore failed before installation. The script was corrected in commit `163b3ca47dabce1cbbc2aa8b1f6c2f8438914ac5`. Follow-up CI run `49249242499` passed unit tests and built both APKs, but direct ADB installation failed with Android Package Manager `Broken pipe (32)` before instrumentation ran. The next adjustment moved instrumentation APK assembly into the earlier Gradle build step and added device boot-completion and Package Manager readiness checks. Run `49253015505` then passed unit tests, installed both APKs, and completed the database migration instrumentation test step successfully. The overall job failed only when `actions/upload-artifact@v4` attempted to upload the 313,824,445-byte debug APK: GitHub returned `Artifact storage quota has been hit`. This is a storage-quota failure, not a test failure. To prevent further automatic usage while billing is addressed, commit `1899f6ba7dcaae3d718590a420d8e99cba377f0c` changed the workflow on this branch to manual-only and removed APK artifact uploads. This PR remains CI-only and does not change app runtime code.
- The CI packaging correction disables ABI split APKs only for emulator CI builds and uses a single universal APK there. Ordinary builds remain ARM64-focused. This correction is present in PR #15 and its stacked descendants. The later UTP failure is separate: UTP/ddmlib still failed while trying to install the single APK, so PR #22 tests a direct ADB installation path. The first direct-ADB attempt also failed with a package-manager broken pipe; the next attempt builds both APKs before emulator startup and checks device/package-manager readiness. `main` has not been changed.
- Do not mark startup recovery, restore coordination, backup/restore UI, fault-injection coverage, or physical-device testing complete until their explicit implementation and verification exist.

- PR #24 follow-up commit `a2594224f27a5eca8b86bdd5a40e21dc31ccdf74` applies the same 2,000-message bound to screenshot OCR samples, shows the detected count, and labels OCR samples distinctly. This follow-up is not yet covered by CI; the next scheduled batched test-only checkpoint must validate it. New commit author/committer metadata was verified to use the GitHub noreply address.
- PR #24 (`work/writing-style-identity-check`) implements the first verified Writing-Style Identity Check pass: 16 measurable style signals, explicit approved-message baseline, selected-conversation exclusion, explainable differences, local screenshot/TXT/pasted-sample paths, and no author-probability claim. Test-only run `49306482130` passed `:app:testDebugUnitTest` and `:app:compileDebugAndroidTestKotlin`; it did not assemble/install an APK and uploaded no artifacts. Persistent style-profile lifecycle, dedicated tone analysis, calibrated likelihood/confidence, and further format support remain pending. PR #24 is open and stacked on PR #23; it has not been merged.
- PR #23 (`work/database-lease-child-coroutine-audit`) adds a shared, revocable lease marker. A detached child coroutine can inherit a `ThreadContextElement` after the parent lease exits; without revocation it could retain stale Room authorization. The marker is now deactivated before the underlying ACCESS or MAINTENANCE lease is released, expired inherited markers no longer authorize access or block fresh acquisitions, and a regression test covers the detached-child case. Static review only; unit and instrumentation verification is pending. PR #23 is stacked on the CI-paused PR #22 branch and must not be merged until a billing-safe test path validates it.
- GitHub Actions artifact storage was exhausted by the retained APK artifact backlog. The user has since explicitly authorized batched test-only verification on the current feature branch: unit tests plus instrumentation-source compilation only, with no APK assembly/install and no artifact upload. Run `49306482130` completed successfully and produced zero artifacts. This exception does not authorize running the APK-producing workflow, uploading artifacts, or changing the workflow on `main`; continue to avoid those actions until storage/billing controls are resolved. No merge to `main` is authorized.
- Backup/restore is suspended indefinitely by explicit product direction (2026-12-15). Do not implement, extend, test, schedule, or expose backup/restore, startup recovery coordination, or restore fault-injection work unless the user explicitly reinstates it. No restore UI, startup recovery barrier, or restore coordinator is enabled. Existing journal/key/fingerprint primitives are inert groundwork only and must not be presented as a working backup/restore system.

- A repository-wide scan of all 55 production Kotlin files under `app/src/main/java` on PR #23's stacked head found database access only in the already-migrated caller set (Contacts Manager, Conversation Archive, Local AI, MainActivity, Relationship Map and ConversationMemoryIndexer). Every discovered `LocalDatabase.get` call was inside a `DatabaseAccess.scope.withAccess` block; the accessor itself still enforces the process-wide lease. This is a static call-site audit, not a proof that DAO references never escape their scope; the caller contract still forbids retaining DAOs or launching detached work that outlives the lease.

## Working rules

1. This file is the master checklist; progress summaries must preserve all eight sections and their subheadings.
2. Keep the checklist broad. Do not replace it with a short summary checklist.
3. Update statuses only from repository evidence and completed verification.
4. Record important newly discovered work in the appropriate section instead of silently dropping it.
5. Keep PRs isolated and validate each PR's latest head SHA. A superseded or cancelled workflow does not count as a pass.
6. Do not merge PRs or push directly to `main` without explicit user authorization.
7. Preserve the approved phoenix artwork and privacy-first, on-device product direction.

## Implementation history (condensed)

- The earlier PR-by-PR implementation log was removed from this checklist on 2026-12-24 because it duplicated the current feature inventory and contained stale queued/in-progress CI statuses. Full source history remains available in the GitHub pull requests and Actions records.
- PR #157 is the historical baseline integration into `main`; PR #247 is the current consolidated candidate. Do not use old PR CI results as proof for the current candidate.
- PRs #224–#225 contain the recent model lifecycle and shared inference-memory work. Their current integrated behaviour still requires current-head tests and physical-device profiling.
- Preserve branch history and review records. Do not delete or close superseded PRs until the consolidated candidate is green and the relationship-intelligence changes have been confirmed present.

## Consolidated cleanup cycle — 24 Dec 2026

- [~] Remove unreachable onboarding/setup, manual context-selection and Explore UI from the Local AI home; keep the multi-turn chat as the primary surface. Source cleanup is committed; current-head emulator verification pending.
- [~] Retire the reply-suggestion UI, parser, formatter, three-option prompt builder and deterministic offline fallback implementation; all associated source/test files are removed, current-head unit/emulator verification pending.
- [~] Simplify chat context scope after removing manual selectors; default context uses all imported conversations and retains programmatic person-profile handoff.
- [~] Correct the JUnit 4 return type of the durable analysis queue instrumentation test; current-head emulator verification pending.
- [ ] Full test-only CI pass on the current integration head.
- [ ] Real install, upgrade, import, model-load, generation, cancellation and memory checks on both target phones.
- [ ] Final separate model-package validation and release review. APK generation remains gated.



---

## Archived implementation and CI record

> Restored from the previous master-checklist revision after the 2026-12-24 compression. These notes preserve historical PR decisions, CI failures, corrections, storage/billing safeguards and implementation provenance. They are not current verification claims; use the live status at the top for current release readiness.

## Historical implementation / verification notes (snapshot through 2026-12-22)

- Google Messages / Android Messages feasibility: Android exposes SMS/MMS through the Telephony provider, but Google Play generally requires an app to be the default SMS handler for sensitive SMS access unless a documented exception applies. RCS access is restricted to privileged/system or authorized OEM/carrier integrations; ordinary third-party apps must not claim RCS history or sending. PhoenixOS remains an archive/intelligence companion and has not requested the SMS role or added SMS/RCS permissions. See `docs/GOOGLE_MESSAGES_INTEGRATION_FEASIBILITY.md` and the official Android default-handler, Telephony and AOSP IMS single-registration documentation.

- Telegram/TDLib feasibility review: TDLib supports Android and Java/JNI, asynchronous updates, encrypted local storage, and paginated chat history. However, Telegram API Terms of Service section 1.5 prohibits using, accessing, or aggregating Telegram platform data for AI/ML model development, enhancement, or deployment. Because PhoenixOS uses local AI on conversation content, do not add a connector that sends Telegram data into prompts, summaries, indexes, writing-style analysis, or other intelligence features until written clarification/permission or a reviewed compliant architecture is obtained. No TDLib dependency or connector code has been added. See `docs/TELEGRAM_INTEGRATION_FEASIBILITY.md` and the official terms at https://core.telegram.org/api/terms.

- PR #3 is merged into `main`; its pre-merge CI passed. Post-merge `main` run `49229189560` passed on retry. An earlier instrumentation attempt failed while installing the split APK, before tests began.
- PRs #4–#14 remain part of the stacked, unmerged feature chain (except PR #3). Their latest recorded CI runs passed; PR #14's corrected syntax commit was validated successfully.
- PR #15 contains the distinct ACCESS / MAINTENANCE lease marker and accessor guard. Its earlier instrumentation attempt failed before tests began because the emulator could not install the ABI split APK. The CI packaging fix now builds one universal APK for emulator runs; latest-head CI is being rerun after process-gate identity enforcement; previous unit tests passed before the later identity hardening.
- PR #16 moves People analysis outside DB access leases. Its branch now includes the updated PR #15 base through a history-preserving merge commit; latest-head CI is being rerun after process-gate identity enforcement.
- PR #17 adds this canonical checklist and links it from the repository README. Its branch has been synchronized with the updated PR #16 base.
- PR #18 moves bounded WhatsApp TXT reading/parsing to `Dispatchers.IO`; moves communication-style and writing-style comparisons to `Dispatchers.Default`; and changes conversation-memory indexing to use short per-batch database leases, keeping token extraction, signal classification and context ranking outside the lease. Latest-head run `49237311169` passed unit tests but failed before instrumentation tests ran: UTP/ddmlib could not install the APK and reported a contradictory split-installer/API-level error. Treat instrumentation coverage as unverified.
- PR #19 adds a maintenance-only `LocalDatabase.closeForMaintenance()` hook, records the open database name to prevent singleton file switching, and adds an isolated Android instrumentation test for close/reopen. It also carries PR #18's short-batch indexing and CPU lease-boundary fixes. Its latest branch head is `bc328ec897d8e30251908eb1dd40d0c360f558a9`; run `49237390596` passed unit tests but failed before instrumentation tests ran because UTP could not install the APK. Do not mark the lifecycle verified until the close/reopen test runs successfully.
- PR #20 was closed without merging because its `fix/**` branch did not match the repository's push-triggered CI branch filter. PR #21 supersedes it on a `feature/**` branch; it adds fail-fast guards against nested lease requests that would deadlock on the caller's own lease, with three bounded-time regression tests. Run `49239061641` passed unit tests but failed before instrumentation tests ran due to the same UTP/ddmlib APK-installation failure. The implementation is not fully verified until instrumentation tests pass.
- PR #22 (`fix/reliable-emulator-instrumentation-install`) adds a deterministic emulator test path: build both APKs, install each with `adb install`, then invoke `AndroidJUnitRunner` directly. First CI run `49245963663` booted the emulator and built both APKs, but the runner action executes script lines in separate shell invocations; a multi-line boot-wait loop therefore failed before installation. The script was corrected in commit `163b3ca47dabce1cbbc2aa8b1f6c2f8438914ac5`. Follow-up CI run `49249242499` passed unit tests and built both APKs, but direct ADB installation failed with Android Package Manager `Broken pipe (32)` before instrumentation ran. The next adjustment moved instrumentation APK assembly into the earlier Gradle build step and added device boot-completion and Package Manager readiness checks. Run `49253015505` then passed unit tests, installed both APKs, and completed the database migration instrumentation test step successfully. The overall job failed only when `actions/upload-artifact@v4` attempted to upload the 313,824,445-byte debug APK: GitHub returned `Artifact storage quota has been hit`. This is a storage-quota failure, not a test failure. To prevent further automatic usage while billing is addressed, commit `1899f6ba7dcaae3d718590a420d8e99cba377f0c` changed the workflow on this branch to manual-only and removed APK artifact uploads. This PR remains CI-only and does not change app runtime code.
- The CI packaging correction disables ABI split APKs only for emulator CI builds and uses a single universal APK there. Ordinary builds remain ARM64-focused. This correction is present in PR #15 and its stacked descendants. The later UTP failure is separate: UTP/ddmlib still failed while trying to install the single APK, so PR #22 tests a direct ADB installation path. The first direct-ADB attempt also failed with a package-manager broken pipe; the next attempt builds both APKs before emulator startup and checks device/package-manager readiness. `main` has not been changed.
- Do not mark startup recovery, restore coordination, backup/restore UI, fault-injection coverage, or physical-device testing complete until their explicit implementation and verification exist.

- PR #24 follow-up commit `a2594224f27a5eca8b86bdd5a40e21dc31ccdf74` applies the same 2,000-message bound to screenshot OCR samples, shows the detected count, and labels OCR samples distinctly. This follow-up is not yet covered by CI; the next scheduled batched test-only checkpoint must validate it. New commit author/committer metadata was verified to use the GitHub noreply address.
- PR #24 (`work/writing-style-identity-check`) implements the first verified Writing-Style Identity Check pass: 16 measurable style signals, explicit approved-message baseline, selected-conversation exclusion, explainable differences, local screenshot/TXT/pasted-sample paths, and no author-probability claim. Test-only run `49306482130` passed `:app:testDebugUnitTest` and `:app:compileDebugAndroidTestKotlin`; it did not assemble/install an APK and uploaded no artifacts. Persistent style-profile lifecycle, dedicated tone analysis, calibrated likelihood/confidence, and further format support remain pending. PR #24 is open and stacked on PR #23; it has not been merged.
- PR #23 (`work/database-lease-child-coroutine-audit`) adds a shared, revocable lease marker. A detached child coroutine can inherit a `ThreadContextElement` after the parent lease exits; without revocation it could retain stale Room authorization. The marker is now deactivated before the underlying ACCESS or MAINTENANCE lease is released, expired inherited markers no longer authorize access or block fresh acquisitions, and a regression test covers the detached-child case. Static review only; unit and instrumentation verification is pending. PR #23 is stacked on the CI-paused PR #22 branch and must not be merged until a billing-safe test path validates it.
- GitHub Actions artifact storage was exhausted by the retained APK artifact backlog. The user has since explicitly authorized batched test-only verification on the current feature branch: unit tests plus instrumentation-source compilation only, with no APK assembly/install and no artifact upload. Run `49306482130` completed successfully and produced zero artifacts. This exception does not authorize running the APK-producing workflow, uploading artifacts, or changing the workflow on `main`; continue to avoid those actions until storage/billing controls are resolved. No merge to `main` is authorized.
- Backup/restore is suspended indefinitely by explicit product direction (2026-12-15). Do not implement, extend, test, schedule, or expose backup/restore, startup recovery coordination, or restore fault-injection work unless the user explicitly reinstates it. No restore UI, startup recovery barrier, or restore coordinator is enabled. Existing journal/key/fingerprint primitives are inert groundwork only and must not be presented as a working backup/restore system.

- A repository-wide scan of all 55 production Kotlin files under `app/src/main/java` on PR #23's stacked head found database access only in the already-migrated caller set (Contacts Manager, Conversation Archive, Local AI, MainActivity, Relationship Map and ConversationMemoryIndexer). Every discovered `LocalDatabase.get` call was inside a `DatabaseAccess.scope.withAccess` block; the accessor itself still enforces the process-wide lease. This is a static call-site audit, not a proof that DAO references never escape their scope; the caller contract still forbids retaining DAOs or launching detached work that outlives the lease.

## Working rules

1. This file is the master checklist; progress summaries must preserve all eight sections and their subheadings.
2. Keep the checklist broad. Do not replace it with a short summary checklist.
3. Update statuses only from repository evidence and completed verification.
4. Record important newly discovered work in the appropriate section instead of silently dropping it.
5. Keep PRs isolated and validate each PR's latest head SHA. A superseded or cancelled workflow does not count as a pass.
6. Do not merge PRs or push directly to `main` without explicit user authorization.
7. Preserve the approved phoenix artwork and privacy-first, on-device product direction.


- PR #43 (work/model-load-file-race-guard) adds a second sampled-identity check after native model initialization and before the initialized engine is published as reusable. If the imported file changed or disappeared during native loading, the candidate engine is closed and loading is rejected. Regression tests cover unchanged files, same-size/same-timestamp replacement, and missing files. This remains a best-effort sampled replacement detector, not a whole-file integrity proof. The PR is open and unmerged; a fresh CI run has not yet been observed. No APK or artifact is produced by the intended test-only workflow.


- PR #43's first test-only run `49560421328` failed during Kotlin compilation because the stacked branch's `LocalAiHomeScreen.kt` had lost the `ReplyLanguagePreferenceCodec` import from PR #38. The failure was traced to the branch's actual file contents, not to the model-file race guard. The import was restored on the PR #43 branch, and a fresh test-only run `49560858662` is in progress. PR #44 extends the same protection to discard streamed output if the model file changes during inference; its first test-only run `49560699332` was already in progress before the import repair and therefore needs a fresh head verification. Neither run builds or uploads an APK.


- Follow-up verification: PR #43 test-only run `49560858662` passed both unit tests and instrumentation-test source compilation after restoring the missing reply-language codec import. PR #44 test-only run `49560896441` also passed both stages. Both runs produced zero artifacts and did not assemble APKs.
- PR #45 (`work/stable-model-identity-snapshot`) adds a stability check around model-file fingerprinting: it samples the bounded fingerprint twice and rejects the identity snapshot if sampled bytes or file metadata change during the check. Added a repeated-snapshot regression test and documentation. Its test-only run `49561671621` is in progress; it has produced zero artifacts so far. PR #45 is open, draft, and stacked on PR #44; no PRs were merged.


- PR #46 (`work/model-identity-fatal-error-handling`) avoids swallowing `OutOfMemoryError` in model identity checks. Ordinary file/I/O exceptions still invalidate the snapshot; fatal VM memory errors are handled explicitly in the model-load and pre-inference paths, with native resources closed or unloaded where safe and failure state cleared. The PR is open and draft, stacked on PR #45. Test-only run `49562001302` is in progress; no artifacts have been produced.
- PR #45 test-only run `49561671621`: unit tests passed; instrumentation-test source compilation was still running at the latest check. No artifacts produced.


- Final verification update: PR #45 test-only run `49561671621` completed successfully. Unit tests and instrumentation-test source compilation both passed; zero artifacts were produced. PR #46 test-only run `49562001302` remains in progress at the latest check, currently running unit tests; zero artifacts have been produced.


- Verification correction (2026-12-15): PR #46 test-only run `49562001302` completed successfully. The unit-test job and instrumentation-test source-compilation step both passed. Artifact inventory for the run was empty; no APK was assembled, installed, signed, published, or uploaded.
- PR #47 (`work/native-cleanup-fatal-error-safety`) adds fatal-error-safe native cleanup. Ordinary cleanup exceptions remain best-effort; fatal `Error` instances are not swallowed. The runtime detaches ownership before close attempts, tries both Conversation and Engine cleanup before rethrowing a fatal failure, and closes its dispatcher from a `finally` path. Regression tests cover ordinary close failure, fatal memory failure, and dual-handle cleanup. PR #47 is open, draft, and stacked on PR #46; it is not merged.
- PR #47 verification caveat: no workflow run has been observed. The current test-only workflow's pull-request base-branch allowlist does not include PR #46's branch, and the available GitHub connection does not expose a manual workflow-dispatch action. A branch-local workflow edit cannot change the default-branch event filter for an already-open PR. Do not mark PR #47 verified until an eligible test-only run executes; do not use an APK-producing workflow or upload artifacts.

- PR #47's verification status remains pending: the branch-local test-only workflow change did not create a run because GitHub evaluates the default/base branch workflow configuration for these events. The available GitHub connection exposes read operations and failed-job reruns, but no workflow-dispatch action. Do not count an absent run as a pass.
- PR #48 (`work/model-store-fatal-error-safety`) removes broad `runCatching` use from model-store storage inspection, interrupted-replacement recovery, and staged-import cleanup. Ordinary exceptions still produce safe nullable/recovery outcomes; fatal VM errors now propagate. PR #48 is open, draft, stacked on PR #47, and unverified pending an eligible test-only run.

- PR #49 (`work/offline-hinglish-fallback`) fixes a user-visible language mismatch: the simple offline reply fallback now receives the saved reply-language preference, keeps English as the default, and supplies Latin-script Hinglish alternatives when Hinglish is selected. It also normalizes input with `Locale.ROOT` so classification is independent of the device locale. Regression tests cover English default, Hinglish output without Devanagari, and Turkish-locale normalization. PR #49 is open, draft, stacked on PR #48, and unverified pending an eligible test-only run.

- PR #47 test-only run `49563391231` passed both unit tests and instrumentation-test source compilation on the latest PR #47 head. Artifact inventory was empty; no APK was assembled, installed, signed, published, or uploaded. PR #47 remains open, draft, and unmerged.

- PR #48 test-only run `49564295269` passed unit tests and instrumentation-test source compilation on its latest head. Artifact inventory was empty; no APK was assembled, installed, signed, published, or uploaded. PR #48 remains open, draft, and unmerged.

- PR #50 (`work/locale-safe-model-format-detection`) fixes model-extension detection under locale-sensitive casing rules by using `Locale.ROOT`, with a regression test for uppercase `.LITERTLM` on Turkish-locale devices. It is open, draft, stacked on PR #49, and its test-only checkpoint is pending at the latest update. No APK/artifact tasks are enabled.

- PR #49 test-only run `49564448915` passed unit tests and instrumentation-test source compilation. The Hinglish fallback and locale-independence regressions compiled and passed; artifact inventory was empty. No APK was assembled or uploaded. PR #49 remains open, draft, and unmerged.

- PR #50 test-only run `49564696530` passed unit tests and instrumentation-test source compilation. The uppercase-extension/Turkish-locale regression passed; artifact inventory was empty. No APK was assembled or uploaded. PR #50 remains open, draft, and unmerged.

- PR #51 test-only run `49565434521` passed unit tests and instrumentation-test source compilation on the latest head. The parser rejects Devanagari reply bodies, and the Local AI screen now suppresses invalid raw output with a clear retry message. Artifact inventory was empty; no APK was assembled or uploaded. PR #51 remains open, draft, and unmerged.
- PR #52 (`work/person-insight-locale-and-dedup-safety`) makes recurring-topic analysis locale-independent, selects the newest row for duplicate persisted message IDs before evidence counting, and tokenizes each authored message once per analysis pass. Added Turkish-locale and stale-duplicate regressions. Its test-only checkpoint is queued; PR #52 is open, draft, and unmerged.

- PR #52 test-only run `49565975674` passed unit tests and instrumentation-test source compilation. Turkish-locale matching and newest-duplicate-row regressions passed; artifact inventory was empty. PR #52 remains open, draft, and unmerged.
- PR #53 (`work/style-profile-deduplicate-persisted-messages`) prevents duplicate persisted outgoing rows from distorting writing-style profiles, preserves unsaved rows, and avoids repeated word-count splitting. A regression checks that the newest duplicate row wins. Its test-only checkpoint is pending.

- PR #53 test-only run `49566626059` passed unit tests and instrumentation-test source compilation. The newest-duplicate writing-style regression passed; artifact inventory was empty. PR #53 remains open, draft, and unmerged.
- PR #54 (`work/communication-pattern-newest-duplicate`) applies newest-row deduplication to communication metrics and uses a `Long` word-count accumulator; its test-only checkpoint is running.

- PR #54 test-only run `49566997201` passed unit tests and instrumentation-test source compilation. The newest-duplicate communication-metrics regression passed; artifact inventory was empty. PR #54 remains open, draft, and unmerged.
- PR #55 (`work/person-insight-hinglish-topics`) extends local person-topic analysis with Hinglish transliterations and Devanagari vocabulary, and includes combining marks in tokenization so matras stay attached. Travel-topic regressions cover Hinglish and Devanagari. Its test-only checkpoint is queued.

- PR #55 test-only run `49567643944` passed unit tests and instrumentation-test source compilation. Hinglish and Devanagari travel-topic regressions passed; artifact inventory was empty. No APK was assembled or uploaded. PR #55 remains open, draft, and unmerged.

- Stacked-branch synchronization follow-up (2026-12-15): PR #49 rechecked on run `49568376119` and PR #50 on `49568652027`; both passed unit tests and instrumentation-source compilation with zero artifacts. PR #51's latest sync run `49568781146` completed both test steps successfully; final run status was still propagating at the time of this note. PR #52 latest sync run `49568880729` passed both test steps with zero artifacts. These sync commits only incorporate parent-branch workflow changes; no app code was changed by the merge commits.

- Final stacked-branch synchronization verification (2026-12-15): PR #51 run `49568781146`, PR #52 run `49568880729`, PR #53 run `49569032193`, PR #54 run `49569066407`, and PR #55 run `49569150948` all passed unit tests and instrumentation-test source compilation. All five runs had zero artifacts. The merge commits only brought parent workflow changes into child branches; the tested application source was unchanged.
- PRs #47–#55 are all still open, draft, unmerged, and currently mergeable at the GitHub branch level (review/branch-protection blocking remains expected). No PR was merged into `main`.

- PR #56 (`work/insight-evidence-positive-id-gate`) rejects non-positive/sentinel message IDs in person-insight proposal fingerprints. Test-only run `49569841685` passed; zero artifacts.
- PR #57 (`work/person-insight-evidence-cap`) bounds retained evidence to the newest 50 message references while preserving the full count in the insight statement. Test-only run `49570156672` passed; zero artifacts.
- PR #58 (`work/unicode-emoji-signal-coverage`) centralizes emoji detection across writing-style and communication-pattern metrics, covering pictographs, flags, keycaps, and emoji-presentation symbols. Test-only run `49570648428` is in progress; artifact inventory is currently empty.
- PRs #56–#58 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded.

- PR #58 (`work/unicode-emoji-signal-coverage`) centralizes emoji detection across communication-style and communication-pattern analysis, including keycap sequences, regional-indicator flags, pictographs, and variation-selector symbols. Test-only run `49570648428` is still running.
- PR #59 (`work/unicode-question-punctuation-signals`) extends question detection to Arabic, inverted Spanish, and fullwidth question marks and uses the shared detector in both communication metrics. Test-only run `49571018214` is still running.
- Both runs currently show zero artifacts. Do not mark either as passed until the workflow finishes.


- PR #58 verification complete: test-only run `49570648428` passed unit tests and instrumentation-test source compilation. Artifact inventory was empty; no APK or other build artifact was produced. PR #58 remains open, draft, and unmerged.
- PR #59 verification complete: test-only run `49571018214` passed unit tests and instrumentation-test source compilation. Artifact inventory was empty; no APK or other build artifact was produced. PR #59 remains open, draft, and unmerged.

- PR #60 (`work/person-insight-review-transition-safety`) adds fail-closed, conditional person-insight review transitions: dismiss/correct only while active; keep only while a proposal remains pending; accept only with an active insight, pending proposal, and valid unique positive evidence IDs. Focused policy tests added. Test-only run `49572700318` is in progress; artifact inventory currently empty. PR #60 remains open, draft, and unmerged.

- PR #60 review-transition verification follow-up: initial Room KSP issue was corrected by importing `androidx.room.Transaction`; the next run exposed test-import mismatch (`kotlin.test` is not configured in this project), so the policy test now uses the repository's JUnit 4 imports. Corrected test-only run `49574257144` is in progress; zero artifacts so far. Earlier failed/cancelled runs are retained for traceability and are not counted as passing.
- PR #61 (`work/person-insight-review-ui-resilience`) adds per-action busy gating, stale-action feedback, persistence-confirmed UI updates, and cancellation-safe error handling. Its earlier run failed on the same test-import mismatch inherited from PR #60; PR #63 includes the corrected JUnit imports across the integrated stack.
- PR #62 (`work/person-insight-proposal-fingerprint-integrity`) requires a pending proposal fingerprint to match its sorted positive evidence IDs. Its first test-only run `49574107188` failed on the inherited test-import mismatch; zero artifacts.
- PR #63 (`work/person-insight-dismiss-clears-proposal`) also closes any pending proposal when its parent insight is successfully dismissed, preventing orphaned hidden proposals. Test-only run `49574671872` is queued; no artifacts are expected.
- PRs #60–#63 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded; no changes were pushed directly to `main`.

- PR #60 verification passed: test-only run `49574257144` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. PR #60 remains open, draft, and unmerged.
- PR #63 verification passed: test-only run `49574671872` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. It confirms the dismissal cleanup path compiles and the policy regression passes. PR #63 remains open, draft, and unmerged.
- PR #64 (`work/archive-manual-insight-corrections`) now archives a snapshot of the prior statement and evidence atomically when a user saves a correction; its test-only run `49575170556` is in progress, with zero artifacts so far.
- PR #61 run `49574859482` and PR #62 run `49574870736` are still in progress after updating their test imports to the repository's JUnit setup. Earlier failures were from the pre-fix heads only.

- PR #62 verification passed: test-only run `49574870736` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. The corrected JUnit-import head passed; PR #62 remains open, draft, and unmerged.

- PR #61 verification passed: test-only run `49574859482` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. The integrated UI/database review path is now verified; PR #61 remains open, draft, and unmerged.

- PR #64 verification passed: test-only run `49575170556` completed unit tests and instrumentation-test source compilation successfully with zero artifacts. Manual corrections now preserve the previous version and its evidence in the local history table. PR #64 remains open, draft, and unmerged.
- PR #65 (`work/bounded-person-insight-history`) caps history at the newest 50 snapshots per insight and prunes inside the same transaction as acceptance/correction. Its corrected test-only run `49575771769` is in progress; the earlier run was cancelled by the subsequent test-import fix and is not counted as a pass. No artifacts so far.

- PR #65 verification passed: test-only run `49575771769` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Per-insight history retention is capped at 50 newest snapshots and pruned inside the acceptance/correction transactions.
- PR #66 verification passed: test-only run `49576808349` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Pending proposals are rejected unless every evidence ID maps to a live message in the same conversation; history IDs must also be nonblank.
- PR #67 verification passed: test-only run `49577160005` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. UI disables acceptance when proposal evidence is incomplete or a cited message is unavailable, while preserving the user's confirmed version and leaving 'Keep current' available.
- PR #68 (`work/restore-insight-history-version`) adds reversible prior-version restoration only when the same insight remains active and every historical evidence message still exists. It snapshots the current version, rebuilds verified evidence links, and closes proposals based on the superseded version. Latest run `49577721346` is in progress; earlier run `49577653106` was cancelled by a newer commit and is not counted as a pass. No artifacts so far.
- PRs #65–#68 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded; no changes were pushed directly to `main`.

- PR #68 verification passed: test-only run `49577721346` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Users can restore a previous insight version only when its evidence messages still exist; the replaced current version is archived first.
- PR #69 verification passed: test-only run `49578205449` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history viewer now shows live/unavailable evidence counts and disables restore when historical provenance is incomplete or malformed.
- PR #70 (`work/correction-closes-pending-proposal`) closes any pending machine proposal in the same transaction as a successful user correction and removes stale proposal UI state. Test-only run `49578522208` is in progress; no artifacts so far.
- PR #71 (`work/validate-insight-proposal-content`) rejects blank proposed statements and non-finite/out-of-range confidence values in both UI and DAO acceptance paths. Test-only run `49578712109` is in progress; no artifacts so far.
- PRs #65–#71 remain open, draft, and unmerged. No APK was assembled, signed, published, or uploaded; no changes were pushed directly to `main`.

- PR #70 verification passed: test-only run `49578522208` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. A successful user correction now dismisses the associated pending machine proposal in the same transaction and clears its stale UI state.
- PR #71 (`work/validate-insight-proposal-content`) validates proposed statement content and normalized confidence (finite, 0–1) in both UI and DAO paths. Test-only run `49578712109` is in progress; zero artifacts so far.
- PR #72 (`work/accurate-insight-confidence-labels`) changes the insight label so user-confirmed wording is not presented with the machine-observed frequency percentage; non-finite values are handled safely. Test-only run `49579046452` is in progress; zero artifacts so far.
- PR #73 (`work/skip-noop-insight-corrections`) disables and rejects unchanged corrections to avoid redundant history snapshots and unnecessary pending-proposal dismissal. Test-only run `49579224917` is in progress; zero artifacts so far.

- PR #71 verification passed: test-only run `49578712109` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Proposal acceptance now rejects blank statements and confidence values that are non-finite or outside 0–1.

- PR #72 verification passed: test-only run `49579046452` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. User-confirmed insight wording is now labelled separately from machine-observed message frequency.
- PR #73 (`work/skip-noop-insight-corrections`) rejects unchanged/whitespace-only corrections and disables the no-op Save action. Test-only run `49579224917` is in progress; zero artifacts so far.
- PR #74 (`work/history-source-excerpts`) shows up to two bounded source excerpts and dates per historical insight version, using the local cache and preserving the live-evidence restore gate. Test-only run `49579530725` is in progress; zero artifacts so far.

- PR #73 verification passed: test-only run `49579224917` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. No-op corrections are blocked in both the UI and transactional DAO.
- PR #74 (`work/history-source-excerpts`) adds up to two bounded historical source excerpts per version, with dates; its test-only run `49579530725` remains in progress, with zero artifacts so far.
- PR #75 (`work/separate-correction-from-old-evidence`) archives old supporting evidence with the previous version and clears it from the newly corrected wording, avoiding a false implication that old evidence supports a user rewrite. Its test-only run `49579890745` remains in progress, with zero artifacts so far.

- PR #74 verification passed: test-only run `49579530725` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history viewer now shows bounded source excerpts and dates for available evidence.
- PR #75 (`work/separate-correction-from-old-evidence`) archives the old evidence with the prior wording and clears those links from the corrected insight so evidence is not misrepresented. Test-only run `49579890745` is in progress; zero artifacts so far.

- PR #75 verification passed: test-only run `49579890745` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. A corrected insight no longer displays evidence that supported only the superseded wording; that evidence remains attached to the archived prior version.
- PR #76 (`work/validate-history-restore-content`) rejects historical restore targets with invalid status, blank statements, or non-finite/out-of-range confidence. Test-only run `49580304134` is in progress; zero artifacts so far.
- PR #77 (`work/batch-history-evidence-lookups`) batches history source-message queries into chunks of at most 400 IDs to avoid oversized SQLite `IN` queries on large profiles. Test-only run `49580595149` is in progress; zero artifacts so far.

- PR #76 verification passed: test-only run `49580304134` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History restoration now validates same-insight ownership, active status, nonblank statement, normalized finite confidence, and live evidence IDs before changing anything.
- PR #77 (`work/batch-history-evidence-lookups`) batches historical source-message queries into groups of 400 and adds coverage for 1,000 IDs, deduplication, empty input, and invalid chunk sizes. Test-only run `49580595149` remains in progress; zero artifacts so far.
- PR #78 (`work/history-load-race-guard`) ignores stale history-load results after the dialog closes or a newer request begins, resets loading state, and preserves cancellation. Test-only run `49580867507` remains in progress; zero artifacts so far.

- PR #77 verification passed: test-only run `49580595149` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History source-message retrieval is now chunked into 400-ID batches with regression coverage for large inputs and duplicate removal.
- PR #78 (`work/history-load-race-guard`) adds generation-based stale-result protection, safe loading-state cleanup, and cancellation propagation for the history dialog. Test-only run `49580867507` remains in progress; zero artifacts so far.

- PR #78 verification passed: test-only run `49580867507` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Late history-load results are now ignored after the user closes the dialog or opens another person's history, and loading state is reset safely.
- PR #79 (`work/test-history-load-generation-guard`) extracts the request freshness check and adds unit coverage for current, stale, closed, and switched-profile requests. Test-only run `49581329916` is in progress; zero artifacts so far.

- PR #79 verification passed: test-only run `49581329916` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Unit tests cover current history requests, stale generations, closed dialogs, and switched profiles.
- PR #80 (`work/restore-insight-observed-time`) restores the historical `lastObservedAt` value along with the selected wording/confidence, keeping the displayed observation date consistent. Test-only run `49581598074` remains in progress; zero artifacts so far.
- PR #81 (`work/bounded-history-message-previews`) replaces full message entity loads with a projection limited to ID, timestamp, and 500 body characters, while retaining 400-ID batching. Test-only run `49581877000` remains in progress; zero artifacts so far.

- PR #80 verification passed: test-only run `49581598074` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Restoring a previous insight now restores its original `lastObservedAt` date as well as its wording/confidence.
- PR #81 (`work/bounded-history-message-previews`) uses a Room projection to fetch only message ID, date, and a 500-character excerpt for history display; it avoids loading full message entities and retains 400-ID batching. Test-only run `49581877000` remains in progress; zero artifacts so far.

- PR #81 verification passed: test-only run `49581877000` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history viewer now loads only a lightweight 500-character message preview projection rather than full message entities.
- PRs #65–#81 are all open, draft, and unmerged. Their branches remain stacked in sequence; no PR was merged into `main`. The checklist is updated with the implementation and verification trail.
- Across PRs #65–#81, the recorded test-only checks completed successfully and artifact inventories were empty. No APK was built, signed, published, or uploaded.

- PR #80 verification passed: test-only run `49581598074` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Restoring a historical insight now restores its original `lastObservedAt` timestamp as well as wording and confidence.
- PR #81 verification passed: test-only run `49581877000` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History evidence now uses a lightweight projection (ID, timestamp, bounded 500-character excerpt) and 400-ID query batches instead of loading complete message entities.

- PR #82 verification passed: test-only run `49603342866` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived source snippets now clearly identify when their 500-character preview is truncated.
- PR #83 verification passed: test-only run `49603486626` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Truncation detection compares Unicode code points, avoiding false results for emoji and other supplementary-plane characters.
- PR #84 (`work/show-history-evidence-source-attribution`) adds sender and conversation attribution to archived evidence previews and updates projection tests. Test-only run `49603939692` is in progress; zero artifacts pending final inventory.
- PR #85 (`work/show-history-version-confidence-label`) displays the calibrated confidence meaning for archived versions, distinguishing user-confirmed wording from machine-observed frequency. Test-only run `49604079308` is in progress; zero artifacts pending final inventory.

- PR #84 verification passed: test-only run `49603939692` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived evidence previews now identify the sender and conversation, with a conversation-key fallback if the label is absent.
- PR #85 (`work/show-history-version-confidence-label`) adds calibrated confidence wording to archived versions. Test-only run `49604079308` is in progress; zero artifacts pending final inventory.
- PR #86 (`work/clarify-limited-history-evidence-previews`) selects the first two available positive evidence IDs in archived order and explicitly tells users when only two of a larger set are previewed. Test-only run `49604412304` is in progress; zero artifacts pending final inventory.

- PR #85 verification passed: test-only run `49604079308` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived versions now use the same calibrated confidence wording as current insights, distinguishing user-confirmed wording from machine-observed frequency.
- PR #86 (`work/clarify-limited-history-evidence-previews`) keeps only live positive evidence IDs, preserves source order, and explains when only two previews are shown. Test-only run `49604412304` is in progress; zero artifacts pending final inventory.
- PR #87 (`work/expand-history-evidence-previews`) adds a show-all/show-first-two toggle for archived source previews and clears expansion state when the history dialog closes. Test-only run `49604668305` is in progress; zero artifacts pending final inventory.

- PR #86 verification passed: test-only run `49604412304` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History previews now select available positive evidence IDs in source order, show the first two by default, and state how many are available.
- PR #87 (`work/expand-history-evidence-previews`) adds a show-all/show-first-two toggle for archived evidence previews and clears expanded state when the dialog closes. Test-only run `49604668305` is in progress; zero artifacts pending final inventory.
- PR #88 (`work/harden-history-load-error-state`) clears stale errors/expansion state when opening another insight and replaces raw exception messages with a safe retry message. Test-only run `49605018055` is in progress; zero artifacts pending final inventory.

- PR #87 verification passed: test-only run `49604668305` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Users can expand archived evidence from the first two previews to all available sources.
- PR #88 verification passed: test-only run `49605018055` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Opening another insight clears stale history errors/expanded state, and history-load failures now show a safe retry message rather than raw exception text.
- PR #89 (`work/profile-history-pagination-race-guard`) adds generation-based protection so older-page results cannot append after a profile switch, including switching away and back to the same contact. Test-only run `49605379215` is in progress; zero artifacts pending final inventory.

- PR #84 verification passed: test-only run `49603939692` completed unit tests successfully; zero artifacts. Archived evidence previews now show source date, sender, and conversation attribution, with a safe fallback when no display label exists.
- PR #85 verification passed: test-only run `49604079308` completed unit tests successfully; zero artifacts. Archived insight versions now display calibrated confidence wording and distinguish user-confirmed content from model-observed frequency.

- PR #91 (`work/search-insight-history-versions`) adds local, case-insensitive archived-version search over wording, origin, and status, with tests for match/no-match and order preservation. Test-only run `49606529907` is in progress.
- PR #92 (`work/insight-history-search-controls`) adds matching-version counts and a clear-search action. Test-only run `49606639501` is in progress.
- PR #93 (`work/search-history-by-evidence-id`) adds exact supporting-message-ID lookup to history search and guards against substring collisions. Test-only run `49606829252` is in progress.
- All three history-search PRs remain open and draft; their test-only runs currently have no artifacts. No APK or release artifact is being produced.

- PR #91 verification passed: test-only run `49606529907` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived insight history search is local, case-insensitive, and preserves the database's newest-first ordering.

- PR #92 verification passed: test-only run `49606639501` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. The history search now shows match counts and a clear-search action.
- PR #93 (`work/search-history-by-evidence-id`) extends history search to exact supporting message IDs and tests against substring collisions. Test-only run `49606829252` is in progress; zero artifacts so far.
- PR #94 (`work/search-history-by-confidence`) allows history search by the calibrated confidence label shown to users. Test-only run `49607175799` is in progress; zero artifacts so far.

- PR #93 verification passed: test-only run `49606829252` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Archived history search now supports exact evidence-message IDs and rejects substring collisions.
- PR #94 (`work/search-history-by-confidence`) adds confidence-label search for observed percentages and user-confirmed wording. Test-only run `49607175799` is in progress; zero artifacts so far.
- PR #95 (`work/multi-term-insight-history-search`) adds whitespace-separated multi-term search across wording, origin, status, confidence labels, and exact evidence IDs. Test-only run `49607377595` is in progress; zero artifacts so far.


- PR #95 verification correction (2026-12-15): test-only run `49607377595` failed one unit test in `PersonInsightReviewPolicyTest.historySearchMatchesStatementOriginAndStatusWithoutChangingSourceOrder`. The failure exposed a compatibility regression: PR #95 normalized underscores in origin labels for natural-language searches but stopped matching the existing raw `USER_CONFIRMED` query. The PR #95 branch now searches both the raw origin and its readable underscore-normalized form. A fresh run for the corrected head has not yet been observed; do not count the failed run as a pass. Artifact inventory was empty.
- PR #96 (`work/unicode-whitespace-history-search`) adds Unicode-aware query tokenization so non-breaking spaces, em spaces, and ideographic spaces separate multi-term history-search queries. Regression tests cover all three separators and a no-match case. It also carries the PR #95 raw-origin compatibility fix. Test-only run `49607820676` was cancelled when the branch advanced; the latest head has no confirmed CI result yet. No APK or artifact was produced.
- PRs #95–#96 remain open, draft, and unmerged. Continue using test-only verification only; no APK assembly, signing, publishing, artifact upload, or direct push to `main`.

- PR #94 verification passed: test-only run `49607175799` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. History search can match the same confidence label users see in the archived-version list.
- PR #95's first test run `49607377595` exposed a regression: multi-term normalization had removed underscore-form origin matching (`USER_CONFIRMED`). The search helper now retains both the stored enum and its human-readable form; corrected test-only run `49607964807` is in progress.
- PR #97's first run was cancelled after a source update; corrected test-only run `49608217296` is in progress. The bounded evidence-preview change remains unverified until this run completes.

- PR #95 corrected verification passed: test-only run `49607964807` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Multi-term search now preserves both stored enum-form origins and human-readable origin labels, while requiring all query terms to match.

- PR #97's initial compile failed because two empty-map fallback expressions still inferred `SocialMessage` after the evidence preview maps moved to `InsightHistoryMessagePreview`. Both fallback types are corrected in commit `d211376`; test-only run `49608781312` is in progress.
- PR #98 received the same fallback-type correction in commit `3e3d827`; its original run `49608588313` predates that fix and must not be counted as final verification. Awaiting the post-fix test-only run.

- PR #97 corrected verification passed: test-only run `49608781312` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Current insight and pending-proposal evidence cards now load lightweight 500-character projections rather than full message entities.
- PR #98 corrected verification passed: test-only run `49608847390` completed unit tests and instrumentation-test source compilation successfully; zero artifacts. Truncation labels are consistent across current insights, pending proposals, and archived history; UI line clipping also uses explicit ellipsis.
- PR #100 (`work/batch-insight-evidence-previews`) routes profile and review evidence preview loads through 400-ID batches to avoid SQLite bind-parameter-limit failures on larger evidence sets. Test-only run `49609326063` is in progress; zero artifacts so far.


- PR #103 (`work/avatar-reset-and-roadmap-ui-focus`) restores the canonical checklist to the active implementation chain, records backup/restore as indefinitely suspended, adds an accessible labelled avatar picker with a reset-to-default action, and adds a clear-all-filters recovery action to the conversation archive empty state. Test-only CI passed on run `49612061994`; unit tests and instrumentation test-source compilation succeeded. Phone/tablet visual verification remains outstanding. No APK or artifact was produced.

- PR #104 (`work/primary-navigation-five-destinations`) exposes Local AI, People, Relationship Map, Conversations, and Settings directly in the primary bottom navigation, while retaining the full drawer including Communication Profile. Test-only CI passed on run `49612242863`; phone/tablet visual verification remains outstanding.

- PR #105 (`work/map-to-person-profile-navigation`) adds an explicit Open profile action to selected people on the Relationship Map and carries the selected contact ID into the People screen so the matching profile opens automatically. Test-only CI passed on run `49612478062`; visual/device verification remains outstanding.

- PR #106 (`work/connector-capability-truth-and-status-ui`) corrects the connector registry and Settings UI to show only currently usable capabilities: WhatsApp user-selected TXT snapshots and optional ZIP attachment matching; Telegram and Google Messages are not connected, with no unsupported history/live-update/send claims. Test-only CI passed on run `49613229006`; no APK or artifact.

- PR #107 (`work/android-sms-backup-xml-import`) adds a user-selected SMS Backup & Restore XML snapshot importer. It securely rejects DOCTYPE/external entities, caps input at 20 MB and 50,000 records, imports only incoming/sent SMS, groups stable threads by normalised address, preserves source provenance and deduplicates repeated messages. The Conversations screen exposes the importer; MMS/RCS/live sync/sending are explicitly excluded. Test-only CI passed on corrected head `e04f270f85969f35c0b2f65cbf6505ef6ed6bae8` (run `49614333339`): unit tests passed and instrumentation test sources compiled. No APK or artifacts. Device-level execution remains outstanding.

- PR #107 initial CI run `49613897306` failed at Kotlin compilation because the Android SDK does not expose `XMLConstants.ACCESS_EXTERNAL_DTD/SCHEMA`. The parser now uses the secure-processing feature with DOCTYPE and external-entity features disabled. The failed run produced no artifacts. Corrected-head test-only CI passed on run `49614333339`; unit tests and instrumentation test-source compilation succeeded. Device-level execution remains outstanding.

- PR #108 (`work/vcard-contact-import-and-address-book`) adds user-selected vCard import in People, stores phone numbers, email addresses, organisation and notes in encrypted local contact identities, and introduces Room migration 14→15. Parser supports vCard 3.0/4.0 line folding, escaped delimiters, multiple contacts and bounded input. No Android Contacts permission or cloud upload. Test-only CI passed on head `bc0ca039b1e5cac99321879ef1142cf77c2be3b5` (run `49615232351`): unit tests passed and instrumentation test sources compiled. Device migration/visual verification remains outstanding.

- PR #109 (`work/vcard-chat-identity-link-suggestions`) adds conservative exact-phone matching between imported vCard numbers and unlinked conversation sender labels. Suggestions require at least seven digits and are never auto-linked; each link requires an explicit user tap. Test-only CI passed on head `c443b2dddd1c9828d185d3f2808710b880159fa4` (run `49615498872`): unit tests passed and instrumentation test sources compiled. No APK or artifacts. Device-level verification remains outstanding.

- PR #110 (`work/relationship-map-search-and-filters`) adds relationship-type FilterChips to the map and a deterministic projection that filters graph nodes and edges while retaining matching search results and their neighbours for the selected relationship type. Added unit tests for filtering, search interaction and bounded empty states. Test-only CI passed on run `49616062325`; no APK or artifacts. Visual/device verification remains outstanding.

- PR #111 (`work/relationship-map-pan-and-zoom`) adds pinch-to-zoom and drag-to-pan to the Relationship Map, plus visible zoom percentage, +/- controls and Reset. Tap hit-testing follows the transformed node and edge positions. Unit tests cover centered scaling, pan offsets and zoom bounds. Test-only CI passed on corrected head `8c15d54efafe02b0f4c6167d29963a385c4702ed` (run `49617062831`); unit tests and instrumentation test-source compilation succeeded. The first run failed only because the test expected the wrong pan offset; corrected test now passes. No APK or artifacts.

- PR #112 (`work/meta-instagram-export-import`) adds user-selected Instagram and Facebook Messenger thread JSON imports to Conversations. It parses text messages only, preserves sender/timestamp provenance, supports optional self-sender marking, deduplicates messages, and explicitly skips unsent, attachment-only and malformed rows. Connector registry advertises snapshot import only; no account login, live sync, attachments or sending. Test-only CI passed on corrected head `21409611ca1b12d4d50e8b70268556d6c811e162` (run `49617071106`): unit tests and instrumentation test-source compilation succeeded. No APK or artifacts; device import/visual verification remains outstanding.


- PR #113 (`work/meta-multi-thread-import`) extends the Meta export importer to accept multiple selected thread JSON files in one batch. Each file is independently bounded, parsed and saved, so malformed files do not prevent valid files from importing; the result summary reports new messages, duplicate files, skipped records and failures. The Conversations UI shows batch progress. Test-only CI pending; no APK or artifacts. Device import/visual verification remains outstanding.


- PR #114 (`work/archive-import-provenance-panel`) adds a per-conversation Import sources panel showing each recorded source filename, platform, import timestamp and exported message count. The DAO query is scoped to the selected conversation and sorts newest imports first. Added an instrumentation regression test for conversation scoping, ordering and empty results. Also removes an outdated README statement that Instagram was deferred. Test-only CI pending; no APK or artifacts. Device visual verification remains outstanding.


- PR #115 (`work/meta-full-export-zip-import`) adds bounded, in-memory extraction of Meta Download Your Information ZIP archives. Only `messages/inbox/**/message_*.json` thread files are selected; unrelated JSON, photos and other media are ignored. Limits: 50 MB compressed archive, 150 MB total expanded bytes, 5,000 inspected ZIP entries, 200 thread files and 20 MB per JSON. Extracted files are never written to disk. Each thread is parsed/imported independently; malformed thread JSON does not block other valid threads. Added ZIP reader unit tests for extraction scope, unrelated-file filtering, missing threads and archive size. Test-only CI pending; no APK or artifacts. Device testing with real Meta ZIP exports remains outstanding.


- PR #116 (`work/person-profile-import-source-provenance`) adds a bounded (latest 50) source-file history section to each People profile. It only shows imports from conversations where the user explicitly linked a non-self sender label to that person; unlinked participants and self aliases are excluded. Added a DAO projection and instrumentation regression test for manual-link gating and self exclusion. Test-only CI pending; no APK or artifacts. Device visual verification remains outstanding.

- PR #117 (`work/delete-individual-import-source`) adds transactional per-source deletion. It uses set-based SQL to avoid SQLite bind-parameter limits on large exports, preserves deduplicated messages still linked to another import, deletes only newly orphaned messages and their evidence, cascades media/memory/style records, dismisses proposals that lose evidence, hides machine insights whose final evidence is removed, refreshes participant counts and prunes only sender aliases/links with no remaining messages. Last-source deletion reuses the full conversation cleanup path while preserving saved people and manual relationships. Includes an instrumentation regression covering overlapping and unique messages, evidence/index maintenance, participant identity cleanup, and final-source deletion. Test-only run `49815098420` passed on the stacked source-removal preview head; no APK/artifacts. Device verification remains outstanding.

- PR #118 (`work/source-removal-impact-preview`) adds a pre-confirmation impact preview for source removal, showing unique messages that will be deleted and shared messages that will be retained. The destructive action is disabled until the preview is available, and counts are recalculated inside the deletion transaction to avoid relying on stale UI estimates. Instrumentation assertions cover unique/shared preview counts. Test-only run `49815098420` passed; no APK/artifacts. Device verification remains outstanding.


- PR #120 (`work/person-insight-local-ai-context`) connects up to six user-confirmed person notes and active observations with surviving message evidence to the selected-person Local AI prompt. Notes are shown before generation and framed as fallible hints. Corrected-head test-only CI passed on run `49821643560`; unit tests and instrumentation-source compilation succeeded; no artifacts.
- PR #121 (`work/person-context-preference-control`) adds a Settings toggle to include or exclude People intelligence from Local AI prompts. The initial run failed on a missing import in the Local AI screen; corrected head `db107244bf485dda59468a4c64fbebe0c0ac09c2` passed test-only CI on run `49822144568`; no APK or artifacts.
- PR #122 (`work/editable-local-ai-reply-alternatives`) makes all three AI and fallback reply alternatives editable and adds explicit copy-one/copy-all actions. Test-only CI passed on run `49822761850`; no APK or artifacts.
- PR #123 (`work/review-full-local-ai-context`) adds an expandable, bounded-scroll review of every message included in the prepared Local AI context. Test-only CI passed on run `49823067841`; no APK or artifacts.
- PR #124 (`work/show-context-message-timestamps`) adds locale-aware timestamps to each message in the context review and resets the expanded state when a new context is prepared. Corrected-head test-only run `49823594277` is pending; no APK or artifacts.

- PR #124 (`work/show-context-message-timestamps`) adds locale-aware timestamps and an accessible, bounded Local AI context review. Corrected-head test-only run `49823869993` passed; no artifacts.
- PR #125 (`work/search-entire-person-message-history`) adds bounded Room search across all messages in a person's explicitly confirmed linked conversations, with All/Received/Sent filters and literal wildcard handling. Test-only run `49825077537` passed unit tests and instrumentation-source compilation; no artifacts. Device execution of the Room instrumentation regression remains pending.
- PR #126 (`work/filter-local-ai-context-review`) adds sender/text search and received/sent filtering to the full prepared Local AI context; a non-empty search automatically includes messages outside the collapsed preview. Test-only run `49825500749` passed; no artifacts.
- [~] Search prepared Local AI context by source platform and display the platform beside each included message; test-only run `49896232742` passed; physical-device test-only verification passed; device verification pending.
- PR #127 (`work/group-person-profile-message-timeline`) groups recent and full-history search results into device-local calendar-day sections while preserving newest-first order. Test-only run `49825801440` is running; no artifacts so far.

- PR #128 (`work/paginate-full-history-person-search`) extends PR #125 with cursor-based paging beyond the newest 100 search matches. The Room query uses the receivedAt/messageId pair as a stable keyset cursor; instrumentation coverage now checks page boundaries and duplicate-free continuation. Test-only CI passed; physical-device test-only verification passed; device verification pending.

- PR #129 (`work/search-person-history-by-platform`) extends People profile history search to match platform names as well as conversation labels, senders and message text. Instrumentation coverage verifies platform matching remains scoped to the selected confirmed person. Test-only CI passed; physical-device test-only verification passed; device verification pending.

- [~] Filter a person's imported source-file history by platform (PR #143 adds All/platform chips; PR #149 discovers available platforms across the full linked history, including older pages; PR #152 adds explicit loading/error/retry feedback for platform discovery; test-only run `49891602203` passed; physical-device test-only verification passed; device verification pending. PR #151 was closed and replaced by #152.)
- [~] Search linked import-source details by file, conversation, sender or import ID (PR #144 adds local text search; PR #148 moves search and platform filtering into bounded Room queries across the complete linked source history, not only loaded pages; PR #150 adds visible initial-search and pagination errors with retry actions; test-only CI passed; physical-device test-only verification passed; device verification pending).
- [~] Browse all linked import-source records beyond the initial 50 (PR #145 adds bounded 50-record pages and stable ordering; corrected-head test-only CI run `49885692104` passed; physical-device test-only verification passed; device verification pending).


- PR #147 (`work/relationship-map-accessibility-batch2`) adds TalkBack semantics to the interactive relationship canvas, announces visible people and unique confirmed connections plus the selected person, and gives zoom controls explicit accessible names. Unit coverage checks duplicate/invalid link exclusion and selected/unselected descriptions. Test-only CI passed; no APK or artifact. Full app-wide accessibility and physical-device verification remain outstanding.

- PR #146 corrected-head verification passed: test-only run `49885692104` completed unit tests and instrumentation-test source compilation successfully after updating two paginated DAO calls in the deletion instrumentation test. No APK or artifact. Physical-device verification remains outstanding.

- PR #148 (`work/search-all-linked-import-sources`) moves People profile source search and platform filtering into local Room queries across the complete linked source history. Matching records are returned in bounded pages, with a matching-record count; literal substring matching treats `%` and `_` as ordinary characters. Search remains scoped to explicitly linked non-self participants. Instrumentation coverage includes matches older than the first 50 rows, counts, platform mismatch and wildcard literals. Test-only CI passed; physical-device test-only verification passed; device verification pending; no APK or artifact.


- PR #149 (`work/complete-person-import-platform-filters`) loads the distinct, non-blank platforms from all explicitly linked non-self source records. People profile platform chips therefore include platforms found only in older pages; instrumentation coverage checks complete-history discovery and per-person scoping. Test-only run `49889520838` passed; no APK or artifact.
- PR #150 (`work/resilient-import-source-search-errors`) distinguishes a genuine empty search from a Room/query failure, exposes retry for initial searches, preserves already loaded results when pagination fails, and provides a retry action for the failed next page. Test-only run `49890652272` passed; no APK or artifact.

- PR #152 (`work/retry-full-history-platform-discovery-v3`) separates full-history platform discovery from the general profile load, exposes loading feedback, preserves a visible error when Room lookup fails, and provides an explicit retry. Test-only run `49891602203` passed; physical-device test-only verification passed; device verification pending; no APK or artifact.

- Mainline consolidation PR #157 merged into `main` as `9ab792e2926224089f4e1fbeb77b0c9fdde75b79` after test-only run `49896232742` passed unit tests and instrumentation-source compilation. It integrates the verified feature stack plus the source-removal impact preview, resilient writing-style review actions and platform-aware Local AI context review. No APK was packaged or artifact uploaded. Newly developed database backup/restore journal, rollback and recovery code/tests/docs were excluded; APK workflows remain unchanged.

- Post-merge scope audit: commit `a15c628dccf29b5557207109f638335fe599dded` removes six database backup/restore-specific source, test and design files that were caught in the consolidated tree. The final main tree contains no restore journal/envelope/recovery planner, rollback observer, restore-specific tests/docs, or one-time APK workflow. The pre-existing baseline key-store staging methods were not expanded and remain outside active use; do not extend or expose them.

- PR #96 was closed as redundant: main already splits insight-history search on Unicode whitespace and separator characters (`isWhitespace` plus `Character.isSpaceChar`), and the existing unit suite includes Unicode-separator coverage.

- Mainline follow-up PR #158 merged as `714004e751f172d7632a116c77d27a02a251f94b` after test-only run `49897695573` passed. It adds stale-profile pagination guards and lookahead-based has-more detection; no APK or artifact.

- APK workflow safeguard: `android-apk.yml` now has no automatic push trigger and its job is disabled. An unintended main-push build was cancelled before artifact upload; the run produced no artifact. The separate one-time device APK request remains tracked in issue #137 and has not been executed.


- PR #195 UI direction update (user-selected hybrid of Aurora Dark + Glassmorphism): dark remains the default, with the existing Settings appearance selector retaining Follow device / Dark / Light switching. Phoenix palette shifts from amber/orange to violet, cyan and plum; dark surfaces are deeper and layered for translucent-card styling. Removed repeated privacy slogans/badges and replaced the Local AI hero copy with product/task-oriented language. Visual/device verification and test-only CI remain pending; no APK/artifacts.

- PR #195 UI motion expansion: People, Relationship Map, Conversations, Local AI workspace tiles, SMS/Meta/vCard import cards now animate layout changes with Compose `animateContentSize`; relationship-map node selection smoothly scales the selected node. This extends the shared section/title transitions already recorded above. Test-only CI and device-level motion/accessibility checks remain pending; no APK/artifacts.

- PR #195 UI motion pass 2: People Intelligence insight/evidence cards animate expansion, Relationship Map network container animates page/filter changes, conversation selection rows animate state changes, and Local storage / People intelligence settings cards animate content changes. Conversation archive button modifier duplication discovered during static review was corrected. Compile/test and device-motion verification remain pending; no APK/artifacts.

- PR #195 UI motion pass 3: Local AI reply-generation/cancellation controls and generated draft panels now enter/exit with animated visibility; Conversation Archive selected-conversation details animate into/out of view; Meta import progress and completion/error status areas transition cleanly. Static source inspection confirmed the new wrappers and existing state gates; compile, unit tests and device UX verification remain pending. No APK/artifacts.

- PR #195 Local AI workspace usability pass: conversation and manually linked person selectors now include inline case-insensitive search, filtered result lists and explicit no-match feedback. Identity selection remains user-controlled; the person selector only lists saved People profiles, and conversation/person switching continues to invalidate prepared context and pending reply generation. Static source review pending compile/tests; no APK/artifacts. Both selectors also offer explicit clear-selection actions; clearing cancels active context preparation, invalidates stale reply output and resets the focus field.
- PR #195 People and Local AI selector refinement: saved People can be sorted alphabetically or by the number of explicitly linked sender labels; Local AI dropdown searches show filtered-result counts and a clear-search action. Sort state is UI-only and does not alter identity links or relationship data. Compile/unit/device verification remains pending; no APK/artifacts.

- PR #195 Local AI active-context clarity pass: once a conversation or manually linked person is selected, an animated context summary now appears above preparation controls. It identifies the active source, repeats the sender-link boundary for person threads, and exposes a visible Clear action that uses the existing cancellation/invalidation path. Selection remains explicit and no identity or conversation data is changed. Static source review only; compile/unit/device verification remains pending. No APK/artifacts.

- PR #195 Local AI context feedback pass: context preparation/status now renders as an animated, theme-aware glass surface with distinct preparing/ready/status states; progress uses a compact indicator and state changes resize/fade cleanly. Existing cancellation and context-bundle logic is unchanged. Static source review only; compile/unit/device verification remains pending. No APK/artifacts.

- PR #195 Conversations archive UX pass: shows filtered-vs-total conversation counts and a single Reset view action whenever search, platform/date filters, or sort order differ from defaults. Removed the duplicate empty-state reset control; the empty-state explanation remains. Relationship map legend now says “Map focus” rather than “You / map centre” to avoid implying the user's identity is a map node. Static source review only; compile/unit/device verification remains pending. No APK/artifacts.

- PR #195 People-list performance pass: sender-label counts are now aggregated once per candidate-list update and reused for Most linked sorting and per-person counts, avoiding repeated full candidate scans for every displayed profile. Sorting remains presentation-only and does not alter identity links. Static source review only; compile/unit/device verification remains pending. No APK/artifacts.

- PR #195 Relationship Map state polish: search no-match, relationship-filter no-match, and off-page confirmed-connection notices now enter/exit with animated, theme-aware surfaces. Empty states offer a direct clear-search action where appropriate; relationship data and confirmation semantics are unchanged. Settings appearance card now includes an animated layout and a clear current-mode preview (Follow device / Dark / Light) while retaining the existing radio selection controls. Static source review only; compile/unit/device verification remains pending. No APK/artifacts.

- PR #195 People Intelligence provenance pass: profile observations now display distinct, compact provenance pills for USER CONFIRMED / OBSERVED PATTERN / UNVERIFIED HYPOTHESIS, with supporting-message counts and an evidence-preview label. Existing evidence excerpts, correction workflow, and pending machine-update proposal controls remain intact; confirmed user wording is not silently replaced. Import presentation pass: Instagram/Messenger Meta, Android SMS XML, and vCard imports now show consistent animated progress and completion/error status surfaces. Import parsing, deduplication, source attribution, and database transaction logic were not changed. Static source review only; compile/unit/device verification remains pending. No APK/artifacts.

- PR #195 People communication-pattern depth pass: the profile now also reports the number of distinct linked conversations, distinct UTC activity-day buckets for incoming messages, and the longest incoming message length. These metrics are derived from the same bounded, deduplicated linked-message sample and are labelled as descriptive counts, not identity or personality conclusions. Added unit coverage for multi-chat/day aggregation and duplicate rows. Compile/unit execution and device verification remain pending; no APK/artifacts.

- PR #195 screenshot import reconciliation pass: overlap matching now normalizes Unicode text to NFC after whitespace-only cleanup. This safely recognizes canonically equivalent OCR output (for example, composed versus decomposed accented characters) without stripping punctuation, changing case, or weakening the existing two-adjacent-row overlap requirement. Added a regression for cross-page Unicode overlap; screenshot order and sender-side review remain user-controlled. Verification pending; no APK/artifacts.

- PR #195 deletion-integrity regression: the conversation-removal instrumentation fixture now includes an archived attachment metadata row and its derived media observation. Deleting the source conversation must cascade both records along with the message, ensuring stale media descriptions/transcripts cannot survive source removal. The test retains the other conversation and confirmed people/relationships as before. Instrumentation execution pending; no APK/artifacts.

- PR #195 People loading-state regression: saved People now distinguish Loading, Load error, Successful empty and Populated states. A database read failure no longer renders the first-run empty state; the error surface offers an explicit retry and states that saved data was not changed. Added pure-state unit coverage for all four states. Compile/unit and device test-only verification passed; device verification pending; no APK/artifacts.

- PR #195 database-key lifecycle regression: added isolated Android Keystore instrumentation coverage proving that the SQLCipher passphrase is stored only as an AES-GCM-wrapped value, remains stable across reads, and that corrupted wrapped-key data fails closed without generating a replacement key or database. Tests use unique preferences/aliases/database names and clean up their isolated fixtures; production key namespace is untouched. Emulator execution pending; no APK/artifacts.

- PR #195 temporary-media handling hardening: bounded staging now checks the remaining byte budget before adding each read length (avoiding counter overflow) and zeroes the reusable media buffer in a `finally` block on success, failure, timeout or cancellation. The staged cache file continues to be deleted by the outer `finally`; no media bytes are persisted to the archive. Verification pending; no APK/artifacts.

- PR #195 People profile activity display refinement: the communication card now exposes both sides' distinct activity-day counts (their incoming messages and the user's outgoing replies) in separate compact stat rows, alongside linked-chat coverage and longest incoming message length. This avoids computing an outgoing activity metric that the UI never displayed. UTC-day labelling remains explicit.

- PR #195 first test-only compile checkpoint found three source issues: an extra closing brace in Conversation Archive, missing Compose animation imports in Meta import UI, and a missing UTC day constant in the communication analyzer. All three were corrected on the branch; the first run was a compile failure, not a test pass. Corrected-head verification is pending.

- Screenshot overlap implementation check: wired the previously added NFC normalization into the actual row comparison function (the regression test had been added before this call-site correction). Punctuation/case preservation and two-adjacent-row minimum remain intact. Corrected-head test-only verification passed; device verification pending.


- PR #197 current release-readiness cycle: corrected the app-wide Aurora Dark × Glassmorphism theme and ChatGPT-style side drawer; added destination transitions, one-time onboarding, Android splash branding, hexagonal honeycomb nodes, password-gated full local-data wipe, per-conversation AI transcript reset, and a standalone ARM64 APK verification script. APK packaging is configured as one non-split ARM64 APK for the Lava Blaze 5G and Poco C75. No APK was built in this cycle. Latest test-only CI is pending; physical installation, parsing, model inference and visual acceptance on both phones remain unverified.

- **2026-12-26 reasoning-first model/runtime cycle (PR #247, active integration branch):** corrected the earlier No-Think model decision. The main assistant must use a thinking-enabled model; Qwen3 0.6B INT4 No-Think is comparison-only. Benchmarks now prioritize LFM2.5 1.2B Thinking INT4 (736 MB; LFM Open License v1.0 with commercial-use limitation above US$10M annual revenue), compare Qwen3 0.6B dynamic INT8 Thinking-ON (586 MB, Apache-2.0), and retain Qwen3 0.6B INT4 Thinking-ON only after its documented LiteRT-LM typed-content template issue is resolved. No exact main model is approved until prompt delivery, evidence-reasoning quality, output parsing and cold-load/inference/unload memory stability pass on both the 4 GB Poco C75 and 6 GB Lava Blaze 5G.
- Runtime configuration now requests LiteRT-LM thinking with a 768-token thought budget and 2,048-token total output cap. System instructions require careful evidence comparison and grounded conclusions without exposing private chain-of-thought. LiteRT-LM's dedicated `Message.channels["thought"]` is explicitly excluded from chat rendering; only user-facing message content is streamed. Defensive `<think>` filtering remains for models that place markers in ordinary text.
- Added formatter regression coverage for complete, incomplete and split `<think>` markers and for the dedicated thought channel. Test-only workflow path filters now include the runtime, assistant instruction, formatter and formatter tests. Latest test-only run #899 (head `6b86d725eda4af3acad0ba3ed31433c4f4c4e2b8`) is in progress; no release APK, APK artifact or model bundle was generated.
- Updated `docs/LOCAL_MODEL_EVALUATION.md`, `docs/APK_MODEL_DELIVERY.md`, and the PR #247 work log to record the reasoning-first model shortlist, licensing/memory caveats and fail-closed delivery gate. `scripts/verify-model-delivery.sh` intentionally rejects No-Think and all not-yet-approved model files; it cannot produce a false-green main-model handoff.
- Current release blockers remain: finish test-only CI; exact model import/load/generation and memory measurements on both physical phones; verify GGUF and LiteRT-LM switching/unload/cancellation; verify the separate multilingual Whisper Tiny int8 ZIP and its offline import; re-upload the exact purple phoenix icon asset for the final icon pass; obtain the independent approving PR review required by the active main ruleset. Do not generate a release APK or model bundle until the user explicitly authorises the handoff.
- **Streaming hardening follow-up:** reasoning-marker filtering is applied to the cumulative response buffer rather than individual token chunks, so a `<think>` marker split across chunk boundaries cannot briefly flash in the chat UI. Added a regression for split-marker streaming; latest test-only run #901 is queued/pending. No APK or artifact.
- **Dual-runtime reasoning coverage:** LiteRT-LM's bounded thinking config (768 thought tokens / 2,048 total output tokens) is now shared by interactive chat and isolated People analysis. The GGUF/llama.cpp path uses the reasoning-oriented assistant instructions, a 768-token combined prediction ceiling, and cumulative `<think>` filtering. Reasoning remains model/template-dependent for imported GGUF files and is a per-artifact acceptance gate; a prompt alone cannot add reasoning to a non-reasoning model. Test-only verification is pending on the latest code head.


- **2026-12-26 CI correction (PR #247):** test-only run #904 successfully compiled the ARM64 GGUF native runtime, fetched the checksum-verified sherpa-onnx runtime, processed the merged debug manifest and passed both local-only manifest checks. Its unit-test stage exposed two prompt-contract assertions: the reasoning-expanded resident system instruction exceeded its 900-character ceiling and response guidance exceeded its 600-character ceiling. Compacted both instructions without removing evidence-based reasoning, multilingual behaviour, uncertainty handling or the private-reasoning boundary; measured lengths are 884 and 524 characters respectively. The corrected source is commit `7190e134d581d4b4142ec6506e39e290eb90e886`; test-only run #905 is in progress. Emulator/instrumentation stages were skipped after #904's unit-test failure; no release APK or artifact was built.


- **2026-12-26 context-window audit (open acceptance gate):** the current archive pipeline does not load an entire person's raw history into one model call. Deterministic topic indexing scans the complete linked archive in 64-message batches; deterministic People insight analysis scans it in 250-message pages. The separate model-backed People queue advances through every incoming message in durable batches of 8, but each model call sees only that page (with up to two preceding messages on a final short page) plus up to three existing memory records after prompt selection. Interactive assistant seeding selects at most 16 ranked messages and serializes up to 40 characters per message; follow-up retrieval includes up to six selected messages with up to 100 characters each. These are deliberate small-model bounds, not proof of whole-history reasoning. Before release, add/verify a compact, evidence-linked cross-page synthesis or equivalent retrieval strategy, and replace arbitrary character clipping with a measured tokenizer-aware prompt budget where the runtime exposes a tokenizer. Add tests showing that old but relevant details survive long histories and conflicting facts remain distinguishable. Do not claim the model has reasoned over every raw message in one pass.


- **2026-12-26 run #905 checkpoint:** corrected reasoning-instruction source commit `7190e134d581d4b4142ec6506e39e290eb90e886` has passed ARM64 GGUF native compilation, checksum-verified sherpa-onnx runtime fetch, merged debug-manifest processing, strict local-only manifest checks, unit tests, and instrumentation-test source compilation. Ephemeral-emulator instrumentation tests are running; release/model-delivery checker syntax validation is pending. This is not yet a full green run. The PR branch's later commit `63df3f5d5f010dc7c64a72fa71edb8f08072325d` changes documentation only. No release APK or artifact generated.


- **2026-12-26 rolling People-analysis context improvement:** model-backed People analysis now supplies each new eight-message cursor page with up to 16 immediately preceding linked incoming messages, creating a bounded rolling window of at most 24 messages. This improves continuity across adjacent model calls without pretending that any one call sees the complete archive. The durable cursor still advances only across the eight newly processed messages and only after observations/evidence are persisted. Overlap assembly de-duplicates IDs and prefers the current page's row if an ID appears in both sources. Prompt wording now explicitly identifies the input as a bounded rolling window. Added unit coverage for the 24-message chronological window and duplicate precedence. Commits: `b00f6f3493ab699cb0b72e62f79f5a85df67f3d6`, `a03f40f07a7c0e2e6748aa9b837eeaca8192596d`, `0c8827de52cdf60f83531f8802fe7ecd5006833b`, and follow-up correctness fix `55dd1392ed4a11143dae6288e6ee0e6e64f5d09f`. Run #905 was superseded/cancelled by subsequent commits before emulator completion; latest test-only run #906 is now in progress against the final helper fix. Still required: verify the new tests in CI, preserve the explicit cross-page durable synthesis gate for patterns older than the rolling window, and validate on both physical phones. No release APK, release artifact or model bundle generated.


- **2026-12-28 local agent architecture audit:** reviewed the current Room v23 entities/migrations, archive DAO, People insight and evidence/history records, relationship suggestion/link entities, lexical/event memory index, retrieval/context engines, and deterministic/model-backed analysis queues. Confirmed strong foundations already exist; identified missing temporal fact/event ledger, durable cross-page semantic synthesis, semantic/hybrid retrieval, typed capability registry, generic task planner and declarative procedural memory. Added `docs/AGENT_ARCHITECTURE_ADOPTION_PLAN.md` with an incremental, Android/Kotlin-native adoption sequence and strict local/security/resource invariants. Updated `docs/REPOSITORY_FEATURE_INVENTORY.md` to reflect the current audit and link the plan. No runtime code, database migration, APK, model bundle or artifact was changed/generated in this documentation-only batch.
- **2026-12-28 CI checkpoint:** test-only workflow run #911 passed all steps on current integration head `4779a21846b7aa0974cc046dfb8b342eadd929c7`. This verifies the recent rolling People-analysis window and six persisted-memory carry-forward changes under CI; it does not verify full-history semantic synthesis or physical-device behaviour.
- **2026-12-28 next engineering priority:** implement cross-page evidence-backed memory synthesis and temporal fact/event records on top of existing Room entities/DAO/queue infrastructure. Preserve user-confirmed facts, keep contradictions separate, retain exact message provenance, and test source deletion, long-range updates, historical queries, cancellation and idempotent retries before enabling broader agent planning.


- **2026-12-28 agent adoption fidelity and memory correctness follow-up:** revisited the original user direction: Hermes Agent is the primary behavioural reference and the target is to adopt most suitable capabilities, not only its basic loop. Expanded the adoption plan to explicitly track guarded typed tool dispatch, versioned declarative skills, short-lived specialist delegation, event-driven/scheduled work, session lineage, evidence-preserving context compression, observable progress, cancellation, retries and stuck-loop detection. Cross-checked current code: import-triggered Room queues exist, but a generic planner/capability registry, reusable skill store, specialist task delegation, generic scheduled procedures and session-lineage-aware compaction are not implemented. The 24-message rolling window and six prompt memories are not full-history semantic synthesis; PR #249 currently reconciles model outputs against up to 256 persisted insight records after inference and must not be described as a full cross-page synthesis engine.
- **2026-12-28 longitudinal memory correctness fixes prepared:** the similarity policy incorrectly treated time-of-day words (morning/afternoon/evening/night) and cadence words (daily/weekly) as stop words, risking merging distinct active preferences. Retain these qualifiers and add regressions for separate time-specific facts and explicit temporal changes. Correct the duplicate-evidence regression fixture to use an actual newline so the parser receives two observations. Test-only CI run #913 remains active on the parent PR #249 branch; this follow-up is isolated on a child branch and uses a branch-specific concurrency group. No release APK, model bundle or artifact.
- **2026-12-28 repository governance recheck:** main ruleset requires one approving review, approval of the latest push, and all review threads resolved. PR #247 currently has no submitted reviews and no review threads, so its blocked state is consistent with the missing required approval; do not bypass the ruleset. PR #249 remains a draft stacked on PR #247's integration branch.


## Work log — 2026-12-29 (relationship explorer reference analysis)

- Reviewed the user-provided Star Rail Ties page. Its useful pattern is a focal-person dossier with directional “who this person talks about / who talks about this person” sections, contextual labels and original evidence lines. It is a curated game dataset, not a live relationship inference system; PhoenixOS will adapt the information architecture, not copy content or assume mentions prove closeness.
- Audited the existing integration branch: `RelationshipMapCard.kt` already provides a honeycomb-style map, bounded node set, search, filters, paging, pan/zoom, Map/List mode, confirmed-only links, a separate pending-suggestion review panel and evidence previews. Existing People profile direction is already documented. This work should extend those components rather than create duplicates.
- Identified the actual gap: the current honeycomb is a bounded network of confirmed relationship links, not a selected-person-centred directional interaction explorer. It does not yet show distinct outgoing/incoming explicit mentions or direct-exchange evidence dossiers.
- Added `docs/RELATIONSHIP_EXPLORER_REFERENCE_ANALYSIS.md` with target UX, trust/provenance rules, visual treatment, implementation sequence and acceptance checklist; updated UI design direction and repository feature inventory.
- Target model: focal person at centre; surrounding nodes; separate lenses for confirmed relationships and conversation activity; directional evidence for direct exchanges and explicit mentions; exact source-message navigation; compact character-style People dossier distinguishing user-confirmed, user-corrected and AI-observed facts.
- Safety invariants: a mention is not a relationship; group membership/co-occurrence is not proof; ambiguous names are not attributed; model-generated counts/quotes/dates are not accepted; source deletion invalidates derived evidence; Telegram remains contacts-only/non-AI; no network, cloud graph, new heavy dependency or blur/shader/continuous animation.
- Test-only CI run #914 on PR #250 commit `93dc2713ba9ac10477e34b78d3bcded8c8637a0` completed successfully: ARM64 GGUF native compilation, checksum-verified sherpa-onnx runtime, manifest/local-only checks, unit tests, instrumentation-source compilation, emulator instrumentation and delivery-checker syntax all passed. This is emulator/test-only evidence, not physical-device or release acceptance.
- Created follow-up documentation branch `work/relationship-explorer-reference-2026-12-29` from the PR #250 head. No app source code, schema, model package or APK changed in this documentation pass. Next implementation gate: inspect sender/participant/message identity fields and existing People profile source, then design bounded, provenance-linked interaction evidence without conflating it with `RelationshipLink`.

- **2026-12-29 archive evidence model audit:** `SocialMessage` has sender/body/time/conversation/isOutgoing but no recipient field. Existing `contextMessagesForContact` retrieves the selected person's messages plus the user's outgoing messages from linked conversations; in a group chat this does not prove that an outgoing message was addressed to that person. `participant_contact_links` and self aliases provide canonical sender attribution. No dedicated explicit-mention evidence index was found. Updated the relationship-explorer spec: shared-group activity must not be labelled as a directed message; mention candidates require a separate message-linked evidence model, conservative name/alias matching and ambiguity review. No schema/code change yet.

- **2026-12-29 focal-person honeycomb implementation:** changed `RelationshipMapCard.kt` so the selected person is ordered first and drawn at the honeycomb centre, with the remaining visible people placed around them; the first visible person is the neutral anchor when no selection exists. Updated the accessibility description to announce the focal position. Added `relationshipMapFocalOrder` regression coverage and added the branch/test path to the test-only workflow allowlist. CI run is pending for this source change; no schema migration, release APK or model bundle.

- **2026-12-29 Compose graph repository review:** checked Kuiver, KmpGraphine and KotlinFlow as possible sources for map behaviour. Adopt no dependency: Kuiver is explicitly beta; KmpGraphine is a small/early project; KotlinFlow is a full node-editor/workflow library whose drag-to-connect and editing features are not needed. Retain PhoenixOS's existing Compose Canvas honeycomb; selectively study semantic zoom, focus/path highlighting and progressive labels without importing a general graph engine. Added the comparison and decision to `docs/THIRD_PARTY_GITHUB_AUDIT.md`.

- **2026-12-29 map-centre correction:** a source review caught that the original map already renders a YOU anchor at the canvas centre. The focal-person change now preserves YOU at centre when no person is selected, and replaces YOU with the selected person's node only when that person is present in the visible page; this prevents overlapping central nodes and handles stale/non-visible selections safely. Accessibility now describes the YOU anchor accurately. Added a regression for the selected/non-selected focal state. Runs #915–#917 were cancelled by successive pushes to the same concurrency-scoped branch; run #918 is the consolidated verification for the final code head. Later edits in this commit are documentation-only.

- **2026-12-29 yTies source/licence audit:** traced the yTies listing to catforest studio and its developer's public GitHub profile. The project listing links to the deployed site, not a public source repository; yTies is not among the four public repositories shown on the linked profile. No yTies source or licence grant was located in the public links checked. Do not transplant code/assets without an explicit licence or maintainer permission. Adapt the observed information architecture independently. Recorded the scope and no-copy decision in `docs/THIRD_PARTY_GITHUB_AUDIT.md`.
- **2026-12-29 CI correction:** run #918 reached unit tests (631 tests) but failed one existing accessibility-description assertion because its expected selected-person wording had not been updated for the new centre-position announcement. Updated the expectation in `RelationshipMapSearchTest.kt`; run #919 is the consolidated rerun for the corrected test. No product compile error was reported by run #918.

- **2026-12-29 character-card overview implementation:** added a compact “Profile at a glance” row to the existing Aurora glass People Card, showing confirmed connections, evidence-backed insights and pending insight updates using existing loaded state. Kept existing profile and evidence navigation; no new model-derived metrics, no duplicate card system and no schema changes. Test-only CI branch allowlist updated. PR #252 is stacked on PR #251; verification pending.

- **2026-12-29 relevant People-memory retrieval:** expanded the evidence-gated prompt-memory candidate query from 6 to at most 256 active/confirmed facts, then deterministically selects at most 6 for each bounded model page using lexical overlap with that page. User-confirmed facts retain priority; ties preserve DAO recency order; empty/low-signal pages fall back deterministically. Added regression coverage for relevance, confirmation priority, bounds, stable ties and empty-term fallback. This improves contextual selection only; it does not claim full-archive semantic synthesis or load the full archive into one inference.

- **2026-12-29 relationship evidence attribution:** expanded the existing relationship-suggestion evidence preview with canonical author identity and conversation label, joined from already persisted evidence/contact/conversation records. The review panel now shows who authored each supporting message and the conversation/sender context, instead of displaying only a raw sender label. Added DAO instrumentation assertions for both authors and conversation labels. No new table, schema migration, model prompt, inference, or external data access; evidence still does not assert a recipient or prove a directed message.

- **2026-12-29 relationship-analysis scale correctness:** removed a global first-64-contact truncation from relationship prompt identity validation. The prompt and parser now build their identity allowlist from sender mappings actually present in the bounded message page, keeping prompt size bounded by the page while allowing valid participants in larger archives to be analysed. Added a regression test with 65 contacts proving the last participant is retained and the same IDs/evidence pass parsing. This corrects a scale-dependent false-negative; it does not weaken evidence requirements or infer recipient identity.

- **2026-12-29 focal-person relationship-map emphasis:** when a person is selected, their own node and directly confirmed neighbours remain fully legible, while unrelated nodes and links are visually de-emphasised; confirmed links touching the focal person retain stronger stroke weight. With no selection, the map retains its neutral full-network appearance. Added pure emphasis-policy tests. This is a visual focus treatment only: it does not infer, add or modify relationship edges.


## 2026-12-29 — explicit-mention matching foundation

- Added a pure, local explicit-mention matcher for already-confirmed person identities. It requires a caller-supplied author identity from a confirmed sender/person link and emits exact message ID, conversation key, author, mentioned identity, matched alias and source-text offsets.
- Matching is exact and Unicode word-boundary-aware; fuzzy matching and self-mentions are excluded. Aliases shared by multiple saved people are discarded rather than guessed. Overlapping aliases prefer the longest exact match, while repeated non-overlapping mentions remain individually attributable.
- Added unit coverage for boundaries, substring false positives, ambiguous aliases, self-mentions, repeated mentions and invalid inputs; wired both source and test paths into the controlled test-only workflow.
- Integrated the matcher into the People Card profile view. When a profile is opened, PhoenixOS walks that person's linked message history in 250-row keyset pages, matches canonical names and confirmed sender-label aliases belonging to other saved people, and aggregates exact per-message references. The scan is deterministic and local; it retains only counts and up to three source-linked message previews per mentioned person in UI state. It skips the scan when there are no known aliases and excludes outgoing messages from person-authored mention activity.
- The profile now shows a “People mentioned in their messages” section with counts, excerpts, conversation/date context and navigation to the mentioned person's profile. It explicitly labels these as conversation references, not confirmed relationships. Added profile-summary tests for grouping, ambiguous aliases, outgoing-message exclusion and bounded examples; added the profile and test paths to the controlled workflow.
- **Remaining scope:** mention results are derived on profile open and are not yet persisted in a dedicated evidence table or surfaced as relationship-map edges. This deliberately avoids introducing another schema migration before a full migration audit. No group co-membership or outgoing group message is treated as a directed mention. No mention can create or confirm a relationship.
- Verification is pending on the new branch. No APK, model artifact, schema migration, network feature or dependency was added.


## 2026-12-29 — coordinated People Intelligence verification snapshot

- Relationship-map verification run [#919](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/52542084141) completed successfully. The earlier stale accessibility assertion failure in run #918 is not the current result.
- Verification runs for the People Card metrics, relevant-memory retrieval, relationship evidence/focal map, and integrated explicit-mention profile batch remain in progress at this snapshot. Do not mark the stacked PRs green or merge them until the latest relevant run finishes and branch-protection requirements are satisfied.
- The integrated explicit-mention batch includes matcher tests and People Card profile-summary tests. Latest test-only run [#52547110568](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/52547110568) is still running its ARM64 GGUF native compilation step; it has not yet reached unit tests or emulator instrumentation.
- No release APK or model package was built. No physical-device acceptance is claimed.


## 2027-01-02 — bounded mention-scan performance follow-up

- Reviewed the explicit-mention implementation after the successful baseline CI run. The original matcher normalised aliases, resolved ambiguous labels, sorted aliases and compiled each regular expression again for every message. That repeated setup would become unnecessary CPU work across large archived histories.
- Refactored the matcher into a compiled, reusable per-profile-scan index. Alias normalisation, ambiguous-alias rejection, longest-first ordering and Unicode-boundary regex compilation now happen once; each 250-message history page reuses the compiled patterns.
- Kept the one-shot `ExplicitMentionMatcher.find(message, author, aliases)` convenience entry point for existing tests/callers. Updated both the People profile scan and pure summary helper to reuse the compiled matcher.
- Added a regression test proving one compiled matcher can process messages from different pages while preserving each message ID, conversation key and confirmed author attribution.
- New code head: `c45dc5e89a06f27357934b3ad6f2a0f1fae2f65d`. Test-only workflow run [#935](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53283846370) has been queued and is pending. Do not mark this follow-up green until all workflow jobs complete successfully.
- This is a CPU-efficiency change only. It adds no schema migration, dependency, network capability, model inference, APK or model artifact.


## 2027-01-02 — open-source reuse and retrieval follow-up

- Reviewed Hermes Agent, Llamatik, Letta, Graphiti, Mem0, LangGraph and Google AI Edge Gallery for reusable code/architecture. Recorded compatibility and rejection rationale in `docs/OPEN_SOURCE_REUSE_AUDIT.md` on PR #253's branch.
- Adapted the MIT-licensed Llamatik MMR reranking pattern for lexical People-memory retrieval in PR #253. PhoenixOS uses token-set cosine relevance and Jaccard redundancy, not embeddings; user-confirmed facts remain a higher-priority tier and DAO order remains the deterministic tie-breaker. No Llamatik runtime/dependency, network tool or model downloader was imported. Retained upstream copyright/licence in `third_party/licenses/LLAMATIK-MIT.txt`.
- Added a regression that expects a less redundant cycling memory to be selected after a music memory when both match the page. Test-only run [#939](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53284541354) is running; do not mark this adaptation verified until it passes.
- PR #255's initial run [#937](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53283987742) exposed a real tokenization bug: sentence-final punctuation was consumed as part of the handle. Updated the token regex to keep a final period outside the alias, retained internal dots/hyphens, and separated email-suffix and final-punctuation tests. Corrected code head `0fdcb3b89caeb99765d1ff1412ac248725eea71b`; test-only run [#941](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53284643233) is running. Do not mark it verified until it passes.
- Existing run [#935](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53283846370) for the compiled mention matcher remains in progress at emulator instrumentation. No release APK/model package is produced by these test-only workflows.
