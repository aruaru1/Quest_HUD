# Quest HUD project status

Last source-aligned: 2026-12-12

The current reconstruction adds a microphone-independent path: source text review → evidence-linked manual actions → separate confirmation → actual durable device-local Quests. See [RECONSTRUCTION_PLAN.md](RECONSTRUCTION_PLAN.md) for the Claude/Astra synthesis and follow-up order. Translation, automatic extraction and new Google publication remain follow-ups. The current source/review, local Quests and their completion state now persist in app-private, backup-excluded storage; see [LOCAL_PERSISTENCE.md](LOCAL_PERSISTENCE.md).

Conversation speech still requires a normal physical Android device gate. No physical device was connected on 2026-10-22; AVD tests cannot validate microphone hardware, real permission dialogs, service behavior, battery, or thermals. Source and Git history override stale documentation.

## Project identity

- Product: `Quest_HUD`
- Codex saved project: `Quest_HUD`, registered to the existing local root on 2026-08-11
- Existing local root: `C:\Users\ks\CLOUD\Projects\Quest_HUD`
- GitHub: [aruaru1/Quest_HUD](https://github.com/aruaru1/Quest_HUD) — private
- Android application ID: `com.aruaru.questhud`
- Last merged app baseline before this device-preflight follow-up: `f46de43` (`Add bounded Conversation speech recognition (#32)`)
- Local-checks policy baseline: `cd8c695` (`ci: run development checks locally [skip ci]`)
- Conversation Mode scripted UI baseline: `aff982d` (`Add scripted Conversation Mode UI (#29)`)
- Conversation Mode foundation baseline: `59f7d94` (`Integrate Conversation Mode foundation (#27)`)
- ReaderClip receiver baseline: `29760d2` (`Add local ReaderClip handoff (#21)`)
- Spatial Reader integration baseline: `20524b3` (`Integrate spatial reader mode (#17)`)

Do not create a second source directory to register the Codex project. The saved project must point to the existing local root above.

## Repository state at source alignment

- The local checkout was fast-forwarded from `f46de43` to remote `cd8c695`, preserving the user's untracked `docs/CHATGPT_HANDOFF_2026-10-22.md`. That handoff stays outside this change's commits.
- The current follow-up refreshes microphone permission on setup resume so a grant in Android settings enables explicit start without an unrelated UI interaction. Returning from settings never starts recognition.
- Added fake-recognizer UI coverage for denial/retry, settings return with and without a grant, completed segments, pause/resume, recoverable service errors, and the five-second finish timeout with stale-result rejection.
- Local Windows checks are the publication gate under [.github/LOCAL_CHECKS.md](../.github/LOCAL_CHECKS.md). GitHub Actions is `workflow_dispatch` only; an absent remote run is not a passed check. Preserve exact source identity, exit codes, original logs/reports, and hashes outside the repository and record results/limits in the PR.
- `Creation_Application` is separate provenance at `a48535b`; its previously reported user changes remain outside scope. It was not inspected or modified in this follow-up.

## Implemented

### 0.2.10 (task and input protection)

- The completion notice is drawn inside the HUD panel. It used to sit outside the Subspace, which Full Space hides. The user's own tasks show it for 5 seconds with an undo button; other completions keep the brief 1.1 seconds.
- The user's own device-local tasks can be renamed and deleted from the expanded rail. Tasks linked to the currently registered source stay locked until a new source is started, because the stored review and its tasks are validated as one pair. The storage format is unchanged.
- Leaving source review, adding a candidate and editing text finish only after the save succeeds. A failed save keeps the typed text and offers a retry.
- A failed voice capture can still be opened for review. Capture stops at the 50 utterances that review supports, and a device clock that moves backwards no longer ends or crashes a capture.
- Completed-task cleanup states what it removes and how many. The DeX editor keeps its text when the window width changes.
- Not checked on Aura.

### 0.2.9 (trial build)

- ks: the HUD flickers only while the head turns.
- Read from the library bytecode, not measured: ARCore for Jetpack XR 1.0.0 samples the head pose, waits 20 ms, publishes it and only then samples again. Frames therefore use a pose that is roughly 20 to 45 ms old, with an age that changes from frame to frame. At 100°/s that is an error that swings by about 2°. This fits the report but is not confirmed as its cause.
- Two trial follow modes predict the head pose from the sample's own time mark, with a 10 ms or 30 ms lead for the display. They are not saved: a restart returns to the default, so a HUD placed out of sight cannot lock the user out of the settings.
- A setting pauses compass and mini map updates while the head turns, to tell redraws apart from movement.
- The default is unchanged. Which setting stops the flicker has to be compared on Aura. If none does, the system-held OpenXR layer is next.

### 0.2.8

- Aura check of 0.2.7 by ks: the HUD stays fixed in view and follows much better, with a slight flicker that remains. 0.7× looked slightly small, 0.8× lost the edges, and the four corners are hard to read.
- In space 1.0× now means 0.75 of the old size and is the largest size that fits. The saved size from earlier versions is ignored once.
- In space the corner elements stay inside a rectangle with a 220dp corner radius, text is 15% larger and at least semibold where no weight was set, and the side panels are wider. Phones and Home Space windows keep their layout.
- The flicker's cause is not confirmed. The app moves the HUD after reading the head pose, so a small varying delay is possible; only a system-held layer would remove that.

### 0.2.7

- ks: the HUD only makes sense when it is fixed in the user's view, not in the room. View lock (instant) is now the default and what the gear long-press resets to; MainActivity starts in Full Space. The follow choice saved by earlier versions is ignored once.
- Until head tracking is allowed the HUD still stays in the room. Not checked on Aura.
- Jetpack XR 1.0.0 has no public entity parented to the head, so the app moves the HUD itself. A quad layer in the OpenXR VIEW space is the candidate for a system-held lock; Android XR's behavior for it is not documented on the pages checked.

### 0.2.6

- App follow was the product's reason to exist but stuttered: Compose XR 1.0.0-alpha16 restarted a smooth-step animation from zero on each head pose update. XR libraries are now Runtime/SceneCore/ARCore 1.0.0 and Compose XR 1.0.0-rc01 (Kotlin 2.2.20), which move the HUD continuously every frame.
- App follow has an instant mode (no easing) and a smooth mode. Neither has been checked on Aura yet. If instant still trails, the next option to evaluate is a view-locked OpenXR composition layer.
- Emulator (flat, Android 15): at 360×780dp, 32 UI tests gave 30 passed, 1 skipped and the known `actionSelectionRequiresFinalConfirmation` failure. At 360×640dp the conversation controls fall off screen and four conversation tests fail, on 0.2.5 as well.

### 0.2.5 (after the 2026-12-12 Aura check of 0.2.4)

- Aura check of 0.2.4: see-through window, compass motion, north recalibration, reset, blocked XR microphone and bright-light legibility passed. App follow still lags and stutters; device-side pinning does not.
- The HUD has direct entries for adding a task, source review and the Reader. A typed task is saved to the local workspace as due today; the current source or review is unchanged.
- The compass source caption is larger because it was not visible on Aura. Its readability there still needs a check.
- The device-lock hint names the system's Follow control (header bar app icon), not a hardware button.

### 0.2.4 fixes

- Moving a transcript into source review requires confirmation before replacing a draft. Cancelling keeps both. Invalid review edits show the reason and cannot be applied.
- Live speech is disabled in both XR spaces, including restored selections and delayed permission results.
- Empty rails distinguish loading, unavailable and limited Tasks results. Demo completions stay local. A fresh, complete read can restore reopened tasks and clear earlier completion failures.
- Today and Next recompute visible task nesting and direct child counts. The existing minute clock updates grouping across midnight and time-zone changes.
- Absolute compass ticks and direction labels share the target marker scale.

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

### Source review to local Quest

- Default text input and completed live originals share a source-only review; no invented translation/summary.
- Manual evidence-linked actions, explicit accept/dismiss, separate revision-bound confirmation, then actual local Quest insertion.
- Registered reviews lock; repeated registration is deduplicated per session/candidate. New local items appear before demos/older items and survive fake-gateway sync reconciliation.
- A process-owned serialized queue atomically commits current source/review and user-created local Quests. Saving completes before registration/completion success; process restart restores data and clears pending final confirmation. No new Google write adapter.

### Scripted example (retained)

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
- setup permission refresh after Android settings return, with an explicit first-start action still required
- an incoming Reader share is deferred in memory while Conversation Mode stays visible, then opened only after the user explicitly exits
- responsive scrollable review content, larger status text, semantic control labels, and 48 dp peripheral handle targets
- no contacts, camera, translation/post-processing network provider, persistence, or external write behavior; microphone use is bounded, visible, user-started, and 2D-only pending physical validation

## Partial or prototype-only

- Reader uses local sample paragraphs when opened from the HUD; shared clips can replace them for the active session.
- Google integration code exists, but a user-owned Google Cloud Android OAuth client and real account UAT are not confirmed.
- Calendar navigation is guidance UI, not safety-critical turn-by-turn navigation.
- XR validation used an Android XR AVD; physical headset comfort and legibility are not confirmed.
- DeX companion layout, keyboard send action, and the same-device two-APK handoff were validated on an Android XR AVD.
- Reader/share routing, Conversation UI/lifecycle/approval, and PNG validation/decoding have AVD instrumentation coverage. Current-run counts and local evidence belong in the PR; historical counts in dated handoffs are not a fresh validation result.
- A package-targeted Android intent cannot reach a separate XR headset; physical cross-device transfer needs an additional reviewed transport.
- Conversation Mode has source-only manual review and a local Quest publisher, a separate scripted 2D review example, and bounded Android `SpeechRecognizer` source capture. Live permission requires explicit start and remote-processing consent when needed; capture cancels on pause, host stop, or mode exit. Translation, automatic post-processing, contacts, persistence, external Google publication, and XR microphone capture remain disconnected.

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

Use [DEVICE_UAT.md, C01–C14](DEVICE_UAT.md#conversation-mode-normal-physical-android-device) to record the exact build, APK SHA-256, device/service versions, actual observations, and any paths not run. The physical checklist remains pending; no real microphone segment was started during this follow-up.

Do not add a server account, cloud sync, automatic full-page harvesting, camera, facial recognition, automatic contact matching, or continuous recording. Microphone access belongs only to a visible, user-started, bounded 2D Conversation session; physical-device behavior is not yet validated.

## Validation command

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat :app:assembleDebugAndroidTest :dex-companion:assembleDebugAndroidTest
.\gradlew.bat :app:connectedDebugAndroidTest :dex-companion:connectedDebugAndroidTest
```

See `docs/IMPLEMENTATION_PLAN.md` for milestone history and `docs/DECISIONS.md` for the durable project boundaries behind this status.
