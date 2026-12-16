# Device and performance plan

Primary test device: Lava Blaze 5G, Android 14, 6 GB RAM, 128 GB storage.\nSecondary low-memory target: Poco C75, 4 GB RAM, 64 GB storage.

## Lightweight strategy
- Keep the app event-driven; do not poll social apps continuously.
- Store only notification text that the user has opted to retain.
- Add configurable retention and a one-tap purge before daily use.
- Paginate inbox queries; never load the full database into memory.
- Avoid background AI. Generate replies only when requested.
- Keep one small quantized local model loaded only during reply generation, then release it.
- Offer templates and local style rules as a no-model fallback.
- Do not download large model files automatically.
- Do not add INTERNET permission unless a later, reviewed platform integration requires it.

## Model selection
Start with a small quantized model (roughly 1B-class) only after an on-device benchmark. A 6 GB RAM phone should not be assumed capable of running a large language model comfortably alongside Android and social apps. If memory pressure, latency or heat is poor, use a rule/template reply engine.

## Android Messages
Notification capture is not full SMS/RCS access. Full SMS access and sending require separate permission/role design, user consent and compliance with Android and Play distribution policies.


## Two-device readiness gate

The two target profiles must be checked separately; passing a build or unit test is not proof of device compatibility.

### Lava Blaze 5G (primary)
- Confirm install, first launch, database creation/unlock and upgrade from an existing app install.
- Exercise cumulative imports, identity linking, People profiles, relationship map paging, and Local AI without clearing prior imported data.
- Measure cold/warm screen entry, map interaction, import peak memory, and local model load/release behaviour.

### Poco C75 (constrained-memory target)
- Confirm install and database startup before attempting any model load.
- Exercise the same core navigation and import flows with a small test dataset first.
- Check that map paging, archive pagination and bounded media processing remain responsive.
- Verify graceful no-model/template fallback under memory pressure; do not assume a model that runs on the Lava will run here.

### Release gate and UI polish
- No device check is marked complete until a real install and interaction pass has been performed on that device.
- Keep backup/restore, startup recovery coordination and rollback workflows out of scope while their suspension remains in force.
- Final visual pass remains a separate coordinated phase: consistent typography/spacing, adaptive launcher icon and splash verification, reduced-motion-aware transitions, and screen-reader/touch-target checks across phone sizes.
- Avoid adding decorative animation to import, database, or model-loading operations; progress and cancellation states must remain clear and responsive.
