# Quest HUD decisions

This document records durable product, repository, and architecture decisions. Current progress belongs in `PROJECT_STATUS.md`; historical conversation context belongs in the dated handoff.

## D-014 — Complete source review to local Quest before adding providers

Status: accepted, 2026-10-22.

The Claude/Astra synthesis in [RECONSTRUCTION_PLAN.md](RECONSTRUCTION_PLAN.md) prioritizes a language-neutral source-review/manual-action/explicit-confirmation/local-Quest loop. Reuse the existing core and preserve XR identity; phone/2D is the first validation surface. Reader/DeX expansion is frozen rather than deleted. Translation, automatic extraction, Google creation and persistence are follow-up decisions. Source review and local Quests are memory-only, retained by an Activity-scoped ViewModel across recreation. Finishing the Activity/task or process termination loses the data; there is no process-death recovery. Publication checks current revision and locks the reviewed session; deterministic session/candidate identity prevents repeat insertion within the process.

## D-001 — Quest HUD is an independent top-level project

Status: accepted

Date: 2026-08-10

Decision:

- Product, Codex saved project, local source root, Git repository, and private GitHub repository all use the `Quest_HUD` boundary.
- The existing local root is `C:\Users\ks\CLOUD\Projects\Quest_HUD`.
- Registering the project in Codex must reuse that folder and must not create a duplicate source tree.

Reason:

Quest HUD moved beyond idea exploration into an implemented Android XR application with its own code, tests, PR history, and CI.

## D-002 — Creation_Application remains an incubator and provenance repository

Status: accepted

Date: 2026-08-10

Decision:

- Keep general XR ideas, unrelated app concepts, and the original See-Through XR Browser prototype in `Creation_Application`.
- Do not move, delete, or rewrite its history as part of Quest HUD work.
- Reference its reader foundation by commit when provenance matters.

Reason:

`Creation_Application` contains broader exploration and a separate `app-xr`, `app-dex`, and `reader-core` scaffold. It also has user-owned untracked files. Treating it as a source folder for Quest HUD would blur repository ownership and risk unrelated changes.

## D-003 — Migrate stable capabilities; do not share live source across repositories yet

Status: accepted

Date: 2026-08-10

Decision:

- The reader foundation was migrated into Quest HUD's own `spatial-reader` module with provenance to `Creation_Application` commit `a48535b`.
- Do not add a Git submodule, composite build, or cross-repository local path dependency for the current prototype.

Reason:

An owned module keeps Quest HUD independently buildable and reviewable. A shared package can be reconsidered only after two active products need coordinated releases and the API stabilizes.

## D-004 — Quest and Reader are exclusive experience modes

Status: accepted

Date: 2026-08-10

Decision:

- Hide Quest panels while Spatial Reader is active.
- Provide an explicit return to Quest mode.
- Keep a 2D fallback for non-spatial environments.

Reason:

Displaying both systems together obstructs the center view and weakens the game-like HUD hierarchy.

## D-005 — Live status and historical handoff have different roles

Status: accepted

Date: 2026-08-10

Decision:

- `PROJECT_STATUS.md` is the live implementation and blocker record.
- `DECISIONS.md` contains durable reasons and boundaries.
- `IMPLEMENTATION_PLAN.md` contains milestone history and planned architecture.
- `CHATGPT_HANDOFF_2026-08-10.md` preserves conversation context and a resume prompt.
- Current source and Git history override every document when facts conflict.

Reason:

A dated handoff becomes stale. Mixing it with live status forces future sessions to repeat repository discovery or follow obsolete milestones.

## D-006 — Do not commit the second downloaded handoff as another status source

Status: accepted

Date: 2026-08-10

Decision:

- Keep `C:\Users\ks\Downloads\CHATGPT_HANDOFF_2026-08-10_2.md` outside the repository.
- Absorb its valid project-boundary and document-role guidance into the canonical files instead.

Reason:

The downloaded snapshot describes PR #1 and `9be8afb`, while the repository has progressed through PR #18 and `520c4fb`. Committing it beside the current handoff would create competing instructions.

## D-007 — The first DeX integration is explicit and local

Status: accepted

Date: 2026-08-10

Decision:

