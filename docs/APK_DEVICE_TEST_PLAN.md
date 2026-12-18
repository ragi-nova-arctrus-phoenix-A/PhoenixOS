# PhoenixOS APK device validation plan

This plan is for the first standalone ARM64 debug APK built from the Cycle 18 integration branch. Automated CI can validate compilation, tests, APK integrity and package metadata; it cannot replace physical-device checks.

## Target devices

| Device | Known configuration | Primary risk to watch |
|---|---|---|
| Lava Blaze 5G | Android 14, 6 GB RAM, 128 GB storage | Existing-install upgrade/signature compatibility, model load and archive responsiveness |
| Poco C75 | 4 GB RAM, 64 GB storage | Peak memory, background process survival, storage pressure and long-import responsiveness |

## Before installation

- [ ] Confirm the APK is a single standalone `arm64-v8a` package, signed, ZIP-valid, aligned, and reports application ID `app.socialos`, min SDK 26, target SDK 35, version 0.2.0 (2).
- [ ] Record the APK SHA-256 and file size.
- [ ] This CI workflow uses Android's generated debug signing key and does not persist a private signing keystore between runs; an APK from this run may not be accepted as an in-place update over an APK signed elsewhere or by an earlier ephemeral runner.
- [ ] On the Lava, do not uninstall an existing PhoenixOS installation merely to get around an update-signature error. Stop and report the exact Android installer error first; uninstalling would remove local app data. Test a clean install on the Poco first if it has no PhoenixOS data to preserve.
- [ ] Install on the Poco as a clean install if no PhoenixOS data needs preserving there.
- [ ] Keep the Qwen3 0.6B model file available locally for the model-load checks. Do not download conversation data or model content through PhoenixOS.

## First launch and navigation

- [ ] App installs and opens without a parsing or package error.
- [ ] Installed launcher icon is the PhoenixOS artwork.
- [ ] Splash artwork does not bleed, stretch, or remain over the home screen.
- [ ] Home opens directly into the Local AI chat; other destinations remain in the side navigation.
- [ ] Text, controls and People cards remain compact, readable and understandable at default display size.
- [ ] App remains usable after force-stop and relaunch.

## Local-only and model checks

- [ ] Load the imported Qwen3 0.6B `.litertlm` model from local storage.
- [ ] Verify the model can be selected in Settings and the selected model remains selected after restart.
- [ ] Ask a normal English question and check that the answer is relevant, direct and not blindly agreeable.
- [ ] Use Hindi and Hinglish chat text as input; verify comprehension while the default response remains English.
- [ ] Request a Hinglish reply explicitly and verify that only that requested reply switches to Hinglish.
- [ ] Repeat a basic chat test in airplane mode after model setup. No cloud account or network connection should be required for local inference.
- [ ] Observe memory use, heat, responsiveness and whether Android kills the app during model load or longer analysis. Record peak memory if Android tooling is available.

## Import and archive checks

Use a small, non-sensitive sample export first; do not start with the entire personal archive.

- [ ] Import a WhatsApp export and verify messages are identified and attributed to the correct sender.
- [ ] Import a Telegram export and verify sender attribution.
- [ ] Import an Instagram data export when a suitable sample is available.
- [ ] Import a second file and verify it adds to the existing archive rather than replacing prior imports.
- [ ] Link the user's own sender identity once; verify it is not shown as another person.
- [ ] Restart the app and verify imported messages and links persist.
- [ ] Confirm screenshots are parsed as conversations only when sender/bubble attribution is sufficiently clear.
- [ ] Confirm unsupported or ambiguous records are reported honestly rather than silently invented.

## People Intelligence and relationship review

- [ ] Trigger post-import analysis with the local model ready.
- [ ] Confirm analysis continues across imports and older archive messages, not only the latest handful of messages.
- [ ] Confirm People cards use simple language and do not overwhelm the first view.
- [ ] Confirm relationship suggestions show as unconfirmed and never appear as confirmed map links automatically.
- [ ] Open evidence and verify each cited message belongs to the named sender and the exact linked conversation.
- [ ] Confirm a user-approved relationship appears on the map only after explicit confirmation.
- [ ] Confirm a dismissed suggestion does not appear as pending.
- [ ] Import newer contradictory evidence and verify a stale hypothesis is withdrawn or updated without creating a duplicate.
- [ ] Correct a sender-to-person mapping and verify old suggestions based on that mapping are invalidated and analysis cursors restart safely.
- [ ] Check that uncertain or insufficient evidence produces no invented relationship.

## Storage, lifecycle and safety

- [ ] Check app storage before and after importing a small archive; confirm cache cleanup does not delete the archive.
- [ ] Force-stop during a non-destructive analysis and relaunch; verify the archive remains intact and work can resume.
- [ ] Verify the app does not need unrestricted background operation to remain usable.
- [ ] Do not test full database wipe on the primary device with personal data. If wipe validation is needed, use a disposable test install and test-only data.
- [ ] Do not enable backup/restore as part of this test; that work remains suspended.

## Results to report

For each device, record: Android version, install result, whether it upgraded an existing install, APK size, first-launch result, model-load result/time, memory/heat observations, import counts, relationship-review results, crash/ANR details, and screenshots of any UI defect. Redact phone numbers, message contents and other personal information from any diagnostic material shared publicly.
