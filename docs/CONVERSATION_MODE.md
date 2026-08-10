# Quest HUD Conversation Mode

Status: scripted 2D validation flow implemented / audio and concrete ML providers not connected

Provenance: migrated from the retired `Conversation_Assist` draft at commit `941c113` on 2026-08-11. Quest HUD is now the only product and roadmap owner for this capability.

## Product definition

Conversation Mode helps the user understand and recover a conversation that they explicitly start. While the session is active it shows utterance-level source text and a fast provisional translation. After the user ends the session it uses the whole transcript to propose corrected translations, a summary, decisions, and action items.

Conversation Mode is part of Quest HUD. It is not a separate application, background recorder, or system-wide overlay.

## Non-negotiable boundaries

- The microphone may be used only after the user presses **Start conversation**.
- Pause and end stop recognition immediately. No background or always-on recording is allowed.
- The UI must continuously distinguish listening, paused, processing, review, and error states.
- Raw audio is not retained by default. The first implementation keeps the active transcript in memory.
- A recognizer that may use a remote service must disclose that before the session starts.
- The default participant label is `행인1`. It is not an inferred identity.
- A name change or contact link happens only through a direct user action.
- Facial recognition, automatic contact matching, covert photography, and mandatory speaker identification are excluded.
- Generated translations, summaries, decisions, and actions are editable suggestions rather than authoritative records.
- Nothing is written to Quests, Calendar, or Tasks until the user reviews the candidate, chooses a destination, and confirms it.

## Experience flow

```text
Quest mode
  -> user opens Conversation setup
  -> choose source/target language and inspect processing disclosure
  -> user presses Start conversation
      -> quest drawers collapse to peripheral handles
      -> Conversation panel becomes primary
      -> microphone is allowed only in LISTENING
  -> utterance draft -> final source text -> fast live translation
  -> user pauses/resumes or ends
  -> microphone stops before post-processing begins
  -> full-context translation correction
  -> review summary, decisions, and action candidates
  -> edit / accept / dismiss each candidate
  -> choose Quest, Calendar, or Tasks for accepted candidates
  -> final confirmation and publication
  -> return to Quest mode and restore drawers
```

Back navigation while listening must not silently hide the capture state. It opens a confirmation that either keeps the session visible or ends recognition first.

## Visual hierarchy

### General Android validation

The first UI validation runs in Quest HUD's existing 2D fallback on a normal Android device. This is not a separate product or APK. It validates state transitions, permission denial, recognizer recovery, translation latency, editing, and approval before XR layout work begins.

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
  -> 2D Conversation UI (first validation surface)
  -> XR Conversation panel (later adapter)
  -> ConversationModeCoordinator
      -> conversation-core
          -> ConversationSession state machine
          -> utterance / review / approval models
          -> SpeechRecognizerPort
          -> LiveTranslationPort
          -> ConversationPostProcessor
          -> ApprovedActionPublisher
      -> Android adapters
          -> SpeechRecognizer adapter
          -> ML Kit translation adapter
          -> capability-selected post-processor
      -> Quest HUD publishers
          -> local Quest candidate
          -> Calendar candidate
          -> Google Tasks candidate
```

`conversation-core` owns no Compose, XR, Google Workspace, contact-provider, or concrete ML dependencies. The 2D and XR surfaces observe the same state and call the same coordinator. Platform and provider APIs remain replaceable adapters.

The core module contains the state model, provider ports, approval boundary, and unit tests. Quest HUD's first 2D adapter drives that core with fixed Japanese utterances, scripted provisional Korean translations, deterministic post-processing, and review-only destination choices. It does not add microphone or contacts permissions to the shipping manifest and does not publish approved candidates.

## State and data rules

Session states are:

```text
READY -> LISTENING <-> PAUSED -> PROCESSING -> REVIEW -> CLOSED
```

Only `LISTENING` permits microphone use. `PROCESSING` begins only after capture has stopped.

Each finalized utterance keeps these values separately:

- source transcript
- fast `liveTranslation`
- corrected `finalTranslation`
- speaker: `SELF`, `PARTICIPANT`, or `UNKNOWN`
- evidence identity and timestamps
- whether the user edited it

The post-processor returns summary bullets, decisions, and action candidates. Each action candidate contains its evidence utterance IDs. Evidence must belong to the current session. An action remains `SUGGESTED` until the user accepts or dismisses it. Acceptance also requires an explicit `QUEST`, `CALENDAR`, or `TASKS` destination.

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

Destination behavior:

- **Quest**: create an app-local quest candidate through `QuestHudStore` only after confirmation.
- **Calendar**: preview title, date/time, and description first. The current Calendar scope is read-only, so write scope must be requested only after the user chooses Calendar and approves the candidate.
- **Tasks**: preview list, title, notes, and due date first, then use the existing Tasks write authorization after final confirmation.

Batch acceptance must still show every item and destination before a write. Partial publication reports success and failure per candidate and never silently retries a rejected item.

## Validation order

1. Unit-test `conversation-core` invariants and provider fakes. (implemented)
2. Add a 2D Conversation setup/live/review flow to the Quest HUD app using scripted utterances. (implemented)
3. Add microphone permission and an Android `SpeechRecognizer` adapter; test denial, pause, stop, service loss, segment restart, battery, and disclosure on physical phones.
4. Add and benchmark ML Kit live translation for the selected language pairs.
5. Add a fake then capability-selected post-processor with typed output validation.
6. Add review-only Quest/Calendar/Tasks candidate publishers and explicit confirmation tests.
7. Connect the same coordinator to the XR panel and test obstruction, comfort, thermals, battery, and microphone behavior on physical XR hardware.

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
