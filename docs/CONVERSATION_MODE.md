# Quest HUD Conversation Mode

Status: source-only manual review and local Quest publication implemented; scripted example and bounded Android `SpeechRecognizer` retained / normal physical-device microphone validation pending / translation, automatic post-processing, external publication, and XR microphone capture not connected

The default entry is text → source review → evidence-linked manual actions → separate confirmation → durable device-local Quests. Completed live originals can enter the same review. The scripted flow below remains an example with no publisher. The current source draft/review and local Quests survive full exit after saving; pending final confirmation is cleared on process restart. Reader shares and active/scripted capture remain transient. See [LOCAL_PERSISTENCE.md](LOCAL_PERSISTENCE.md). See [RECONSTRUCTION_PLAN.md](RECONSTRUCTION_PLAN.md).

Provenance: migrated from the retired `Conversation_Assist` draft at commit `941c113` on 2026-08-11. Quest HUD is now the only product and roadmap owner for this capability.

## Product definition

Conversation Mode helps the user understand and recover a conversation that they explicitly start. While the session is active it shows utterance-level source text and a fast provisional translation. After the user ends the session it uses the whole transcript to propose corrected translations, a summary, decisions, and action items.

Conversation Mode is part of Quest HUD. It is not a separate application, background recorder, or system-wide overlay.

## Non-negotiable boundaries

- The microphone may be used only after the user presses **Start conversation**.
- Pause and end stop recognition immediately. No background or always-on recording is allowed.
- The UI must continuously distinguish listening, paused, processing, review, and error states.
- Host backgrounding or leaving Conversation Mode must stop bound input even if the visible session state is retained for recovery.
- Raw audio is not retained by default. The first implementation keeps the active transcript in memory.
- A recognizer that may use a remote service must disclose that before the session starts.
- The default participant label is `행인1`. It is not an inferred identity.
- A name change or contact link happens only through a direct user action.
- Facial recognition, automatic contact matching, covert photography, and mandatory speaker identification are excluded.
- Generated translations, summaries, decisions, and actions are editable suggestions rather than authoritative records.
- A Reader share received during Conversation Mode must not replace or hide the active conversation; it may be held only in memory until the user explicitly exits.
- Nothing is exposed to a Quest, Calendar, or Tasks publisher until the user reviews the candidate, chooses a destination, and completes a separate final confirmation.

## Experience flow

```text
Quest mode
  -> user opens Conversation setup
  -> choose scripted or bounded live Japanese-source input and inspect processing disclosure
  -> user presses Start conversation
      -> quest drawers collapse to peripheral handles
      -> Conversation panel becomes primary
      -> microphone is allowed only in LISTENING
  -> utterance draft -> final source text
  -> user pauses/resumes or ends
  -> microphone stops before post-processing begins
  -> full-context translation correction
      -> recoverable failure shows input-off retry/exit state
  -> review summary, decisions, and action candidates
  -> edit / accept / dismiss each candidate
  -> choose Quest, Calendar, or Tasks for accepted candidates
  -> final confirmation
  -> publication adapter (not connected in the current prototype)
  -> return to Quest mode and restore drawers
```

Back navigation while listening or paused must not silently hide the capture state. It opens a confirmation that either keeps the session visible or ends input first. Back during processing separately warns that input is already off and the pending result will be abandoned.

If a `ReaderClip` arrives while Conversation Mode is visible, the coordinator keeps the newest clip in process memory without changing modes. Explicitly leaving Conversation Mode then opens that clip in Reader; otherwise no share payload is persisted.

## Visual hierarchy

### General Android validation

The first UI validation runs in Quest HUD's existing 2D fallback on a normal Android device. This is not a separate product or APK. The current scripted pass validates state transitions, lifecycle shutdown, scrolling, editing, and approval. The later live-adapter pass adds permission denial, recognizer recovery, and translation-latency checks before XR layout work begins.

### Android XR

- Conversation Mode is mutually exclusive with Spatial Reader.
- Starting Conversation Mode collapses both quest drawers into small peripheral handles; it does not destroy quest state.
- A primary transcript panel shows the latest source utterance and provisional translation, with older utterances receding in visual priority.
- Listening state, elapsed time, processing location, pause, and end remain persistent and unambiguous.
- The center gaze corridor remains clear; the panel sits below or beside it and must be tested on hardware for legibility and obstruction.
- After capture ends, the same panel changes to review mode. Quest drawers remain collapsed until the user finishes or explicitly exits review.
- Reward effects and unrelated quest prompts are suppressed during listening and review.

