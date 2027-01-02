# Explicit mention evidence

Status: conservative detection foundation implemented; persistent integration and review UI remain open.

## Safety and attribution rules

- A candidate is created only from an explicit `@alias` token in an incoming archived message.
- The evidence keeps the exact message ID, conversation key, author label and observed timestamp.
- Aliases must be explicitly confirmed and supplied by the caller. Display-name similarity, fuzzy matching, group co-presence, reply order and message volume are not evidence.
- Matching is case-insensitive but exact. Unknown aliases are ignored.
- If the same alias maps to more than one canonical person, the result remains unresolved and carries the candidate contact IDs for user review. It never silently chooses one.
- Outgoing messages are excluded because they do not establish who the sender intended to address.
- The detector is deterministic, local-only and performs no model inference.

## Current implementation boundary

`ExplicitMentionEvidenceDetector` is a pure extraction component with unit tests. It is not yet connected to Room persistence, People Card display, or a user-facing ambiguity-review flow. Therefore it does not currently create relationship edges or change confirmed relationships. The next integration batch should persist message-linked mention observations with a schema migration, expose reviewable unresolved aliases, and render exact source excerpts in the relevant People dossier.

## Acceptance cases

- Exact confirmed @alias -> resolved message evidence.
- Alias shared by multiple contacts -> unresolved ambiguity, no guessed identity.
- Unknown alias or plain name without @ -> no evidence.
- Outgoing message -> no evidence.
- Invalid message ID -> no evidence.
- Repeated same token in one message -> one deduplicated evidence item.
- Case-insensitive exact token match; no substring match.

This feature is a mention signal only. It must never be promoted to a relationship fact without independent evidence and user confirmation where identity is ambiguous.


## 2027-01-02 hardening follow-up

- Reject a mention candidate when the message has no conversation key, because an evidence item without a conversation source cannot be reliably reviewed or traced.
- Require the `@` token not to be embedded directly inside a letter/number/dot/underscore sequence. This prevents an email-address suffix such as `user@sam` from being mistaken for an explicit `@sam` mention.
- Added a regression covering both cases. The test-only workflow run [#937](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53283987742) is in progress; do not treat the hardening follow-up as verified until it passes.


## 2027-01-02 token-boundary regression correction

- The first email-suffix regression also exposed that the original token pattern consumed a sentence-final period as part of a handle, causing a valid `@sam.` mention to fail alias lookup.
- Updated the token pattern to require a non-period final handle character while retaining internal dots and hyphens. This rejects email-address suffixes and keeps ordinary sentence punctuation outside the handle.
- Added separate tests for email-address false positives and a valid mention followed by sentence-final punctuation.
- Earlier run #937 failed at the original combined test. The corrected head is `0fdcb3b89caeb99765d1ff1412ac248725eea71b`; test-only run [#941](https://github.com/ragi-nova-arctrus-phoenix-A/PhoenixOS/actions/runs/53284643233) is now running. Do not mark the correction green until it passes.
