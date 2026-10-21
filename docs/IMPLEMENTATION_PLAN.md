# Quest HUD prototype implementation plan

## Product boundary

Quest HUD runs only while its Android XR activity is open. It is not a system-wide overlay. Approximate location is optional, foreground-only, and kept in memory for navigation math. The current build may request the microphone only from the user-started, visible 2D Conversation Mode; it does not use a camera, contacts, facial recognition, or third-party game assets. A contact selection surface remains a later explicit-link action. Background or continuous recording and automatic identity matching remain excluded.

Calendar location text is geocoded only after an explicit **Navigate** action. Coordinate text is parsed locally; free-form address lookup may use the device's Android geocoder and is not persisted.

## Milestones

### 2026-10-22 reconstruction — source to local Quest

The active implementation order is in [RECONSTRUCTION_PLAN.md](RECONSTRUCTION_PLAN.md): common source-only review, explicit evidence/candidate decisions, revision-bound confirmation, idempotent session-local publication, user-local sync retention, then UI/AVD/Claude verification. Keep Reader/DeX and XR surfaces; freeze their expansion. Optional translation and Google creation are separate later gates. Ephemeral memory ownership survives Activity recreation but does not promise process-death recovery.

### 0.1 — interactive shell

- three spatial panels on Android XR
- responsive 2D fallback for preview and automated build validation
- top direction/distance HUD with sample navigation state
- left/right active quest panels
- completion interaction and short peripheral reward animation
- bounded, validated, staged, and atomically replaced compass PNG skin import

### 0.2 — Google Workspace connection

- explicit Google Authorization request
- least-privilege Calendar read-only scope
- Tasks read/write scope so a completed quest can update Google Tasks
- pending remote Tasks completion with success-only reward and visible failure/retry state
- in-memory access token only
- Calendar events and default Tasks list mapped into one quest model

### 0.3 — device data

- live rotation-vector heading with a sensor-unavailable demo fallback
- optional approximate location with runtime permission and denial handling
- ephemeral field-test waypoint seeded 240 m from the first foreground location fix
- test comfort, panel size, legibility, and visual obstruction on XR hardware

### 0.4 — Calendar navigation targets

- map the Calendar event `location` field into quest metadata
- expose **Navigate** only for events that contain a location
- parse latitude/longitude strings locally and use Android geocoding for free-form locations
- replace the demo waypoint with the selected event target in the compass and minimap
- keep selected and resolved target data in memory only
- invalidate cancelled, superseded, or backgrounded target-resolution requests before applying results

### 0.5 — target guidance UX

- keep a left/right turn indicator visible when the target is outside the compass ribbon span
- highlight the quest currently used as the navigation target
- allow explicit navigation cancellation and restore the ephemeral demo waypoint
- stop navigation automatically when the tracked quest is completed

### 0.6 — scalable quest drawers

- classify active items as Today or Next from Calendar start dates and Tasks scheduled dates
- keep overdue items visible in Today and undated items in Next
- show three compact rows plus a remaining-item count when a drawer is collapsed
- scroll only the quest list when expanded so integration controls remain reachable

### 0.7 — resilient Workspace refresh

- follow Calendar and Tasks `nextPageToken` values across multiple pages
- bound prototype memory use to 100 upcoming events and 200 open tasks
- fetch Calendar and Tasks independently so one source can succeed when the other fails
- retain the last successful data only for a source that fails during a later refresh
- expose partial and truncated states without displaying Google error response bodies

### 0.8 — multiple Tasks lists

- page through the authenticated user's task lists and retain each list ID/title
- fetch up to four task lists concurrently while keeping the global 200-task bound
- label expanded task cards with their originating list
- cycle the HUD filter through All and each discovered Tasks list
- retain stale tasks only for individual lists that fail during a later refresh

### 0.9 — hierarchical Tasks

- preserve Google Tasks parent IDs and sibling position strings
- order each task list as a parent-first hierarchy before applying the global item bound
- show bounded indentation, subtask labels, and direct child counts in both drawer modes
- keep orphaned or malformed hierarchy entries visible instead of dropping them

### 1.0 — Spatial Reader integration

- migrate the tested reader state and motion model from `Creation_Application` commit `a48535b`
- isolate reader code in a reusable `spatial-reader` Android library module
- switch between Quest and Reader modes instead of rendering both in the user's view
- use transparent SceneCore surfaces when 3D content is available and a Compose canvas fallback elsewhere
- keep URL ingestion, source-preserving web clips, and the DeX companion out of this first integration boundary

### 1.1 — explicit local ReaderClip handoff

- accept user-initiated Android `ACTION_SEND` input with `text/plain`
- preserve selected text, source title, HTTP(S) URL, capture time, and source-app label in an in-memory `ReaderClip`
- validate bounded input before opening Reader mode
- render shared text in both transparent SceneCore surfaces and the Compose fallback
- show source provenance and retain an explicit return to Quest mode
- keep automatic full-page harvesting, accounts, cloud sync, and persistent clip storage out of this boundary

### 1.2 — DeX companion sender

- add a separate, resizable DeX companion application with no runtime permissions
- accept only explicit `text/plain` shares and prefill a reviewable clip draft
- require a second user action before targeting the Quest HUD package
- share validation limits and intent keys through `reader-clip-contract`
- keep all draft and clip data in memory and expose no history or background service
- avoid saved-instance persistence; receive shares in transient, no-history tasks, move validated fields once through process memory, and remove the share tasks
- validate the same-device two-APK handoff on an Android XR AVD while retaining separate physical DeX and XR UAT as device gates

### 1.3 — device UAT readiness

