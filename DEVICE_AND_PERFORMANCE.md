# Device and performance plan

Target device: Lava Blaze 5G, 6 GB RAM, 128 GB storage.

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


## Two-device release gate

### Lava Blaze 5G
- Android 14, 6 GB RAM, 128 GB storage.
- Verify fresh install and upgrade without losing the existing encrypted archive.
- Exercise cumulative WhatsApp imports, Meta exports, People analysis, relationship-map navigation, local-model load/unload and cache cleanup.

### Poco C75
- 4 GB RAM, 64 GB storage.
- Verify fresh install and upgrade before loading a model.
- Repeat core navigation and import flows with a bounded sample archive; test no-model fallback, memory pressure and cache cleanup.
- Do not assume a model that runs on the Lava is suitable for the Poco.

Neither device is considered validated until the user has installed and exercised the signed standalone APK on the physical phone. A successful CI build is not device verification.
