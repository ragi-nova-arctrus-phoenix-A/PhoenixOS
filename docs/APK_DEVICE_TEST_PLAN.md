# PhoenixOS physical-device validation plan

This plan covers the consolidated PhoenixOS integration candidate. Automated CI validates compilation and selected regression tests; it does not replace installation, real-import, model-runtime, UI or memory testing on physical devices.

## Target devices

| Device | Known configuration | Primary risk |
|---|---|---|
| Lava Blaze 5G | Android 14, 6 GB RAM, 128 GB storage | Existing-install upgrade/signature compatibility, long analysis and model lifecycle |
| Poco C75 | Android 14, 4 GB RAM, 64 GB storage | Peak memory, storage pressure, background process survival and thermal throttling |

## Before testing

- [ ] Use only a specifically approved test build. Do not generate or distribute a release APK as part of this plan without explicit release-handoff approval.
- [ ] Confirm package ID, min/target SDK, ABI, version, signing identity, ZIP integrity and alignment; record SHA-256 and file size.
- [ ] A CI debug APK may use an ephemeral debug signing key. Do not uninstall an existing PhoenixOS installation to work around a signature mismatch; preserve its local data and report the exact installer error.
- [ ] Prefer a clean install on a device with no PhoenixOS data. Test upgrade behavior separately on a disposable install.
- [ ] Keep test archives and model files locally available. Do not use personal conversation exports as public test fixtures.
- [ ] Prepare the selected LiteRT-LM file `qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm` from revision `6aa2daf8aba4aa456797fb8040b36a3948bcfda7` (347,251,840 bytes; SHA-256 `2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139`; Apache-2.0), a compatible GGUF model for the alternate runtime, and the multilingual Whisper Tiny int8 ZIP accepted by `WhisperTinyModelPack`. Record source, license, file size and SHA-256 for each.

## First launch and navigation

- [ ] App installs and opens without parsing, package or migration errors.
- [ ] Home opens directly into the Local AI chat; no model is required merely to see the chat surface.
- [ ] Launcher icon uses the approved PhoenixOS artwork.
- [ ] Splash artwork does not bleed, stretch or remain over the home screen.
- [ ] Chat controls, People cards and navigation remain compact and readable at default display size.
- [ ] Dark mode is the default; the Settings appearance switch changes the theme consistently.
- [ ] Force-stop and relaunch; verify the app returns to a usable state without losing the archive.

## Local-only and model runtime

- [ ] Import the exact selected Qwen3 INT4 No-Think `qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm` from local storage; verify no bundled weights or automatic model download is required.
- [ ] Select LiteRT-LM in Settings, run a normal English prompt, restart, and verify the selection persists.
- [ ] Import a compatible GGUF model locally, switch runtime in Settings, run the same prompt, and verify the selected engine is actually used.
- [ ] Switch between engines repeatedly; verify the previous engine releases resources before the next engine starts.
- [ ] Test generation cancellation, app background/foreground, screen-off, force-stop and runtime shutdown during generation.
- [ ] Repeat chat in airplane mode after model setup. No cloud account or network connection should be required for local inference.
- [ ] Use Hindi and Hinglish as input; verify comprehension while the default answer remains English. Request Hinglish output explicitly and verify only that requested response uses Hinglish.
- [ ] Evaluate the No-Think model on multi-step People-analysis prompts; record limitations and verify it does not invent relationships when its reasoning capacity is insufficient.
- [ ] Observe memory, heat, responsiveness and Android process survival during model load, chat and long archive analysis. Record peak memory where tooling permits.
- [ ] On the 4 GB device, repeat load/unload and inference cycles under storage and memory pressure; look for crashes, ANRs, stale native allocations and steadily increasing memory use.
- [ ] Verify model replacement/import rejects invalid or incompatible files without deleting the previously working model.
- [ ] Verify temporary media/model staging files are cleaned after success, cancellation and failure.

## Import and archive checks

Use small, synthetic or properly redacted sample exports first.

- [ ] Import a WhatsApp export and verify messages and sender attribution.
- [ ] Import an Instagram/Meta export and verify supported threads and sender attribution.
- [ ] Import a second export and verify it adds to the cumulative archive rather than replacing previous imports.
- [ ] Verify the user's own sender identity can be selected once and is not shown as a separate contact after linking.
- [ ] Verify duplicate messages across overlapping imports do not inflate conversation counts or create duplicate people.
- [ ] Restart the app and verify messages, source provenance and identity links persist.
- [ ] Verify screenshot parsing only attributes sender/bubble when layout evidence is clear; ambiguous content must not be silently invented.
- [ ] Verify unsupported or malformed records produce an understandable error without corrupting prior imports.
- [ ] Verify Telegram remains contacts-only/non-AI and is not fed into AI analysis.

## People intelligence and relationship review

- [ ] After import, verify indexing and analysis start without requiring the user to manually configure queues or press a separate analysis command.
- [ ] Verify analysis progresses through old and new linked history in bounded, resumable pages, not only the latest handful of messages.
- [ ] Force-stop during analysis, relaunch, and verify work resumes without losing or double-counting completed pages.
- [ ] Verify People cards use simple language and distinguish established facts, AI observations, user corrections and pending suggestions.
- [ ] Open evidence and confirm each excerpt belongs to the named sender and exact linked conversation.
- [ ] Verify uncertain relationship suggestions remain unconfirmed until the user explicitly accepts them.
- [ ] Confirmed relationships should appear on the map only after explicit confirmation.
- [ ] Dismiss a suggestion and verify it does not remain pending or reappear without new evidence.
- [ ] Import contradictory evidence and verify stale hypotheses are withdrawn or updated without creating duplicate people.
- [ ] Correct a sender-to-person mapping and verify stale derived evidence is invalidated and analysis resumes safely.
- [ ] Verify insufficient evidence results in no invented relationship or unsupported certainty.

## Storage, lifecycle and safety

- [ ] Check app storage before and after importing a small archive; cache cleanup must not delete source archives, messages or imported model files.
- [ ] Verify temporary media is cleaned after analysis and that large media is not unnecessarily retained.
- [ ] Background the app during inference and analysis; verify lifecycle cancellation and resume behavior remain stable.
- [ ] Verify no unexpected network access is required for chat, archive analysis or model use.
- [ ] Do not test full database wipe on a primary device containing personal data. Use a disposable test install and test-only data.
- [ ] Confirm wipe requires the intended explicit confirmation and device authentication.
- [ ] Backup/restore and app lock remain out of scope while suspended.

## Results to record

For each device, record Android version, install/upgrade result, build identity and SHA-256, first-launch result, model file identities and import outcomes, runtime switching, model-load time, peak memory/heat observations, import counts, analysis-resume behavior, relationship-review results, crashes/ANRs and UI defects. Redact phone numbers, message content, usernames and other personal data from diagnostics shared publicly.