## Architecture

```text
Quest HUD app
  -> ConversationModeCoordinator
      -> mutually exclusive Quest / Reader / Conversation routing
      -> host-stop and mode-exit capture boundary
      -> in-memory deferred ReaderClip
  -> 2D Conversation UI (first validation surface)
      -> in-memory ConversationSession
      -> conversation-core
          -> state, utterance, error / retry, review, and final-confirmation models
          -> SpeechRecognizerPort
          -> LiveTranslationPort
          -> ConversationPostProcessor
          -> ApprovedActionPublisher
  -> XR Conversation panel (later adapter)
  -> Android adapters
      -> bounded SpeechRecognizer adapter (2D validation surface)
      -> ML Kit translation adapter
      -> capability-selected post-processor
  -> Quest HUD publishers (later)
      -> local Quest candidate
      -> Calendar candidate
      -> Google Tasks candidate
```

`conversation-core` owns no Compose, XR, Google Workspace, contact-provider, or concrete ML dependencies. The current Compose surface holds its ephemeral `ConversationSession`, while `ConversationModeCoordinator` owns experience routing and the lifecycle input boundary. The future XR surface must reuse the same core contract. Platform and provider APIs remain replaceable adapters.

The core module contains the state model, provider ports, output invariants, error/retry state, editable review, final-confirmation boundary, and unit tests. Quest HUD's first 2D adapter retains fixed Japanese utterances, scripted provisional Korean translations, deterministic post-processing, and review-only destination choices. A separate live branch now owns an Android `SpeechRecognizer` in one bounded utterance at a time, requests `RECORD_AUDIO` only from an explicit start action, exposes capability/remote-processing disclosure before capture, and cancels on pause, mode exit, or host stop. Live capture currently stores only confirmed Japanese source text in memory; it deliberately creates no translation, summary, decision, action candidate, or publication. XR entry keeps that live branch disabled until normal Android physical-device validation passes.

## State and data rules

Session states are:

```text
READY -> LISTENING <-> PAUSED -> PROCESSING -> REVIEW -> CLOSED
  \         \           \          \
   +---------+-----------+-----------> ERROR -> CLOSED
                                           \-> prior active state (recoverable retry)
```

Only `LISTENING` permits microphone use. `PROCESSING` begins only after capture has stopped. An `ERROR` carries recoverable or fatal severity and the prior active state; only recoverable errors can retry. Error, review, and closed states never permit input.

Each finalized utterance keeps these values separately:

- source transcript
- fast `liveTranslation`
- corrected `finalTranslation`
- final-translation provenance: `FULL_CONTEXT` or `USER_EDITED`
- speaker: `SELF`, `PARTICIPANT`, or `UNKNOWN`
- evidence identity and timestamps
- whether the user edited it

The post-processor must return exactly one nonblank correction for every captured utterance. It returns summary bullets, decisions, and uniquely identified action candidates only as `SUGGESTED`; it cannot preapprove a destination. Each action candidate contains a nonempty, duplicate-free set of evidence utterance IDs, and every ID must belong to the current session.

An action remains `SUGGESTED` until the user accepts or dismisses it. Acceptance also requires an explicit `QUEST`, `CALENDAR`, or `TASKS` destination. Approved exports remain empty until a separate final confirmation. Editing review content or changing a candidate decision invalidates that confirmation.

## Identity and contacts

- A new session starts with participant label `행인1` and speaker `UNKNOWN` unless the user edits them.
- Renaming the participant changes only the user-visible session label.
- Contact linking is initiated from a visible **Link contact** action and uses a system selection surface where practical.
- No contact enumeration, background lookup, similarity search, or identity inference is allowed.
- The minimum stable contact reference is stored only if persistence is separately designed and approved.

## Processing strategy

### Speech recognition

The Android adapter must check recognizer capability at runtime. On-device recognition is preferred when available. The platform API is not designed for continuous recognition and an implementation may stream audio to a remote service, so the coordinator operates in bounded utterance segments, exposes recovery, and never claims on-device processing unless capability confirms it.

### Live translation

