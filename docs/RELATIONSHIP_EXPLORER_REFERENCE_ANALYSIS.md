# Relationship Explorer and Person Card — reference analysis

Status: approved direction for the next People / Relationship Map implementation pass. This extends the existing Aurora UI and confirmed-relationship model; it does not replace the chat-first home screen.

Reference reviewed: https://ties.catforest.dev/en/starrail/Trailblazer

## 1. What the reference does well

The Star Rail Ties page is a compact relationship dossier, not simply a graph:
- It names a focal character and immediately summarizes two directional counts: who that character talks about, and who talks about that character.
- It separates outgoing and incoming sections rather than flattening all activity into an ambiguous “connection”.
- Each entry identifies the other character, the context/type of line (for example, “About” versus “Added to Team With”), and the actual source line.
- One person can have multiple entries, including different contexts or character variants. The page does not force all evidence into one generic relationship label.
- The detail is progressively disclosed: summary first, then individual evidence entries.

Important limitation: the reference is a curated game-data page. Its lines and labels are pre-authored source material, not a live inference from private conversations. PhoenixOS must reproduce the information architecture, not copy its game-specific content or treat message mentions as proof of a real-world relationship.

## 2. What PhoenixOS already has

The current integration branch already contains:
- A honeycomb-style Compose relationship map with bounded node rendering, search, filters, paging, pan/zoom and accessibility descriptions.
- A Map/List alternative.
- Confirmed relationship links only on the graph; pending AI relationship suggestions are reviewed separately and can be inspected, confirmed or dismissed.
- Evidence previews for relationship suggestions.
- People profiles and compact People Intelligence sections documented in the existing UI direction.

Relevant implementation: `app/src/main/java/app/socialos/RelationshipMapCard.kt`, relationship suggestion entities/DAO and the People/profile screens. Extend these; do not create a parallel graph or a second People-card system.

The current map is not yet equivalent to the reference. Its honeycomb is a bounded page of people and confirmed links, rather than a focal-person dossier with directional interaction evidence. It currently does not present a clear “sent by this person / sent by others about this person” evidence view. The confirmed relationship graph and conversation-derived interaction evidence are different data concepts and must remain visually and semantically distinct.

## 3. PhoenixOS target experience

### A. Person card — the character dossier

Each person gets one recognisable, compact card:
- Avatar/photo if already imported locally and available; otherwise a generated initials treatment. Never fetch profile images from the network.
- Display name and optional platform/account identifiers in secondary text.
- A plain-language relationship label only when user-confirmed. Otherwise show “Relationship not confirmed”.
- A concise interaction summary with a time qualifier, such as “Last conversation …” or “Frequently messages you”; do not manufacture closeness scores.
- A small number of useful AI observations (communication style, recurring topics, preferences, plans/follow-ups), each labelled as user-confirmed, user-corrected, or AI-observed.
- A visible “See evidence” affordance for every nontrivial observation. Evidence opens the exact local messages, source and date.
- A compact Connections preview linking to the same relationship explorer.

Do not turn the card into a dense dashboard. Keep the overview concise and let sections expand on demand.

### B. Focal-person relationship explorer

When a person is selected, make them the clear focal node in the centre of the honeycomb. Arrange directly connected people around them. Tapping a node opens that person's existing profile; selecting an edge opens the evidence/details panel.

The map should offer two clearly labelled lenses:

1. **Confirmed relationships** — only user-confirmed person-to-person relationship links. Preserve the existing rule that AI suggestions never appear as confirmed edges. Suggested links stay in the review panel until the user confirms them.
2. **Conversation activity** — evidence-backed interaction directions, separate from relationship status:
   - Messages exchanged directly between the focal person and another person.
   - Explicit mentions by the focal person of another person.
   - Explicit mentions of the focal person by another person.

Do not infer that a person “talks about” someone from group-chat co-membership, shared topics, reply proximity or mere presence in an imported group. Mention detection must have an actual message/evidence reference and should be labelled as a mention, not a confirmed relationship. If a name is ambiguous, do not attribute the mention automatically.

### C. Directional evidence dossier

Below the map (or in a compact bottom sheet on small screens), use the reference's directional structure:
- “Messages from [person]” / “Messages to [person]” for direct exchanges, where sender and recipient can be established.
- “People [person] mentions” for explicit outgoing mentions.
- “People who mention [person]” for explicit incoming mentions.

Each row should show:
- Person identity and context label.
- A short, locally stored evidence excerpt, with date and source app.
- A count only when deterministically calculated from indexed messages.
- Expand/collapse for multiple evidence items, sorted chronologically or by relevance with the sort mode visible.

Do not display full chat histories inside the map. The evidence row opens the existing conversation archive at the matching message.

### D. Filters and orientation

