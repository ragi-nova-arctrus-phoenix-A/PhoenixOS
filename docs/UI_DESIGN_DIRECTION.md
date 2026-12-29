# PhoenixOS UI design direction

Status: the Local AI home/main UI direction was already agreed in the earlier design cycle. This document preserves that decision and records the approved direction for the other destinations. It is not a proposal to replace the main UI.

## 1. Agreed visual identity — Aurora Dark × Glassmorphism

The selected direction is Option 4: Aurora Dark × Glassmorphism.

- Dark is the default theme. Settings provides Follow device, Dark and Light modes.
- The accent family is violet, cyan and plum, used with restraint.
- Use layered dark surfaces, translucent rounded cards and soft aurora colour diffusion.
- Keep the interface readable and calm. Glass is a material treatment, not a reason to reduce contrast.
- Preserve the agreed Local AI home layout. Do not redesign or restructure the main chat screen as part of the other-screen refresh.
- Remove privacy-marketing slogans/taglines from the visual UI. Explain actual privacy behaviour in Settings and documentation.

## 2. Performance-safe glass rules

PhoenixOS targets a Poco C75 with 4 GB RAM as well as a Lava Blaze 5G with 6 GB RAM. Aurora styling must not compete with local model inference.

Preferred baseline:
- Compose-native translucent fills with low alpha, subtle borders, soft tonal gradients and restrained highlights.
- Reuse a small number of static brushes/colour tokens; avoid allocating brushes or large paths on every recomposition.
- Prefer one or two ambient background layers per screen, not a stack of independently animated effects.
- Keep blur off by default. Do not apply backdrop blur to LazyColumn/LazyGrid items, message bubbles, long lists, relationship-map nodes or scrolling content.
- No animated full-screen shader, continuously moving gradient, per-frame canvas drawing, real-time refraction or chromatic dispersion in the default path.
- Avoid large offscreen compositing layers and unnecessary graphicsLayer effects.
- Use short, low-amplitude transitions for navigation and state changes. Respect system animator scale and reduced-motion/accessibility settings.
- Stop or suspend ambient animation when the screen is not visible or the app is backgrounded.
- Keep a fully opaque, low-cost fallback that looks intentional if an effect is unsupported or disabled.
- Do not retain generated blur bitmaps or decoded image layers in long-lived UI state.

Optional effects:
- A GPU-backed backdrop blur may be evaluated on Android 12+ for a few fixed, non-scrolling surfaces only. It must be behind a runtime capability switch and a simple opaque fallback.
- Any third-party effect dependency must pass license review, APK-size review, frame-time profiling and memory profiling on both phones before adoption.
- If profiling is inconclusive, ship the Compose-native translucent treatment instead of blur.

## 3. Shared design system

Build on a small shared token/component layer:
- Colours: deep graphite/blue-black base, layered surface tones, violet/cyan/plum accents, readable primary and secondary text, semantic success/warning/error.
- Shapes: a consistent rounded-card family, consistent dialog and sheet corners, restrained pill shapes for filters/status.
- Spacing: a small 4dp-based scale with shared screen gutters and section spacing.
- Typography: consistent title/body/caption roles; no oversized decorative headings on utility screens.
- Surfaces: AuroraSurface-style low-alpha fills, thin tonal borders and optional static accent glow. Opaque fallback is always available.
- Motion: shared short fade/slide/scale transitions, never continuous motion as decoration.
- State patterns: common loading, empty, error, retry, confirmation and disabled states.
- Accessibility: sufficient text contrast over glass, large touch targets, content descriptions, clear focus and selection states.

## 4. Main Local AI screen — preserve the agreed design

The main Local AI home/chat design is already agreed from the previous UI cycle. Retain its established layout and interaction model. Further work here is bug fixing, visual consistency and performance/accessibility polish only, not a fresh concept exploration.

## 5. Approved secondary screens

### 5.1 Chats / Conversation Archive
- Keep a clean searchable conversation list with person/group, platform, latest activity and useful context.
- Use restrained glass cards for list rows, with static accent details rather than blur. The archive now uses the shared low-cost Aurora surface and distinct translucent rows for selected and unselected conversations.
- Filters belong in one compact row or a bottom sheet.
- Conversation detail uses readable message bubbles, date separators and a clear source/platform label.
- Preserve import provenance and raw technical details in secondary detail views, not the primary list.

### 5.2 People and People Intelligence Card
- Directory rows/cards show avatar or initials, name, concise relationship summary and recent interaction.
- The profile opens as a readable information card, not a dense dashboard.
- Use sections: Overview, How you communicate, Shared topics, Plans and follow-ups, Connections and Evidence.
- Clearly distinguish user-confirmed facts, user corrections and machine observations. Do not rely on colour alone; use labels and accessible semantics.
- Confidence must never look like certainty. Keep source messages behind a clear See evidence action.
- Reuse the same glass surface treatment as Chats without adding multiple nested cards.

