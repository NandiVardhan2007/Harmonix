# Harmonix Design System

**Scope:** Android (Jetpack Compose), Windows desktop, and Linux desktop. The desktop targets share the React UI. This repository does not contain an iOS target; the visual direction uses restrained Apple Music and system UI cues while retaining native Android and desktop behavior.

## Product direction

A calm, dark listening workspace. Album art supplies color; Harmonix coral marks playback and selected controls. Use the same semantic colors, typography roles, spacing rhythm, and transport states on all targets. Adapt navigation and input to the platform instead of copying iOS chrome onto Android or desktop.

## Core tokens

| Role | Value | Use |
|---|---|---|
| Background | #141416 | Main dark canvas |
| Sidebar / surface | #1C1C20 | Persistent chrome and cards |
| Raised surface | #26262B | Hover, selected and raised controls |
| Border | rgba(255,255,255,.09) | Quiet dividers |
| Primary text | #F7F7FA | Titles and key controls |
| Secondary text | #B9B9C2 | Artist names and supporting copy |
| Tertiary text | #92929D | Metadata and inactive icons |
| Brand accent | #FA2D48 | Play, selected state, progress |
| Focus ring | #FF7183 | Keyboard focus |
| Error | #FF6B6B | Playback and network errors |

Artwork may tint the now-playing backdrop at low opacity. Keep text and controls on stable neutral surfaces so album colors do not reduce contrast. The first seven custom accent choices use the same index-to-color mapping on Android and desktop so cloud-synced settings stay visually consistent.

## Type

Use the platform system sans by default: SF on Apple systems, Segoe UI on Windows, the system UI face on Linux, and Android Sans Serif. Use regular or medium weights for body and metadata, semibold for section titles, and bold only for the primary page title or active transport. Keep metadata at 12–13px on desktop and 12sp or larger on Android. Monospaced faces are for time, bitrate, and numeric settings only.

Avoid decorative fonts as the default. Optional user-selected display fonts must not affect icon glyphs, time readouts, or controls.

## Layout and shape

- Use an 8px spacing rhythm, with 4px only for tight inline groups.
- Keep the desktop sidebar and player persistent, with one primary content scroll region.
- Give home shelves consistent artwork sizes, aligned title baselines, and enough space for a title plus artist.
- Keep Android content clear of status and navigation system bars. Use a compact mini-player above a four-item primary navigation bar.
- Make interactive targets at least 44dp on Android. Desktop pointer targets should be at least 32px, with larger targets for primary transport controls.
- Use 12px card corners, 16–20px dialogs, and artwork corners that match the app's squircle family.

## Surfaces and motion

Use opaque, subtly separated cards for repeated content. Reserve blur for the sidebar, top chrome, player, and modal backdrop. Keep blur below 32px and provide an opaque fallback for Linux WebKitGTK. Avoid stacking blur on every card.

Use 120–160ms for press and hover feedback, about 220ms for page and panel transitions, and restrained springs with damping at or above 0.8. Motion should confirm selection, progress, or spatial continuity. Respect Android's remove-animations setting and prefers-reduced-motion on desktop. Do not animate layout dimensions.

## Playback and feedback

The player always shows the selected song, load state, elapsed time, and a usable transport. Loading, offline, and failure states must be visible and actionable. A failed stream may be re-resolved once; if it still fails, keep the selected track and offer Retry and Next. Never silently replace the user's selection. Surface failures with plain language and keep the queue available.

External streaming availability depends on upstream services and the specific track. The app can improve retries and reporting, but cannot promise every catalog item will always play.

## Open source comparison

These projects were used as reference points, not as dependencies:

- [Spotube](https://github.com/KRTirtho/spotube) spans mobile and desktop and documents local playback, synced lyrics, and platform media integration. The useful pattern is shared feature coverage with platform-specific navigation and transport.
- [YouTube Music Desktop](https://github.com/ytmdesktop/ytmdesktop) adds timed lyrics, global shortcuts, and contextual player actions. The useful pattern is making playback controls available without crowding the main content.
- [OuterTune](https://github.com/OuterTune/OuterTune) is a Material 3 Android reference with local music support. Its maintainers announced the YouTube Music integration was no longer actively maintained in February 2026, so use its interface patterns only and do not depend on its online integration.

## Review checklist

- Check 360dp Android layouts, one-hand transport reach, safe areas, and Android large text.
- Check desktop at 1024px and 1440px widths; verify keyboard focus and no covered controls.
- Check dark contrast, artwork with very light and very dark colors, empty/loading/error states, and reduced motion.
- Verify Android unit/build tasks and the shared desktop production build after UI or playback changes.

