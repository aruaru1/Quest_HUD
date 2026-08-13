# Quest HUD project status

Last source-aligned: 2026-08-13

This is the live status entrypoint for Quest HUD. Verify it against the current source and Git history before editing it; source and Git win if this document is stale.

## Project identity

- Product: `Quest_HUD`
- Codex saved project: `Quest_HUD`, registered to the existing local root on 2026-08-11
- Existing local root: `C:\Users\ks\CLOUD\Projects\Quest_HUD`
- GitHub: [aruaru1/Quest_HUD](https://github.com/aruaru1/Quest_HUD) — private
- Android application ID: `com.aruaru.questhud`
- Last merged baseline before the current speech-recognizer pass: `fd4efef`
- Conversation Mode scripted UI baseline: `aff982d` (`Add scripted Conversation Mode UI (#29)`)
- Conversation Mode foundation baseline: `59f7d94` (`Integrate Conversation Mode foundation (#27)`)
- ReaderClip receiver baseline: `29760d2` (`Add local ReaderClip handoff (#21)`)
- Spatial Reader integration baseline: `20524b3` (`Integrate spatial reader mode (#17)`)

Do not create a second source directory to register the Codex project. The saved project must point to the existing local root above.

## Repository state at source alignment

- `main` and `origin/main` matched at `ab878da` before the 2026-08-13 preflight hardening work began.
- The current source adds a bounded Conversation `SpeechRecognizer` adapter, explicit microphone/remote-processing consent, and source-only live capture. The local publication gate passed 127 JVM tests, lint, debug assembly, and all 18 app instrumentation tests on the Android XR AVD (including 9 Conversation/factory tests).
- Android CI passed for the last merged baseline; the same unit-test, lint, and assemble gates remain required for publication.
- `Creation_Application` remains a separate private repository at commit `a48535b`.
- `Creation_Application` has user-owned untracked `AGENTS.md`, `docs/`, and `tools/`; they are outside this repository's scope and must not be moved or deleted.

## Implemented

### Quest HUD shell

- Android XR spatial layout and responsive 2D fallback
- thin transparent compass ribbon with heading, target bearing, distance, and off-ribbon turn guidance
- replaceable alpha-channel PNG compass skin with a 10 MB copy bound, decoded image/dimension/pixel/alpha validation, staged writes, and atomic replacement
- translucent left/right quest drawers with collapsed and expanded states
- lower-left minimap with range toggle
- short completion reward effect that avoids the center view

### Navigation and Google Workspace

- rotation-vector heading with demo fallback
- optional foreground approximate location kept in memory
- explicit Calendar target navigation and best-effort Android geocoding
- latest-request-wins Calendar target resolution; cancellation, replacement, and Activity stop invalidate pending results before they can select a waypoint
- Google Calendar read-only and Google Tasks read/write authorization
- bounded pagination, partial-source recovery, multiple Tasks lists, filters, and per-list stale data retention
- parent/subtask hierarchy and sibling ordering
- Google Tasks completion remains visibly pending until the remote update succeeds; failure keeps the item open, records a retryable error, and does not trigger a reward

### Spatial Reader

- reusable `spatial-reader` Android library migrated from the tested `Creation_Application` reader foundation
- exclusive Quest/Reader switching
- vertical, horizontal, depth, and cylinder motion
- drag, pinch, play/pause, and depth controls
- transparent SceneCore rendering on XR and Compose Canvas fallback elsewhere
- explicit local `text/plain` share intake with bounded `ReaderClip` validation
- in-memory selected-text rendering with source title, HTTP(S) URL, capture time, and source-app provenance

### DeX companion

- independent `dex-companion` application ID `com.aruaru.questhud.dex`
- resizable review UI that accepts explicit `text/plain` shares
- editable title, HTTP(S) source URL, and selected-text fields with shared contract limits
- package-targeted handoff to Quest HUD only after the user presses send
- no runtime permissions, account, clip history, background service, or network transport
- no saved-instance clip state; transient no-history receivers copy validated fields once through process memory and remove the original share tasks
- long-lived Quest HUD and DeX tasks are launched with text-free internal actions, so their task intents do not retain clip contents
- lightweight `reader-clip-contract` module shared with the Quest HUD receiver
- connected-device tests for receiver parsing and every sender handoff field

### Conversation Mode foundation

- Conversation Assist Lite has been retired as a separate product direction and migrated into Quest HUD product documentation
- owned `conversation-core` module with no UI, microphone, contacts, ML provider, cloud, persistence, or Workspace dependencies
- session state machine with recoverable/fatal error handling that permits microphone use only while explicitly listening
- separate source transcript, live translation, and final translation fields with full-context or user-edited provenance
- default `행인1` participant with manual-only rename and contact-reference APIs
- exact one-per-utterance correction validation and unique, in-session evidence-bound action candidates that must enter review as unapproved suggestions
- editable translations, summaries, decisions, and action text; edits or review changes invalidate prior confirmation
- explicit per-candidate review, destination selection, and a separate final confirmation before any approved export exists
- provider ports for speech recognition, live translation, post-processing, and approved action publishing

### Conversation Mode scripted UI

- Quest HUD entry action and an exclusive 2D Conversation experience
- setup with a manual participant label and explicit scripted-provider disclosure
- listening, pause/resume, capture-ended processing, recoverable error/retry, and review states backed by `conversation-core`
- fixed Japanese utterances with provisional Korean translations and a deterministic full-context correction pass
- corrected translations, summary, decisions, and evidence-bound action candidates
- safe zero/partial-script processing and exact-fixture validation rather than fabricated full-conversation results
- editable review content and explicit Quest/Tasks destination choices followed by a final batch confirmation; Calendar stays unavailable without a date/time preview
- all destination choices remain review-only and perform no publication
- collapsed peripheral Quest handles and reward suppression while Conversation Mode is active
- lifecycle-bound capture that pauses scripted listening when the host stops and stops input when Conversation Mode exits
- an incoming Reader share is deferred in memory while Conversation Mode stays visible, then opened only after the user explicitly exits
- responsive scrollable review content, larger status text, semantic control labels, and 48 dp peripheral handle targets
- no contacts, camera, translation/post-processing network provider, persistence, or external write behavior; microphone use is bounded, visible, user-started, and 2D-only pending physical validation

## Partial or prototype-only

- Reader uses local sample paragraphs when opened from the HUD; shared clips can replace them for the active session.
- Google integration code exists, but a user-owned Google Cloud Android OAuth client and real account UAT are not confirmed.
- Calendar navigation is guidance UI, not safety-critical turn-by-turn navigation.
- XR validation used an Android XR AVD; physical headset comfort and legibility are not confirmed.
- DeX companion layout, keyboard send action, and the same-device two-APK handoff were validated on an Android XR AVD.
- Reader/share routing, Conversation UI/lifecycle/approval, and PNG validation/decoding instrumentation tests pass on the Android XR AVD (13 Quest HUD tests and 2 DeX tests in the final preflight gate).
- A package-targeted Android intent cannot reach a separate XR headset; physical cross-device transfer needs an additional reviewed transport.
- Conversation Mode has a hardened core, scripted 2D review flow, and bounded Android `SpeechRecognizer` source-capture path with unit and UI test coverage. The live path requests microphone permission only after explicit start, requires consent when system processing may be remote, and cancels on pause, host stop, or mode exit. Translation, post-processing, contact picker, persistence, action publisher, and XR microphone capture are not connected.

## Not implemented

- automatic URL ingestion and a persistent source-preserving local clip collection
- Reader last-position persistence
- authenticated local cross-device transport between the DeX device and XR headset
- background synchronization, offline queue, or project backend
- Play Store or other production deployment
- system-wide overlay
- Conversation Mode XR panel, translation, post-processing, contact, persistence, and publication adapters

## Current blockers

1. Live Google Calendar/Tasks UAT requires the user's Google Cloud OAuth configuration and test account.
2. Physical Android XR hardware validation remains unavailable or unperformed.
3. Physical Samsung DeX UI and Android XR receiver UAT remain unavailable or unperformed.
4. Conversation Mode's scripted and live microphone flows, lifecycle behavior, scrolling, accessibility, service behavior, and battery impact remain unverified on a normal physical Android device.
5. Physical DeX-to-XR transfer is blocked on selection of a permission-aware, encrypted local transport.

Resolved: Codex desktop now lists `Quest_HUD` as a local Git project at `C:\Users\ks\CLOUD\Projects\Quest_HUD`; no duplicate source folder was created.

## Next milestone

Next validate the bounded Android `SpeechRecognizer` flow on a normal physical Android device: initial denial and settings recovery, on-device versus remote-capability disclosure, pause/end/background cancellation, service errors and retry, repeated segment starts, and battery behavior. Keep the scripted provider as the deterministic fallback and test fixture. Do not enable XR microphone capture until this gate passes; DeX/XR device UAT and cross-device transport selection remain independent hardware gates.

Do not add a server account, cloud sync, automatic full-page harvesting, camera, facial recognition, automatic contact matching, or continuous recording. Microphone access belongs only to a visible, user-started, bounded 2D Conversation session; physical-device behavior is not yet validated.

## Validation command

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat :app:assembleDebugAndroidTest :dex-companion:assembleDebugAndroidTest
.\gradlew.bat :app:connectedDebugAndroidTest :dex-companion:connectedDebugAndroidTest
```

See `docs/IMPLEMENTATION_PLAN.md` for milestone history and `docs/DECISIONS.md` for the durable project boundaries behind this status.
