# Local source and Quest persistence

After saving finishes, the current source draft/review, action decisions, registered local Quests and completion state survive closing the Activity/task, force-stop and process restart. This replaces the ephemeral policy in the earlier reconstruction snapshot/PDF.

## User-visible behavior

- The current source draft or review is retained (one workspace, not a source history archive).
- All registered local Quests remain, including completed items, until explicit local deletion.
- Registration saves both the locked review and Quest batch before showing success; the stable session/candidate identity prevents duplicates.
- A pending final confirmation is cleared on process restart. Previously registered reviews remain locked.
- Replacing the current source explicitly deletes only that source/review. A separate confirmation deletes all local source/review and user-created Quests. Completed Quests, typed or from previous reviews, can be explicitly cleaned up. The user can also undo a completion, rename a Quest or delete it. Quests linked to the current locked review are protected from renaming, deletion and cleanup. The 1,000-item limit has a visible Korean explanation.
- Loading/saving and errors are shown in source review. Initial loading disables input. HUD shows local storage failures separately from Google sync and reconnect state. A failed write retains the preceding disk snapshot; a failed load blocks writes and offers reread without overwriting the file. Only an actual read failure exposes and permits the destructive confirmation to replace unreadable data. An uncertain commit must be reread first; initialization is never automatic.
- The text field can retain an unsaved edit while an error is shown. Retry saving it before review. Abrupt termination during a pending save can retain the last completed snapshot.

## Storage and privacy

Input saves debounce for 350 ms and flush immediately on host stop. A fixed LazyColumn input key preserves focus across save/error updates; review is disabled until the visible input matches the committed draft. Oversize-paste feedback survives TextField rollback callbacks and older in-flight saves until a genuine edit or explicit retry. Deduplication follows the latest queued input, so reverting to the committed value during an older in-flight write is also saved and flushed.

One process-owned `SourceReviewWorkspace` serializes mutations with a mutex on the main dispatcher and performs reads/writes on `Dispatchers.IO`. An accepted commit runs through disk completion and authoritative state update without Activity cancellation. ViewModels observe only committed local Quests; Google integration/token ownership remains ViewModel scoped.

A version-1 binary allowlist stores source session metadata, utterances, source-edit markers, manual action candidates/decisions, publication count and a minimal local Quest record. It excludes pending confirmation, transient errors, all OAuth/remote Workspace state, locations, Reader shares, contact lookup keys, translations and audio. Domain constructors revalidate restored data; bounds include 4,000 characters per source utterance, 50 utterances, 20 candidates, 1,000 local Quests and a 2 MiB file ceiling. No migration is necessary from the previous memory-only release. Unsupported future versions block writes; do not silently downgrade/reset.

Use app-private `Context.noBackupFilesDir/local-workspace-v1.bin`, with `AtomicFile` staging, flush and sync before replacement. Interrupted writes retain the last complete file. After `finishWrite`, the owner rereads and compares the committed bytes to detect platform rename/close failures that may only be logged. An uncertain commit blocks further writes until reread. No new storage permission or third-party dependency. Existing `allowBackup=false`, cloud-backup and device-transfer exclusions remain. App uninstall, Android clear-data or device loss removes this local-only data; this is not encrypted export or cross-device sync.

Design basis: [Android app-private storage](https://developer.android.com/training/data-storage/app-specific), [AtomicFile](https://developer.android.com/reference/android/util/AtomicFile), [Auto Backup exclusions](https://developer.android.com/identity/data/autobackup).

## Validation

Unit coverage exercises full restore, completion, locked deduplication, final confirmation reset, publication write failure, read failure/blocked writes, queued typing, explicit retention/deletion, Unicode, truncated/unsupported/oversized input and publication/Quest consistency. Instrumentation adds real AtomicFile interruption recovery, Activity owner recreation, the complete MainActivity flow and an external two-phase force-stop probe. Focus regression tests type in two chunks across completed saves, verify initial-load disabling, and check oversize paste feedback. Destructive application-data fixtures refuse physical devices and run only on emulator hardware (`ranchu`/`goldfish`); the AtomicFile test uses an isolated private subdirectory. Final source-aligned evidence is in [LOCAL_PERSISTENCE_VALIDATION.md](LOCAL_PERSISTENCE_VALIDATION.md); the completed Claude review and fix resolution are in [LOCAL_PERSISTENCE_REVIEW.md](LOCAL_PERSISTENCE_REVIEW.md).
