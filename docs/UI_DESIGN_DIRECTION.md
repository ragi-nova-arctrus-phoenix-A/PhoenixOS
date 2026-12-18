# PhoenixOS UI design direction

Status: proposed design system for discussion. Existing screens are not being removed or functionally simplified until the replacement layout is agreed and regression-checked.

## Product feel

PhoenixOS should feel like one quiet, capable personal intelligence workspace—not a collection of unrelated admin panels. The UI should prioritise clarity and evidence over decoration. Use a restrained dark-first palette, consistent spacing, readable message typography, clear hierarchy and a small number of predictable actions.

## Shared shell

- Keep Local AI as the landing destination.
- Use one consistent navigation drawer with short labels and simple icons: Local AI, Chats, People, Relationship Map, Communication Profile and Settings.
- Every destination shares the same top bar, content margins, card radius, typography scale, divider treatment and button styles.
- Keep primary actions visible; put advanced filters and secondary controls behind clearly labelled expandable sections.
- Use the same loading, empty, error, confirmation and retry patterns throughout.
- Avoid gradients, large hero banners, excessive chips and nested cards unless they communicate meaningful state.

## Screen-by-screen direction

### Local AI
- A familiar chat layout: compact app bar, conversation title/scope, readable message bubbles, streaming response, composer fixed at the bottom.
- Show model status in a small unobtrusive status row. Keep model import and engine selection in Settings.
- Keep context scope visible but compact; advanced context controls collapse by default.
- Make Stop, retry and new-chat actions predictable. Do not expose internal model/runtime terminology in ordinary chat.

### Chats
- Present imported conversations as a clean searchable list with name, platform, latest message date and a small unread/attention indicator only when meaningful.
- Filters should be a single compact row or bottom sheet. Avoid showing raw import IDs or technical metadata in the main list.
- Conversation detail should use familiar message bubbles, clear date separators and a concise source label.

### People
- Use a simple directory: avatar/initials, name, one-line relationship summary and last interaction.
- A People Intelligence Card should open as a readable profile, not a dashboard. Sections: Overview, How you communicate, Shared topics, Plans and follow-ups, Connections, Evidence.
- Separate confirmed facts, machine observations and user corrections with plain labels and distinct visual treatment. Never make confidence look like certainty.
- Keep long evidence and source-message details behind See evidence.

### Relationship Map
- The map is a discovery surface, not the only way to navigate relationships.
- Provide a simple list alternative and clear filters for confirmed vs suggested links.
- Tapping a person opens the same People profile. Tapping a link shows its evidence and confirmation state.
- Do not render inferred relationships as confirmed edges. Use restrained line styles and a legend.

### Communication Profile
- Lead with a plain-language summary of the user's communication style.
- Show a few understandable traits with examples and source coverage, not a wall of scores.
- Keep writing samples and deviation reviews in a separate expandable section.
- Explain uncertainty and insufficient sample size in ordinary language.

### Imports
- Use a guided, linear flow: choose source → preview → identify self/participants → review matches → import.
- Keep technical parser details out of the main path; show actionable warnings and clear retry steps.
- Make cumulative imports and duplicate handling understandable without exposing database terminology.

### Settings
- Group into short sections: Appearance, Local AI model, Language, Storage and privacy, About.
- Model selector should explain file type, model status, memory requirements and compatibility in plain language.
- Storage should show cache usage and a safe clear-cache action with a confirmation only when needed.
- Privacy section should state what stays on-device and what permissions are used.

## Interaction and accessibility rules

- One primary action per screen; secondary actions should not compete visually.
- Use plain language and consistent verbs.
- Keep touch targets comfortably large and avoid tiny icon-only controls for important actions.
- Support small screens and 4 GB devices without forcing long, nested scrolling.
- Use accessible content descriptions, visible focus/selection states and sufficient contrast.
- Prefer progressive disclosure over adding more controls to already busy screens.

## Rollout plan

1. Build a shared component/style layer and standardise the shell.
2. Redesign People and People Intelligence Card, preserving evidence and correction workflows.
3. Redesign Chats and Imports, preserving all parser and source metadata in secondary views.
4. Redesign Relationship Map with a list alternative and confirmed/suggested distinction.
5. Simplify Communication Profile and Settings.
6. Run screenshot comparisons and task-based navigation checks on both target phones before replacing each legacy screen.

No existing feature should be deleted merely to make a screen look simpler. The design must reduce cognitive load while preserving the underlying capability.