- add connected-device tests for every sender and receiver intent field
- document same-device contract testing separately from physical DeX and XR checks
- record that package-targeted Android intents cannot cross from a DeX device to a separate headset
- defer wireless transport selection until discovery, pairing, encryption, permissions, and XR support are reviewed
- keep Cross device SDK and Nearby Connections out of production dependencies during this milestone

### 1.4 — Conversation Mode foundation

- retire Conversation Assist Lite as a standalone product and migrate its scope with commit provenance
- add `conversation-core` as the UI-independent owner of session state, utterances, provider ports, post-processing review, and action approval
- encode that microphone access is allowed only in the user-started `LISTENING` state
- preserve live and final translations separately
- default the participant to `행인1` and require manual rename/contact linking
- require evidence-bound action candidates, explicit acceptance, and a Quest/Calendar/Tasks destination before publication
- document the 2D Android-first validation path and later XR adapter
- do not add microphone, contacts, ML, cloud, persistence, or Workspace write behavior in this foundation milestone

### 1.5 — Conversation Mode Android validation

- add setup, listening, paused, processing, and review surfaces to Quest HUD's normal Android 2D fallback (implemented)
- begin with scripted recognizer, translator, and post-processor fakes (implemented)
- validate exact correction coverage, unique candidate IDs, in-session evidence, and suggestion-only post-processor output (implemented)
- keep final-translation provenance and allow edits to translations, summaries, decisions, and action text (implemented)
- add recoverable/fatal error state, retry, per-candidate review, and a separate final batch confirmation boundary (implemented)
- stop or pause bound input on host stop and mode exit; defer an incoming Reader share in memory until explicit Conversation exit (implemented)
- handle zero/partial scripted sessions without inventing later results and reject non-fixture input (implemented)
- provide responsive lazy review content, accessible control labels/targets, and UI coverage for empty capture, host stop, and final confirmation (implemented and validated on the Android XR AVD)
- add runtime microphone capability, explicit permission flow, visible capture indicator, and bounded Android `SpeechRecognizer` adapter (implemented; XR surface remains disabled)
- segment `SpeechRecognizer` use and validate interruption, recovery, remote-processing disclosure, battery, and stop behavior on physical phones (physical-device gate pending)
- benchmark selected ML Kit translation language pairs and pre-download models before a session where possible
- validate typed post-processing output and deterministic unavailable/failure states

### 1.6 — Conversation Mode Quest/XR integration

- collapse quest drawers and suppress unrelated rewards while Conversation Mode or review is active (2D implemented; XR pending)
- connect the same core state to an XR panel while keeping the center gaze corridor clear
- add reviewed Quest, Calendar, and Tasks candidate publishers
- request Calendar write scope only after the user accepts a Calendar candidate and chooses to publish it
- test physical XR comfort, legibility, thermals, battery, microphone behavior, and safe return to Quest mode

## Architecture

```text
MainActivity
  -> Google AuthorizationClient
  -> QuestHudStore (single state owner)
      -> WorkspaceQuestGateway
          -> Calendar REST API
          -> Tasks REST API
  -> QuestHudApp
      -> Spatial three-panel UI on XR
      -> Responsive 2D fallback elsewhere
      -> Spatial Reader mode
          -> transparent SceneCore text on XR
          -> Compose canvas fallback elsewhere
      -> Conversation Mode
          -> scripted and bounded-live 2D Compose validation surface
          -> XR conversation panel later
  -> ConversationModeCoordinator
      -> mutually exclusive Quest / Reader / Conversation routing
      -> host and mode-exit capture stop boundary
      -> in-memory deferred Reader share
  -> conversation-core
      -> session, utterance, error, and review state
      -> speech / translation / post-processing ports
      -> validated and finally confirmed action candidates

DexCompanionActivity
  -> receives explicit text/plain share
  -> user reviews title, source URL, and selected text
  -> reader-clip-contract validation
  -> package-targeted ACTION_SEND to Quest HUD
```

The final arrow above applies only when both APKs run on the same Android device. A physical DeX-to-XR flow requires a transport adapter that is not yet implemented.

The network gateway is isolated behind `WorkspaceQuestGateway`, allowing tests to use a fake and future production code to move synchronization to a backend if offline refresh becomes necessary.

## Google Cloud setup required for live sync

1. Create a Google Cloud project owned by the user.
2. Enable Google Calendar API and Google Tasks API.
3. Configure the OAuth consent screen for a test audience.
4. Register an Android OAuth client for package `com.aruaru.questhud` with the debug signing certificate SHA-1.
5. Add only test accounts during prototype development.

No client secret is placed in the Android project. Live sync starts only when the user selects **Connect Google**.

## Validation gates

- unit tests for state transitions
- Android lint
- debug APK assembly
- local development checks with exact source/log/hash evidence under [.github/LOCAL_CHECKS.md](../.github/LOCAL_CHECKS.md); GitHub Actions remains a manual `workflow_dispatch` exception with read-only token permissions
- XR AVD smoke launch when an emulator is available
- connected sender/receiver intent contract tests when an emulator or device is available
- Conversation UI tests for empty capture, host-stop input shutdown, scrolling review, and final confirmation when an emulator or device is available
- normal Android physical-device checks (Conversation C01–C14 in [DEVICE_UAT.md](DEVICE_UAT.md)) before enabling XR microphone capture, followed by separate physical XR comfort and lifecycle UAT


## Local persistence follow-up (2026-10-22)

The user's full-exit retention request supersedes the earlier ephemeral-only source/Quest MVP. Current draft/review and registered local Quests now use a process-owned serialized `AtomicFile` snapshot in `noBackupFilesDir`. Completion is durable; pending final confirmation must be requested again after a process restart. Reader shares, active speech capture, Google tokens/data and navigation remain transient. See [LOCAL_PERSISTENCE.md](LOCAL_PERSISTENCE.md) for lifecycle, retention, recovery and validation boundaries.