- Start with user-selected text, source title, and URL packaged as `ReaderClip`.
- Use a reviewed local Android intent/share boundary before considering accounts or cloud sync.
- Do not automatically harvest full pages in the first milestone.

Reason:

This proves the handoff contract and same-device review UX while minimizing permissions, data transfer, and architecture commitment.

## D-008 — The Quest HUD DeX companion is an owned module

Status: accepted

Date: 2026-08-11

Decision:

- Keep the sender in this repository as the independent `dex-companion` Android application module.
- Keep the wire model and limits in the lightweight `reader-clip-contract` library shared by the XR app and companion.
- Use `Creation_Application/app-dex` only as read-only provenance; do not add a live source dependency or edit that repository for Quest HUD work.

Reason:

The sender and receiver now form one reviewed product boundary and need one versioned local contract. Keeping both in Quest HUD avoids cross-repository source coupling while preserving the earlier incubator unchanged.

## D-009 — Android intents are a same-device bridge, not the DeX-to-XR transport

Status: accepted

Date: 2026-08-11

Decision:

- Treat the current package-targeted `ACTION_SEND` flow as a same-device contract and UI prototype.
- Do not describe two APKs running on one AVD as a physical DeX-to-XR transfer.
- Require a separate reviewed transport before a Samsung DeX device can send a `ReaderClip` to an Android XR headset.
- Hold the Android Cross device SDK because its current Developer Preview is not for production and supports phone/tablet surfaces rather than XR.
- Keep Nearby Connections as a candidate, not an adopted dependency, because it requires discovery-related runtime permissions and confirmation UX that must be reviewed against the product boundary.

Reason:

Android intents do not cross device boundaries. Adding wireless discovery without an explicit architecture and permission decision would invalidate the current no-permission claim and create an unreviewed trust boundary.

References:

