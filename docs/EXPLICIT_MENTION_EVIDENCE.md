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
