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

## People list navigation

- Saved people can be filtered locally by display name without changing or merging identities.
- Imported sender labels can be filtered by sender label, conversation label, or their explicitly linked person.
- A one-tap filter narrows sender labels to unlinked participants, and the list reports the visible and total unlinked counts.
- Search and filtering are presentation-only: they do not alter identity links, profile evidence, or stored messages.
- People search reports the visible count and offers a one-tap clear action; participant search can reset its text query and unlinked-only filter together.
- Relationship-map search reports direct name matches separately from the expanded visible network, and clearing the query restores the bounded initial view.

## Connected profile navigation

- A person's confirmed relationship list can open the other saved person's profile directly.
- Profile navigation targets are derived only from manually confirmed relationship links and known saved people; unknown or unrelated IDs are excluded.
- Moving to a connected profile keeps a bounded in-dialog navigation trail (maximum 12 entries), so Back returns to the previous profile; closing the dialog clears that trail. Missing/deleted profile targets are skipped safely.
- Duplicate relationship rows do not create duplicate profile destinations; self-links and missing people are excluded, while the original confirmed-link order is preserved.


## Profile loading and conversation history reliability

- Switching the selected person clears the previous profile's message, communication-pattern, insight, evidence, and pending-update presentation before loading the new profile.
- Profile data loading rethrows coroutine cancellation instead of converting it into an ordinary failure result; this prevents a cancelled profile request from continuing to publish stale data.
- Recent conversation history loads in bounded pages of 20 messages. Older pages use a stable `receivedAt` plus message-ID cursor, avoiding offset shifts when newer messages arrive.
- Page merging uses message IDs to avoid duplicate previews while preserving the order already displayed.
- Accepting one pending insight proposal reloads evidence previews for any other proposals that remain pending.


## Profile conversation-history search

- People profiles can search the messages already loaded into the local history view by conversation label, sender label, outgoing "You" label, or message text.
- The result count explicitly distinguishes matching messages from total loaded messages.
- Search is local and presentation-only; it does not change sender links or stored message content.
- The UI clarifies that older pages must be loaded before they can be included in the search.


## Confirmed relationship edit integrity

- Relationship endpoints are normalized into a stable key regardless of selection order.
- Editing a legacy reverse-ordered relationship removes its old key before saving the normalized key, avoiding a duplicate row.
- A proposed pair is checked against all existing relationships in either direction.
- Editing cannot silently overwrite a second existing relationship for the same two people; the UI explains that the duplicate must be resolved first.
- Blank IDs and self-links are rejected by the pair-normalization helper.


## Relationship editor save safety

- The relationship editor checks for an existing pair in either endpoint order before allowing a save.
- Legacy reverse-ordered keys are normalized on edit; the old key is deleted before the replacement is stored.
- A second relationship for the same pair is not silently overwritten; the user must resolve the duplicate explicitly.
- Saving is single-flight: the confirm action and editable controls are disabled while the database write is in progress.
- Save failures remain visible in the map status instead of silently closing the editor; coroutine cancellation is propagated.

- The relationship editor cannot be dismissed or have its selected endpoints changed while a save is in flight.


## Legacy relationship duplicate audit

- The relationship map draws each normalized person-pair edge once even if legacy data contains reverse-ordered or exact duplicate rows.
- The confirmed-connection list retains every stored row so users can inspect and explicitly remove duplicates rather than silently losing data.
- Duplicate pairs are counted and visibly marked for review.
- Blank and self-link records are not counted as valid duplicate person-pairs.
- Malformed relationship rows with blank endpoints or self-links are excluded from the graph but remain visible in the list with a repair/remove warning.


## Relationship map accessibility

- A horizontal, screen-reader-labelled people picker provides a non-canvas way to select any person in the current bounded map view.
- Selecting a person through the picker updates the same selected-person details as tapping a canvas node.
- The selected-person summary counts direct confirmed links in either endpoint direction and excludes self-links.
- Search remains the way to bring people outside the current bounded map page into view.


## Profile message direction filters

- Loaded profile history can be filtered to all messages, received messages, or messages sent by the user.
- Direction filters combine with the existing local text search; counts reflect the combined result.
- Resetting filters restores the unfiltered loaded page, and switching profiles resets both search and direction state.