- [Android Cross device SDK overview](https://developer.android.com/guide/topics/connectivity/cross-device-sdk/overview)
- [Nearby Connections Android setup and permissions](https://developers.google.com/nearby/connections/android/get-started)

## D-010 — Share payloads pass through transient tasks

Status: accepted

Date: 2026-08-11

Decision:

- Export only dedicated `text/plain` share receiver activities for inbound clips.
- Give each receiver a separate task affinity, exclude it from Recents, and finish/remove it immediately after validation.
- Transfer a validated clip or draft exactly once through process memory.
- Launch the long-lived Quest HUD or DeX activity with a text-free internal action.

Reason:

Replacing an activity's local `Intent` reference does not rewrite the launch intent retained by Android's task manager. A transient receiver limits the lifetime of the original share extras without adding disk persistence, a background service, or another permission. If the process dies during the handoff, losing the clip is the privacy-preserving failure mode.

## D-011 — Conversation Assist Lite becomes Quest HUD Conversation Mode

Status: accepted

Date: 2026-08-11

Decision:

- Retire Conversation Assist Lite as an independent product and roadmap.
- Move its product scope into Quest HUD as Conversation Mode, with provenance to `Conversation_Assist` commit `941c113`.
- Keep session state, speech recognition, translation, post-processing, and action approval behind an owned `conversation-core` module and provider ports.
- Validate the shared core and a 2D Quest HUD surface on general Android before connecting the same state to an XR conversation panel.
- Collapse existing quest panels while a conversation or its review is active, and keep Spatial Reader mutually exclusive with Conversation Mode.
- Permit microphone use only during an explicitly started `LISTENING` state; stop it before post-processing.
- Treat `행인1`, speaker assignment, names, and contact links as user-controlled labels and references, never inferred identity.
- Accept post-processor output only as unapproved suggestions with exact transcript coverage and in-session evidence.
- Require editable review, destination selection, and a separate final confirmation before exposing any generated Quest, Calendar, or Tasks item to a publisher.
- Stop bound input when the host leaves the foreground or Conversation Mode exits. Keep an incoming Reader share in memory until the user explicitly exits the visible conversation.

Reason:

Conversation assistance complements the existing HUD and follow-up workflow, while a separate app would duplicate identity, authorization, and XR presentation. A UI-independent core preserves testability and provider flexibility without creating another product boundary. Explicit capture, lifecycle, review, and publication states prevent always-on recording, hidden identity matching, fabricated evidence, and unreviewed external writes.

## D-012 — Bounded Android speech capture is a disclosed 2D validation path

Status: accepted

Decision:

- Use the Android `SpeechRecognizer` only as a single, user-started Japanese utterance capture segment; never loop or advertise it as continuous recognition.
- Prefer the API 31+ on-device recognizer when the platform reports it available. Otherwise label the system recognizer as potentially remote and require the user's explicit confirmation before requesting microphone permission.
- Request `RECORD_AUDIO` only after the user chooses live capture and presses the start control. Show a textual `MIC ON`/`MIC OFF` state at all times.
- Treat pause, Conversation exit, and Activity host stop as immediate cancellation boundaries. Invalidate late callbacks and release the recognizer on close.
- Keep live capture source-only until a truthful translation and post-processing provider exists. It must not reuse scripted translations or generate review results from raw speech capture.
- Keep live microphone capture disabled in XR Home Space and Full Space, including restored input modes and late permission grants, until normal physical Android-device validation passes.

Reason:

`SpeechRecognizer` availability and processing location are implementation-dependent; Android documents that it is not intended for continuous recognition and that a recognizer may send audio to remote servers. The bounded, consented 2D path makes this limitation visible while preserving a deterministic scripted test path and prevents a provisional recognizer integration from overstating privacy or language-understanding capability.

## D-013 — External input and asynchronous mutations fail safely

Status: accepted

Date: 2026-08-13

Decision:

- Copy a selected compass skin into a bounded staging file, validate that it is a decodable PNG within byte, dimension, and pixel limits and has an alpha channel, then atomically replace the installed skin. A failed import keeps the previous skin.
- Decode the installed skin off the UI thread at a display-sized sample, and use a monotonic revision/mutation identity so same-path replacement, reset, and overlapping imports cannot publish stale UI state.
- Treat Calendar target resolution as latest-request-wins. Cancelling navigation, selecting another target, or stopping the Activity invalidates pending resolution before it can update the active waypoint.
- Treat a Google Tasks completion as pending until the remote API confirms it. Identify remote items by source, list, and item ID; merge completion overlays across overlapping syncs so a stale read cannot revive a completed item or erase a retryable failure. On failure keep the quest incomplete and do not show a completion reward.
- Complete samples locally. A complete read of the affected list started after a completion or failure supersedes that result. Failed or limited reads preserve it and cannot establish an empty rail.

Reason:

Document providers, geocoders, and network writes complete outside the initiating UI event and may fail, return late, or supply unexpectedly large input. Bounded staging and explicit pending/request identities keep old data recoverable and prevent stale or failed asynchronous work from being presented as a successful user action.


## D-014 — User-authorized device-local source and Quest persistence

Status: accepted — 2026-10-22

Transferring a transcript requires explicit confirmation to replace a nonblank draft, including pending input. Cancelling leaves the draft and transcript intact.

The user explicitly replaces the reconstruction MVP's ephemeral source/Quest policy. Keep the current draft or source review, candidate decisions, publication lock, user-created local Quests and completion state after full app exit. Replacing the current source is an explicit destructive action; previous local Quests remain. A separate confirmed action deletes all locally stored source and Quests.

Use one process-owned coroutine queue and one versioned, bounded, allowlisted snapshot in Android `noBackupFilesDir`, committed with `AtomicFile` off the UI thread. Publication lock and local Quest batch share a commit; completion rewards follow committed state. Activity finish cannot cancel an accepted save. Pending final confirmation is never serialized. Corrupt/unsupported/unreadable data blocks writes instead of being overwritten; retry rereads the original file. Only a separate destructive recovery confirmation may initialize an unreadable file. Input saves debounce and flush on host stop; committed bytes are verified after AtomicFile replacement.

A task typed directly on the HUD is the user's own text, so saving it is the confirmation. It uses the same queue, limits and snapshot format, has no source evidence, and does not change the open source or review.

Retain the existing no-backup manifest/rules. Do not persist OAuth tokens, remote Workspace data, navigation/location, Reader shares, raw audio, active recognizers or contact lookup keys. Device loss, app uninstall and Android clear-data are outside this local-only retention guarantee. No new dependency, cloud sync, external write or deployment is introduced.
