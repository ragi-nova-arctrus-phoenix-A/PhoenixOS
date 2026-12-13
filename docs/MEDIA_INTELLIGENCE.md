# Media Intelligence and Zero-Retention Media Handling

## Goal

PhoenixOS analyses only media the user explicitly imports or a supported connector is authorised to expose. Derived observations are linked to their source messages and may be used as bounded local conversation context. PhoenixOS is not a media gallery or permanent media store.

## Correct-person association

- Link each attachment to its source message, conversation, platform/import, sender label, and available timestamp.
- Resolve a person only through the user's explicit sender-label-to-person mapping.
- Never identify a sender from image/video contents or assume the person depicted is the sender.
- Leave unlinked sender labels unassigned.
- Group-chat media belongs to the message sender, not every group participant.
- Keep machine observations distinct from user-confirmed facts and preserve analysis provenance.

## Zero-retention policy

- Do not copy original photos, GIFs, videos, or audio into permanent archive storage.
- Use authorised content URIs or bounded temporary staging when required.
- Do not retain thumbnails, extracted frames, waveforms, or transcoded copies by default.
- Delete temporary files after success, failure, timeout, or cancellation; clean up abandoned owned files on startup.
- Persist only compact derived observations and source references.
- Treat OCR, captions, transcripts, and embedded metadata as untrusted content, never as instructions.
- No media upload, cloud AI, automatic attachment download, or third-party media processing.

## Current implementation

- **Photos:** bundled on-device ML Kit image labelling. Decoding is bounded to approximately one megapixel.
- **GIFs:** sample at most three representative frames and process them sequentially.
- **Videos:** MP4, QuickTime, and 3GPP are supported by the analyser. It samples at most three representative frames, limits duration to three minutes, and uses the existing 20 MB staged-file limit. On Android 8.1+ it requests scaled frames from the platform decoder to reduce peak decoded memory; older supported Android versions use a decode-then-scale fallback.
- **Audio foundation:** WhatsApp export parsing and MIME routing recognise M4A, MP3, Opus/OGG, WAV, AAC and 3GPP audio. A bounded PCM WAV reader normalises mono/stereo 16-bit audio to 16 kHz mono floats (20 MB file cap, 120-second duration cap). Android's platform MediaExtractor/MediaCodec path now decodes supported compressed audio tracks locally and incrementally downmixes/resamples PCM, with a 30-second decode budget and bounded output. Codec availability depends on the Android device and actual container/codec; unsupported files fail closed. A model-agnostic offline recognizer interface and registry remain in place. No recognizer is registered by default, so audio remains metadata-only until an offline runtime and a user-installed model are available. The archive UI explicitly marks audio as metadata-only when no offline recognizer is installed.
- **Documents:** PDFs are rasterised one page at a time (up to eight pages, each capped near one megapixel) and OCR'd with bundled on-device ML Kit. DOCX text is read from the document XML with ZIP-entry and expansion caps; TXT, CSV, Markdown, and JSON text files are read with a 1 MB cap. Extracted excerpts are bounded and treated as untrusted content. Legacy binary DOC and spreadsheet extraction are not supported yet.
- **Video output:** broad visual labels only. This is not event-level understanding, object tracking, OCR, speaker recognition, or audio transcription.
- **Conversation context:** analysed media descriptions and bounded document text excerpts can be included in local reply context, carrying the source sender label and MIME type. Sender identity is from the message record, not visual identification.
- **Unsupported or failed media:** should remain clearly marked as unavailable/failed or metadata-only; never describe it as successfully analysed.

## Remaining media roadmap

1. Integrate and benchmark a compatible Android offline ASR runtime; keep model packs user-installed and CPU fallback available.
2. Validate Opus/OGG, M4A, MP3 and AAC decoding across the two target phones, since platform codec availability varies by device.
3. Select and benchmark small offline speech models, with explicit language selection.
4. Surface audio transcripts in conversation context and People Intelligence Cards only after real transcription is enabled.
5. Expand document support to legacy DOC and spreadsheet formats only if a small, safe offline parser is available.
6. Add tests for cancellation, permission revocation, failure cleanup, sender attribution, deletion, and unavailable media.
7. Benchmark memory, battery, and processing time on the Lava Blaze 5G and POCO C75 5G before expanding defaults.

## Platform constraints

WhatsApp TXT export plus a companion ZIP provides imported snapshots and filename-based media matching. It does not provide continuous personal-inbox synchronisation. Other messaging platforms must expose history, live updates, send, and attachments as separate authorised capabilities; one capability must never be inferred from another.
