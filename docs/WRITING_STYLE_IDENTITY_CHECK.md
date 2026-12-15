# Writing-Style Identity Check

## Purpose and limits

The Writing-Style Identity Check compares writing patterns in a selected message sample with a baseline of messages the user has explicitly approved as their own. It is a review aid only. It does not identify an author, prove impersonation, or calculate the probability that another person wrote a message.

A different topic, mood, language, audience, device, or situation can naturally change someone's writing style. Review the actual messages and context before drawing conclusions.

## Trusted baseline

- Only outgoing messages explicitly marked **Approve** are included.
- Rejected, uncertain, incoming, blank, and unreviewed messages are excluded.
- The conversation being checked is excluded from the baseline to reduce self-contamination.
- At least 30 approved baseline messages and 8 non-empty sample messages are required.
- Repeated persisted sample rows are collapsed by database ID, keeping the newest timestamp (later input wins ties); unsaved rows are retained individually.
- Review decisions are stored in the encrypted local archive and can be changed or undone from the review screen.

## Supported sample paths

1. **Archived conversation:** choose a conversation and compare its outgoing messages against approved samples from other conversations.
2. **WhatsApp text export:** import a supported WhatsApp .txt export, confirm the sender identity, and review outgoing messages before approving them.
3. **Screenshot OCR:** select screenshots, review the detected chat structure, and edit the extracted text so that only your own messages remain.
4. **Pasted text:** for other formats, paste only your outgoing messages, one message per line. Blank lines are ignored. Up to 2,000 lines are accepted. Pasted text is analysed in memory and is not added to the archive.

## Review action reliability

- A message's review controls are disabled while its decision is being saved, preventing rapid repeated taps from racing each other.
- Approve, reject, uncertain, and undo operations use one persistence path and refresh the recent-review list and trusted profile from the saved archive state.
- A failed save leaves the current decision and queue item unchanged, displays a retryable error, and re-enables the controls.
- Pasted samples are limited to 2,000 non-empty messages and 10,000 characters per message. Invalid source labels and timestamp overflow are rejected before sample objects are created.

## Signals

The analyzer compares average message length, average word length, vocabulary variety, short-message frequency, question frequency, exclamation frequency, emoji frequency, lowercase starts, greeting frequency, average sentence length, multi-sentence messages, punctuation variety, ellipsis usage, abbreviation usage, comma usage, and multi-line messages.

The displayed index is the average of normalized feature differences. A score of 30 or higher prompts review; it is not a calibrated identity score. Relative differences and percentage-point gaps are labelled separately. Evidence volume describes the number of messages available, not confidence in an author attribution.

## Privacy

Analysis is performed locally. Pasted sample text is not imported into the archive. The analyzer does not send message contents to a remote authorship service.

## Review queue hygiene

- Blank and whitespace-only outgoing messages are excluded from both the first review page and cursor-based follow-up pages. This keeps the queue focused on content that can actually contribute to a writing-style baseline.
- Cursor ordering uses the received timestamp and message ID together, so messages sharing a timestamp remain consistently ordered across pages.
