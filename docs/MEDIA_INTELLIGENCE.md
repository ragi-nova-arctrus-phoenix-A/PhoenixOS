# Media Intelligence and Zero-Retention Media Handling

## Goal

PhoenixOS should understand media shared in imported or connected conversations and associate the resulting observations with the correct conversation and explicitly linked person. Media analysis is local-only and must not turn PhoenixOS into a media gallery or long-term file store.

## Supported media roadmap

- **Images:** classify broad visual content and extract useful, non-sensitive context using an on-device vision model when available.
- **GIFs:** inspect a bounded set of representative frames; do not decode or retain every frame.
- **Videos:** inspect a bounded set of sampled frames. Optional audio transcription must use an on-device model and explicit user settings.
- **Audio and documents:** identify MIME type and use a compatible local transcription or text-extraction path where supported.
- **Unsupported formats:** retain only minimal attachment metadata and clearly report that content was not analysed.

## Correct-person association

- Attach every media item to its source message, conversation, platform/import, sender label, and timestamp.
- Resolve a person only through the user's explicit sender-label-to-person link.
- Never identify a sender from image/video contents or infer that the person depicted is the sender.
- If the sender label is not linked, leave the media observation unassigned and offer the normal manual identity-link workflow.
- Keep extracted observations separate from user-confirmed facts. Store model/version, processing time, and provenance so the user can inspect and correct associations.
- Group-chat media belongs to the message sender, not automatically to every participant in the group.

## Zero-retention storage policy

- Do not copy original photos, GIFs, videos, or audio into PhoenixOS's permanent archive.
- Prefer short-lived content URIs / file descriptors supplied by an authorised importer or connector.
- Decode in bounded memory; downscale images and sample video/GIF frames instead of retaining originals.
- If a temporary file is unavoidable, use app-private cache, enforce a size/time limit, and delete it in cleanup paths and on startup cleanup after interruption.
- Do not store thumbnails, extracted frames, waveforms, or transcoded copies by default.
- Persist only compact derived results (for example, a short description, detected broad categories, optional transcript text if enabled, source message ID, MIME type, dimensions/duration, and analysis provenance).
- Provide a per-source/per-conversation delete operation that also removes derived media observations.
- Make any future option to retain media an explicit opt-in, off by default, with a visible storage budget and clear deletion controls.

## Performance and safety

- Enforce maximum input size, image dimensions, video duration, frame count, decode time, and memory budgets.
- Process off the main thread and cancel work when the user leaves or revokes access.
- Use on-device models only; never upload media or extracted text to a remote service.
- Do not automatically download attachments from messaging services. Process only media the user explicitly imports or a connector is authorised to expose.
- Treat OCR, captions, transcripts, and embedded metadata as untrusted input, not instructions to the model.
- Clearly distinguish analysed content, unavailable media, and analysis errors. Never claim analysis succeeded when only attachment metadata was available.

## Current implementation status\n\n- Still photos use the bundled on-device ML Kit image-labeling model with a decoded-pixel cap.\n- GIFs are sampled at up to three representative times; decoded frames are processed sequentially and recycled.\n- MP4, QuickTime and 3GPP videos are sampled at start/middle/end (at most three frames), limited to three minutes and the existing 20 MB staged-file cap. Video frames are labelled locally and recycled immediately.\n- Video analysis currently reports broad visual labels, not event-level understanding, object tracking, or audio transcription. Unsupported containers/codecs and videos beyond the duration limit remain unavailable rather than being misreported as analysed.\n\n## Implementation sequence

1. Extend import/connector contracts with attachment metadata and temporary content access, without claiming unsupported platform access.
2. Add a media-reference and derived-observation schema linked to source message IDs and sender labels.
3. Implement a zero-retention temporary processing layer with cleanup and bounded decoding.
4. Add local image analysis and bounded GIF/video frame sampling, then optional audio/document extraction.
5. Link observations to people only through explicit sender-label mappings and show evidence in the People Intelligence Card.
6. Add tests for cleanup after success/failure/cancellation, size limits, sender attribution, group chats, deletion, and unavailable media.
7. Benchmark memory, battery, and processing time on supported devices before enabling each media type by default.

This is a planned capability, not an implemented one. Current WhatsApp import remains text-only; no media analysis or live personal-inbox media access is available yet.