ML Kit on-device translation is the first adapter candidate. Required language models are prepared before listening where possible. Live output is provisional and never overwrites the source transcript or later corrected translation. Korean–Japanese, Korean–English, and Japanese–English quality and latency are measured separately.

### Post-processing

Post-processing is capability selected:

1. an available on-device implementation,
2. a reviewed cloud implementation after explicit per-feature opt-in,
3. a deterministic fallback that leaves correction/summary/action generation unavailable without losing the transcript.

ML Kit GenAI summarization is beta, device dependent, limited in input size, and foreground-only. It may serve as one adapter but cannot be the only product path. Decision and action extraction need their own typed output validation even if a shared model performs the inference.

## Quest, Calendar, and Tasks approval

Publication is two-stage:

1. review the generated text, assignee, due date, and evidence;
2. select a destination and confirm the write.

The current scripted UI implements editable text, per-candidate accept/dismiss, destination selection, and a separate batch confirmation dialog. It exposes confirmed exports only inside the prototype and has no publisher adapter, so it performs no Quest or Workspace write. Its fixture has no due date; Calendar is therefore disabled instead of implying that an incomplete event can be published.

Destination behavior:

- **Quest**: create an app-local quest candidate through `QuestHudStore` only after confirmation.
- **Calendar**: preview title, date/time, and description first. The current Calendar scope is read-only, so write scope must be requested only after the user chooses Calendar and approves the candidate.
- **Tasks**: preview list, title, notes, and due date first, then use the existing Tasks write authorization after final confirmation.

Batch acceptance must still show every item and destination before a write. Partial publication reports success and failure per candidate and never silently retries a rejected item.

## Validation order

1. Unit-test `conversation-core` state, evidence, editing, error/retry, and final-confirmation invariants. (implemented in source)
2. Add a 2D Conversation setup/live/review flow using scripted utterances, including truthful zero/partial results and rejection of non-fixture input. (implemented in source)
3. Bind input to Activity/mode lifecycle, defer Reader shares without replacing an active conversation, and add UI coverage for empty capture, host stop, scrolling review, and final confirmation. (implemented and validated on the Android XR AVD)
4. Run the current scripted flow and lifecycle checklist on a normal physical Android device. (physical-device gate pending; local and AVD results do not close it)
5. Add microphone permission and a bounded Android `SpeechRecognizer` adapter. (implemented and tested with fake recognizer UI coverage on the Android XR AVD)
6. Validate denial/settings return, pause, stop, Activity backgrounding, service loss, segment restart, battery, and remote-processing disclosure on normal physical phones before enabling XR microphone capture. Use [DEVICE_UAT.md, C01–C14](DEVICE_UAT.md#conversation-mode-normal-physical-android-device). Setup refreshes permission on resume; returning from settings still requires explicit first-start.
7. Add and benchmark ML Kit live translation for the selected language pairs.
8. Replace the deterministic fake with a capability-selected post-processor while preserving the existing typed output validation and transcript fallback.
9. Add real Quest/Calendar/Tasks publisher adapters behind the existing final-confirmation boundary and test partial publication.
10. Connect the same core contract to the XR panel and test obstruction, comfort, thermals, battery, and microphone behavior on physical XR hardware.

## Success measures

- time from Start to first provisional transcript
- time from finalized utterance to live translation
- recognition restart/failure count in a 10-minute session
- transcript, translation, and action correction rates
- action candidate acceptance, edit, and dismissal rates
- time from End to review availability
- successful understanding of microphone state and processing location
- accidental or unconfirmed external writes: target `0`

Targets are set only after a device baseline exists; the project does not promise unsupported accuracy or latency.

## Open decisions

- first supported language pairs
- concrete cloud provider and retention terms, if any
- text persistence, encryption, deletion, and default retention period
- whether optional raw-audio retention will remain permanently excluded
- participant-facing capture notice beyond the user's own display
- Calendar write-scope UX and whether Calendar publication belongs in the first MVP

## Official references

- [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer)
- [ML Kit on-device translation](https://developers.google.com/ml-kit/language/translation/android)
- [ML Kit GenAI summarization](https://developers.google.com/ml-kit/genai/summarization/android)
- [Jetpack Compose for XR spatial UI](https://developer.android.com/develop/xr/jetpack-xr-sdk/ui-compose)
