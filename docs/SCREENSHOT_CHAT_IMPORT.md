# Screenshot chat import

## Current workflow

PhoenixOS uses bundled on-device ML Kit Latin and Devanagari OCR to extract text and bounding boxes from a user-selected screenshot. A conservative parser then proposes message rows and incoming/outgoing sides using their horizontal positions. Both recognizers run locally; no OCR service receives the image. The Devanagari recognizer is optional: if its setup or processing fails, the successful Latin OCR result is retained, while coroutine cancellation still stops the import.

The Conversations section now provides a review-and-import path:

1. The user selects a screenshot through the Android document/content picker.
2. OCR and layout parsing run locally.
3. The user reviews and edits each detected message and can change its proposed side.
4. The user explicitly confirms one-to-one or group conversation type.
5. For a one-to-one chat, the user chooses an existing People profile or enters a name to create a new profile. No name-based match is silently accepted.
6. For a group chat, incoming rows are saved under an unassigned participant label. They are not attributed to a particular group member because the current parser does not reliably identify per-bubble sender labels.
7. The user confirms import. Message text and provenance are stored in the encrypted local archive.

The original screenshot image is not retained. Imported message timestamps are order-only placeholders based on import time because the current parser does not reliably recover original timestamps. The UI tells the user this before import. For a one-to-one screenshot, a confirmed existing People profile is linked to the new screenshot-source conversation so the messages appear in that person's cross-chat history; alternatively the user can create a new profile.

## Safety boundaries

- Bubble alignment is a suggestion, not identity proof. Centered or ambiguous rows require manual correction.
- A screenshot title is only a user-editable header candidate; it is not proof of a person's identity.
- Group membership is explicitly confirmed by the user. Group messages remain unassigned until individual sender labels can be established safely.
- One-to-one person association requires an explicit existing-profile selection or explicit new-profile creation.
- No person is identified from a face, avatar, photo, or other depicted visual content.
- OCR text is treated as untrusted imported conversation content.
- No screenshot image or remote URL is uploaded or stored by this workflow.

## Known limitations and next improvements

- Bundled Latin and Devanagari OCR are now included for English and Hindi-script text. Other scripts and robust code-switched OCR still need support and benchmarking. Bundled OCR models increase APK size; the trade-off must be measured on both target devices.
- Bubble grouping now requires nearby OCR lines to share a meaningful horizontal span before treating them as wrapped text in one bubble; this prevents vertically overlapping side-by-side bubbles from being merged. Left/right alignment remains heuristic and can be wrong across chat app themes, RTL layouts, accessibility scaling, forwarded messages, quoted replies, and unusual screenshot crops.
- The current review UI supports explicit one-to-one or group selection, but does not yet infer a reliable participant roster from group screenshots. Group incoming messages are intentionally kept unassigned until the user can confirm each sender.
- Timestamps, reactions, reply threading, deleted-message markers and attachment placeholders are not yet reconstructed. Duplicate detection is conservative and currently limited to exact overlaps of at least two adjacent rows.
- Multiple screenshots can be processed in user-selected order. Only exact text-and-side overlaps of at least two adjacent reviewed rows are removed; comparison normalizes whitespace only and preserves punctuation and case, while a single repeated row is preserved. Verify chronology and warnings.
- The current import creates a screenshot-source conversation and links a confirmed one-to-one person into their cross-chat People history. It does not silently merge text into a separate imported platform conversation.
- Future work should add multilingual OCR, better bubble grouping, participant-label extraction, stronger duplicate detection, and a clear user-confirmed merge/attach-existing-conversation action. The stitcher relies on manually ordered pages and exact text/side matches; it does not reconstruct original timestamps.
