# Claude local persistence feedback resolution

Source: Claude CLI session `8a47a102-c1ec-4876-b4fd-563e830e6944`, read-only first review, 2026-10-22. Original review and raw execution evidence are preserved outside the repository in `C:/Users/ks/DevTools/quest-hud-persistence/2026-10-22`. No physical microphone, OAuth, physical XR or deployment verification is claimed.

The first review found one P1 and seven P2 items. All received implementation changes. Claude's verification of these fixes is **pending**: the actual CLI returned `You've hit your session limit · resets 9am (Asia/Tokyo)`. This chat is scheduled to resume at **2026-10-22 09:05 Asia/Tokyo**. Keep the PR in draft until actual final feedback is obtained and handled.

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
