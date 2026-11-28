# PolaPoint XR (formerly Quest HUD)

Quest HUD is an Android XR prototype that turns a daily plan into a compact game-like interface.

The default Conversation entry turns user-provided source text into durable, device-local Quests: review evidence, manually write actions, accept/dismiss each, then confirm separately. The current source draft/review, registered Quests and completion state survive Activity/task closure, force-stop and process restart after saving finishes. Translation, automatic extraction and Google creation remain follow-ups. Local data stays in app-private storage excluded from automatic backup; explicit deletion, app uninstall or Android clear-data removes it. See [local persistence](docs/LOCAL_PERSISTENCE.md). See the [reconstruction plan](docs/RECONSTRUCTION_PLAN.md) and [latest validation evidence](docs/LOCAL_PERSISTENCE_VALIDATION.md).

The repository also contains a permission-free DeX companion that reviews user-shared text and explicitly hands it to Quest HUD over a same-device Android intent. A separate DeX device and XR headset still require a reviewed cross-device transport.

## Project context

- [Current project status](docs/PROJECT_STATUS.md)
- [Product and architecture decisions](docs/DECISIONS.md)
- [Implementation milestones](docs/IMPLEMENTATION_PLAN.md)
- [Conversation Mode architecture](docs/CONVERSATION_MODE.md)
- [2026-08-10 conversation handoff](docs/CHATGPT_HANDOFF_2026-08-10.md)

## Prototype scope

- thin, transparent top compass with cardinal ticks and a bearing-relative distance marker
- translucent left/right quest rails that expand toward the center by drag or handle tap
- lower-left circular minimap with a 100 m / 250 m range toggle
- live foreground heading from the rotation-vector sensor with a demo fallback
- optional approximate location for an ephemeral 240 m field-test waypoint
- explicit navigation from a Calendar event location into the compass and minimap
- edge-clamped turn guidance, active-quest highlighting, and navigation cancellation
- date-aware Today/Next grouping with independently scrollable quest drawers
- bounded Calendar/Tasks pagination with partial-sync recovery and manual retry
- multiple Google Tasks lists with list labels, cycling filters, and per-list recovery
- parent/subtask hierarchy with sibling ordering and compact visual nesting
- an exclusive Spatial Reader mode with vertical, horizontal, depth, and cylinder motion
- a user-started Conversation Mode prototype with scripted live translation, editable review, and a separate final action confirmation
- explicit local text sharing into Spatial Reader with source title and URL provenance
- a separate DeX companion APK for reviewing and sending selected text
- replaceable compass-frame skin from a bounded, validated, atomically installed app-local alpha-channel PNG
- sample quests that work without credentials
- Google Calendar read-only and Google Tasks read/write authorization
- Calendar/Tasks REST synchronization after explicit consent
- short completion reward animation
- spatial HUD layout on Android XR with a responsive 2D fallback

Google access tokens are held in memory only. No OAuth client secret or user data belongs in this repository.
Approximate location is requested only from the expanded integration drawer, used in memory while the activity is visible, and never persisted or sent to the project backend.
Calendar location text is shown as quest metadata. It is resolved only after **Navigate** is selected: coordinate strings stay local, while free-form addresses may be sent to the Android system geocoder. Resolved coordinates remain in memory and geocoder results are best-effort rather than safety-critical navigation.
Workspace refreshes load up to 100 events from the next seven days and 200 open tasks. If one source fails, the other source still refreshes and the last successful data for the failed source remains visible; the HUD reports a partial state and allows retry.
Tasks are loaded from up to 20 task lists with at most four list requests in flight. The expanded control drawer can cycle between all lists and each discovered list while Calendar and local quests stay visible.
Google Tasks parent and position metadata are kept in memory so subtasks stay beside their parent, retain sibling order, and render with bounded visual indentation.
Remote Google Tasks completion stays pending until the API confirms success; failures leave the quest open with a retryable error. Calendar target resolution uses a latest-request-wins boundary so a cancelled or superseded geocoder result cannot become the active waypoint.
Spatial Reader uses local sample paragraphs when opened from the HUD and accepts an explicit `text/plain` Android share with optional source title and URL. A transient share receiver validates the text, transfers it once through process memory, and removes its share task; the long-lived Quest HUD task receives no clip text in its launch intent. Received clips remain in memory, switch the Quest panels off while reading, and keep a safe return to Quest mode. XR devices render transparent SceneCore text surfaces; the 2D fallback uses the same reader state on a Compose canvas. Automatic URL ingestion remains a separate follow-up milestone.

Conversation Assist Lite is no longer planned as a separate product. Its scope now belongs to Quest HUD's Conversation Mode. The provider-independent `conversation-core` module defines session, utterance, post-processing, error/retry, editable review, and explicit final action-confirmation boundaries. The 2D surface keeps the deterministic scripted provider and adds a capability-aware, one-utterance-at-a-time Android `SpeechRecognizer` path: microphone permission is requested only after the user explicitly selects it and starts input; a possibly remote system recognizer requires prior disclosure and consent; pause, exit, and Activity stop cancel capture. Live capture currently preserves Japanese source transcript only—it does not pretend to translate, summarize, extract actions, or publish anything. XR microphone capture remains disabled until normal Android physical-device validation is complete.

See [ReaderClip local handoff contract](docs/READER_CLIP_CONTRACT.md) for the explicit on-device sender boundary.
See [device UAT](docs/DEVICE_UAT.md) for the same-device contract test, separate DeX/XR hardware checks, and cross-device gate.

## Build

Use JDK 17 and Android SDK 36 or newer.

```powershell
$env:JAVA_HOME = 'C:\Users\ks\DevTools\android-xr\jdk17'
$env:ANDROID_HOME = 'C:\Users\ks\DevTools\android-xr\android-sdk'
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Debug APKs are produced at `app/build/outputs/apk/debug/app-debug.apk` and `dex-companion/build/outputs/apk/debug/dex-companion-debug.apk`.

See [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) for milestones and Google Cloud setup requirements.
