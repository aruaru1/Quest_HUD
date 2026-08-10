# Quest HUD project status

Last verified: 2026-08-11

This is the live status entrypoint for Quest HUD. Verify it against the current source and Git history before editing it; source and Git win if this document is stale.

## Project identity

- Product: `Quest_HUD`
- Codex saved project: `Quest_HUD`, registered to the existing local root on 2026-08-11
- Existing local root: `C:\Users\ks\CLOUD\Projects\Quest_HUD`
- GitHub: [aruaru1/Quest_HUD](https://github.com/aruaru1/Quest_HUD) — private
- Android application ID: `com.aruaru.questhud`
- Functional baseline: `29760d2` (`Add local ReaderClip handoff (#21)`)
- Spatial Reader integration baseline: `20524b3` (`Integrate spatial reader mode (#17)`)

Do not create a second source directory to register the Codex project. The saved project must point to the existing local root above.

## Repository state at verification

- `main` and `origin/main` matched at `29760d2` after the ReaderClip handoff merged.
- Android CI passed for ReaderClip PR #21; the same test, lint, and assemble gates run on `main`.
- `Creation_Application` remains a separate private repository at commit `a48535b`.
- `Creation_Application` has user-owned untracked `AGENTS.md`, `docs/`, and `tools/`; they are outside this repository's scope and must not be moved or deleted.

## Implemented

### Quest HUD shell

- Android XR spatial layout and responsive 2D fallback
- thin transparent compass ribbon with heading, target bearing, distance, and off-ribbon turn guidance
- replaceable alpha-channel PNG compass skin
- translucent left/right quest drawers with collapsed and expanded states
- lower-left minimap with range toggle
- short completion reward effect that avoids the center view

### Navigation and Google Workspace

- rotation-vector heading with demo fallback
- optional foreground approximate location kept in memory
- explicit Calendar target navigation and best-effort Android geocoding
- Google Calendar read-only and Google Tasks read/write authorization
- bounded pagination, partial-source recovery, multiple Tasks lists, filters, and per-list stale data retention
- parent/subtask hierarchy and sibling ordering

### Spatial Reader

- reusable `spatial-reader` Android library migrated from the tested `Creation_Application` reader foundation
- exclusive Quest/Reader switching
- vertical, horizontal, depth, and cylinder motion
- drag, pinch, play/pause, and depth controls
- transparent SceneCore rendering on XR and Compose Canvas fallback elsewhere
- explicit local `text/plain` share intake with bounded `ReaderClip` validation
- in-memory selected-text rendering with source title, HTTP(S) URL, capture time, and source-app provenance

## Partial or prototype-only

- Reader uses local sample paragraphs when opened from the HUD; shared clips can replace them for the active session.
- Google integration code exists, but a user-owned Google Cloud Android OAuth client and real account UAT are not confirmed.
- Calendar navigation is guidance UI, not safety-critical turn-by-turn navigation.
- XR validation used an Android XR AVD; physical headset comfort and legibility are not confirmed.

## Not implemented

- DeX companion sender UI for Quest HUD clip transfer
- automatic URL ingestion and a persistent source-preserving local clip collection
- Reader last-position persistence
- background synchronization, offline queue, or project backend
- Play Store or other production deployment
- system-wide overlay

## Current blockers

1. Live Google Calendar/Tasks UAT requires the user's Google Cloud OAuth configuration and test account.
2. Physical Android XR hardware validation remains unavailable or unperformed.

Resolved: Codex desktop now lists `Quest_HUD` as a local Git project at `C:\Users\ks\CLOUD\Projects\Quest_HUD`; no duplicate source folder was created.

## Next milestone

Build the DeX-side sender for the now-defined explicit local handoff into Spatial Reader:

```text
ReaderClip
  id
  title
  sourceUrl
  selectedText
  capturedAt
  sourceApp
```

Target flow:

1. The user explicitly selects a web paragraph in the DeX companion.
2. The companion packages the title, source URL, and selected text using `docs/READER_CLIP_CONTRACT.md`.
3. It targets Quest HUD explicitly through the local Android share boundary.
4. Validate the flow on DeX and Android XR without adding persistence or a network service.

Do not add a server account, cloud sync, automatic full-page harvesting, microphone, camera, or continuous recording to this milestone.

## Validation command

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

See `docs/IMPLEMENTATION_PLAN.md` for milestone history and `docs/DECISIONS.md` for the durable project boundaries behind this status.