### 5.3 Relationship Map
- Preserve the honeycomb/network concept and improve legibility rather than replacing it.
- Provide a simple list alternative for users who do not want to navigate the graph. The current implementation now has a Map/List switch; list rows show only explicitly confirmed neighbours and can open the same People profile.
- Confirmed and suggested relationships must have different, labelled visual states and a visible legend. The current graph is confirmed-only and explicitly states that AI-suggested relationships are not displayed as facts; no unconfirmed edges are drawn.
- Tapping a person opens the same People profile. Tapping an edge opens evidence and confirmation state.
- Keep node rendering lightweight: avoid blur, shadows and continuous motion per node. Use static highlights and simple lines.

### 5.4 Communication Profile and Settings
- Communication Profile starts with a plain-language summary, then a small number of understandable traits and representative examples. The current screen now adds a deterministic summary derived only from the approved outgoing-message aggregates.
- Put writing samples and deviation reviews in expandable secondary sections. The current review and comparison tools are now behind a user-controlled "Review samples and tools" expansion; no analysis data is removed.
- Explain low sample size and uncertainty in ordinary language.
- Settings uses compact grouped sections: Appearance, Local AI model, Language, Storage and privacy, About.
- Model settings clearly show file format, engine, model state, compatibility and memory requirements.
- Storage shows cache usage and safe cleanup controls.
- Privacy states actual on-device behaviour and permissions without marketing slogans.

## 6. Imports and other utility screens

- Use a guided flow: choose source → preview → identify self/participants → review matches → import.
- Preserve cumulative import and duplicate handling.
- Show clear, actionable parser warnings and retry paths.
- Reuse the shared shell, tokens, cards and state patterns. Do not hide important import evidence to simplify appearance.
- WhatsApp, Meta, SMS-backup, vCard and Telegram contacts import cards now use the shared lightweight Aurora surface. Telegram's message-history scope remains blocked by the separate compliance gate; the contacts-only card stays explicitly non-AI.

## 7. Rollout and acceptance

1. Preserve the approved Local AI main screen.
2. Implement shared tokens and lightweight surface primitives without adding blur dependency.
3. Apply them to People and People Intelligence Card.
4. Apply them to Chats and Conversation Archive.
5. Refine Relationship Map with a list alternative and evidence-aware relationship states.
6. Refine Communication Profile, Settings and Imports.
7. Run screenshot comparisons, accessibility checks and task-based navigation tests on both devices.
8. Profile frame time, allocations, memory and battery with effects enabled and disabled.

Acceptance requires no regression in navigation, imports, evidence visibility, model inference or accessibility. A visual change is not complete until it has passed the performance and lifecycle gates.

## 8. Explicit exclusions

- Do not redesign the agreed Local AI home screen from scratch.
- Do not use continuous animated aurora backgrounds.
- Do not use backdrop blur in scrolling lists, chat bubbles or graph nodes.
- Do not make text translucent or sacrifice contrast for a glass appearance.
- Do not add a large visual-effects dependency before profiling.
- Do not remove existing functionality merely to reduce visual complexity.


## 5.5 Relationship Explorer — focal-person dossier (reference analysis, 2026-12-29)

The Star Rail Ties page (https://ties.catforest.dev/en/starrail/Trailblazer) is an information-architecture reference: a focal character, directional incoming/outgoing sections, contextual labels and source lines. PhoenixOS should adapt that structure to real conversation evidence, not copy game content or infer relationship status from mentions.

- Make the selected person the centre of the honeycomb; arrange directly relevant people around them.
- Keep **Confirmed relationships** separate from **Conversation activity**. Confirmed links remain user-approved and undirected unless the relationship model explicitly supports direction.
- Conversation activity has distinct directions: direct messages exchanged, explicit mentions made by the focal person, and explicit mentions of the focal person by others.
- A mention is only a mention. Group-chat co-membership, shared topics, reply proximity and co-occurrence never prove a relationship.
- Use a directional evidence dossier below the map or in a phone bottom sheet. Each item shows the other person, context, exact local evidence excerpt, date and source app, and opens the existing archive at that message.
- Person cards act as compact dossiers: local avatar/initials, name, confirmed relationship label or “not confirmed”, recent interaction, a few useful observations, and evidence links. Separate user-confirmed, user-corrected and AI-observed information.
- Preserve the existing Map/List switch, search, bounded node rendering, accessibility and pending-suggestion review. Extend the existing components; do not build a parallel graph or People-card system.
- No external profile images, cloud graph, network service, heavy graph dependency, blur/shader effects or continuous animation. Telegram remains contacts-only and outside AI analysis.

Detailed requirements, source audit and acceptance checklist: [Relationship Explorer Reference Analysis](RELATIONSHIP_EXPLORER_REFERENCE_ANALYSIS.md).
