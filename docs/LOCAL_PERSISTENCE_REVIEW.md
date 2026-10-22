# Claude local persistence feedback resolution

Source: Claude CLI session `8a47a102-c1ec-4876-b4fd-563e830e6944`, read-only first review, 2026-10-22. Original review and raw execution evidence are preserved outside the repository in `C:/Users/ks/DevTools/quest-hud-persistence/2026-10-22`. No physical microphone, OAuth, physical XR or deployment verification is claimed.

The first review found one P1 and seven P2 items, all addressed. A real session-limit wait was resolved when this chat resumed at 09:05 Asia/Tokyo. The resumed review confirmed the earlier P1 resolved and identified two additional P2 cases plus a recovery-control refinement; these were also fixed in this PR. Final read-only Claude verification of source `a5afab97308e185ab4a09c7f760450654e1bf28e` reports **no remaining P0/P1/P2 and mergeable**. Claude inspected source/tests; Codex executed the validation gates. Original verification results are preserved as `CLAUDE_0905_VERIFY.md` and `CLAUDE_FINAL_VERIFIED.md` outside the repository.

| Priority | Finding | Applied change | Evidence |
|---|---|---|---|
| P1 | Input replaced when saving/error items change LazyColumn positions; per-character fsync | Stable item keys; feedback stays inside header; 350 ms process-owned debounce; host-stop flush | Two-chunk focus and latest-value instrumentation regression |
| P2 | Local errors overwrite Google sync/reconnect state | Separate storageError flag and local HUD status, Google state unchanged | Source inspection; same remote-store regression suite |
| P2 | Input accepted before initial read, then stale original reviewed | Initial storageBlocked; disabled input; visible draft must match committed input before review | Delayed-read instrumentation regression |
| P2 | Corrupt file permanently blocks local use | Reread preserves file; separately confirmed destructive reset can replace unreadable data | Corrupt snapshot and explicit recovery unit test |
| P2 | 1000 Quest bound has no usable message/cleanup | Korean limit feedback, visible count, confirmed cleanup of completed previous-review Quests; current locked review protected | Retention/cleanup unit test |
| P2 | AtomicFile finish may log replacement failure | Read and compare committed bytes; uncertain commit blocks even already queued writes until reread | Real AtomicFile interrupted-write test; uncertain-commit queue unit test |
| P2 | Oversize paste ignored silently | Forward oversize input to validation while preserving visible accepted input; keep transient feedback through TextField rollback callbacks and earlier in-flight saves | Unit and focus instrumentation tests |
| P2 | Persistence fixtures erase data on physical test devices | Destructive application-file tests require emulator hardware; real AtomicFile test has isolated directory | Hardware guards and instrumented AVD runs |

The storage remains app-private and excluded from automatic backup/device transfer. It saves one current draft/review plus registered local Quests and their completed state. Pending final confirmation is never stored; no Google credentials/data, raw audio, Reader shares or navigation are added to this snapshot.


A final AVD run exposed a transient oversize-paste error being cleared by the String TextField's accepted-value replay. A focused rerun confirmed this was a functional feedback race, not only an offscreen assertion. The fix ignores unchanged accepted input, retains transient input validation separately from in-flight durable saves, and provides explicit force-save retry. A JVM regression reproduces the replay/save sequence; focused typing tests passed on both phone and XR AVDs. Original failed runs remain preserved alongside the successful reruns. Final full-run results are recorded in LOCAL_PERSISTENCE_VALIDATION.md.


## 09:05 resumed review and final resolution

- Initial loading briefly showed a storage error: the HUD now requires an actual storage error or a non-busy blocked state; normal initial loading retains the neutral CTA and Google state.
- Reverting to committed text during a newer in-flight write was incorrectly deduplicated: input now compares against pending/last-queued input, not the committed snapshot. `lastQueuedInput` is recorded before enqueue, reset on successful read/source reset, and updated for memory fixtures.
- Oversize-paste accepted-value replay during that same in-flight window now preserves validation feedback.
- Destructive storage initialization is exposed and allowed only after an actual read failure. An uncertain commit first requires reread.
- Two deterministic latch-controlled tests failed on the previous code and pass after the fix, including fresh-owner restoration and host-stop flush while an older write is held.

Final Claude verification confirms all three resumed-review findings resolved. The full local gate, both AVD suites and the independent process-death probe passed; see [validation](LOCAL_PERSISTENCE_VALIDATION.md).