Keep controls compact:
- Search people.
- Filter by evidence kind (direct exchange, outgoing mention, incoming mention) or confirmed relationship type.
- Time range (recent / all time) only when query support is real.
- Map/List switch and an always-available accessible list alternative.
- A small legend distinguishing confirmed links from interaction evidence and pending suggestions.

Do not overload the map with every archive contact. Keep a focal-person view and bounded visible nodes; search and paging remain available.

## 4. Evidence, trust and privacy rules

- A conversation mention is evidence of a mention, not evidence of friendship, trust, conflict or relationship status.
- Group membership and co-occurrence are not relationship evidence.
- Every AI observation and relationship hypothesis retains source-message IDs and provenance.
- User-confirmed and user-corrected facts remain distinguishable from AI observations.
- Contradictory or time-varying claims remain separate/reviewable; never silently overwrite a confirmed relationship.
- Never invent quotes, dates, counts, message direction or relationship labels.
- Evidence is read from PhoenixOS's local archive. Do not add a network dependency, cloud graph, external profile lookup or telemetry.
- Telegram remains contacts-only and excluded from AI analysis.
- Source deletion must remove/invalidate derived mentions and evidence so deleted messages cannot remain visible in cards or the map.

## 5. Visual treatment

- Keep the approved Aurora Dark × Glassmorphism system: layered dark surfaces, restrained violet/cyan/plum accents, readable text and compact spacing.
- Make the focal person visually distinct with one stronger outline/highlight; keep surrounding nodes simple and lightweight.
- Use directional arrows or clearly named sections only for interaction evidence. Confirmed relationship edges remain undirected unless the relationship model explicitly supports direction.
- Tapping a node/edge should have a clear selected state and accessible content description.
- Prefer a bottom sheet/detail panel on phones over tiny text labels around every node.
- No blur, shader, per-node shadow, continuous animation or heavy graph library. Respect 4 GB devices and local model memory pressure.

## 6. Implementation sequence

1. Inspect and extend the existing Person profile and `RelationshipMapCard`; do not duplicate them.
2. Audit the archive schema/DAO for sender, conversation participants, explicit mention candidates, timestamps and stable message IDs. Identify what can be computed deterministically today and what requires a new indexed evidence record.
3. Add a small domain model for directional interaction evidence with source-message provenance. Keep it distinct from `RelationshipLink` and `RelationshipSuggestion`.
4. Add DAO queries and bounded pagination; never load the whole archive into Compose state.
5. Implement the focal-person honeycomb and directional dossier, then connect node selection to the existing People profile.
6. Add tests for directionality, ambiguous names, duplicate messages/imports, group-chat false positives, deletion invalidation, paging and accessibility.
7. Add screenshot/task tests and profile frame time, allocations and memory on emulator; complete physical-device checks on Poco C75 and Lava Blaze 5G before release.

## 7. Acceptance checklist

- [ ] Selected person is the clear centre of the honeycomb.
- [ ] Incoming and outgoing activity are separate and correctly attributed.
- [ ] Direct exchanges are not confused with mentions.
- [ ] Mention evidence opens the exact source message.
- [ ] Group membership/co-occurrence never creates a relationship claim.
- [ ] Confirmed relationships remain separate from AI suggestions and interaction activity.
- [ ] Person card distinguishes user-confirmed, user-corrected and AI-observed facts.
- [ ] Counts and summaries are derived from indexed records, never model-invented.
- [ ] Map/List, search, paging, accessibility and low-memory behaviour remain usable.
- [ ] Deleting a source message invalidates its derived evidence.
- [ ] No cloud, network, new heavy dependency or model auto-download is introduced.


## 8. Source-model audit (2026-12-29)

The archive schema was inspected before proposing a new index:
- `SocialMessage` currently stores `id`, `platform`, `sender`, `body`, `receivedAt`, `conversationKey`, `isOutgoing` and `occurrenceIndex`. It has no recipient/addressee field.
- `participant_contact_links` maps a sender label in one conversation to a canonical `ContactIdentity`; `participant_aliases.isSelf` identifies the user's own sender labels.
- Existing `ArchiveDao.contextMessagesForContact` / paged variant already retrieves the selected person's authored messages and the user's outgoing messages in those linked conversations. This is a useful basis for a conversation-activity timeline, but in a group conversation it cannot prove that an outgoing message was addressed specifically to that person.
- Existing relationship suggestion evidence is tied to AI-proposed relationship hypotheses. It must not be reused as a generic mention index.
- No dedicated explicit-mention evidence entity/index was found in the inspected archive schema/DAO. A future implementation needs a separate, message-linked evidence record and a bounded backfill/index queue.

Implementation consequence: label group-chat activity as “messages in shared conversations” unless a one-to-one conversation or explicit recipient is established. Do not use “messages to [person]” when the archive cannot establish the addressee. Mention detection must be a separate candidate signal with exact message provenance, conservative name/alias matching, ambiguity handling and user review where attribution is uncertain. This pass does not add schema or code.
