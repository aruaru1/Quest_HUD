# Quest HUD device UAT

The next release gate is Conversation Mode on a normal physical Android device. Emulator/fake-recognizer results cannot close this gate. The same-device ReaderClip bridge and physical DeX/XR checks remain separate.

## Automated preflight

Use JDK 17 and Android SDK 36 or newer, then run:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat :app:connectedDebugAndroidTest :dex-companion:connectedDebugAndroidTest
```

The connected tests verify the receiver mapping and every package-targeted handoff field on an attached emulator or device.

The AVD privacy smoke test must also show that the long-lived Quest HUD and DeX task records contain only their text-free internal open actions. The transient share activity and its original `ACTION_SEND` extras must disappear after the handoff completes.

## Conversation Mode: normal physical Android device

Use a dedicated test installation of Quest HUD on a normal phone or tablet. Keep the scripted demo available. The live path recognizes Japanese source text only; translation, summaries, action extraction, and publishing are unavailable. The operator must explicitly select live input and start each real microphone segment.

### Identify the tested build

Follow [.github/LOCAL_CHECKS.md](../.github/LOCAL_CHECKS.md). Before building, record the commit SHA, tree, `git status --porcelain=v1`, OS, JDK, and SDK outside the repository. For a dirty tracked tree, preserve its binary diff and SHA-256 too; do not describe that APK as an unchanged commit build. Preserve command exit codes, original logs, test XML, lint reports, and SHA-256 manifests outside Git.

```powershell
git rev-parse HEAD 'HEAD^{tree}'
git status --porcelain=v1
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug :app:assembleDebugAndroidTest :dex-companion:assembleDebugAndroidTest --no-daemon
Get-FileHash -Algorithm SHA256 app/build/outputs/apk/debug/app-debug.apk
# Select one physical device explicitly. Do not install to every connected device.
adb devices -l
adb -s <serial> shell getprop ro.product.model
adb -s <serial> shell getprop ro.build.version.release
adb -s <serial> shell getprop ro.build.fingerprint
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

Keep device serials, screenshots containing speech, transcripts, account data, and recognizer logs outside Git. Use synthetic phrases for the checklist. Do not start live input through an unattended test or retain raw audio. Record recognizer/service identity and version locally, since service/model updates can change behavior independently of the APK.

### Execute and record each gate

For every row record **PASS**, **FAIL**, or **NOT RUN**, the observed behavior, and a local evidence reference. Record separate results for on-device and potentially remote recognition where available; mark an unavailable path explicitly. A fake result validates app behavior only, not Android permission dialogs, microphone hardware, or the system service.

| ID | Operator action | Required observation |
| --- | --- | --- |
| C01 | Open Quest → 원문에서 할 일 만들기 → 음성 미리보기 / 예제 열기 → choose scripted input first. | No microphone prompt/capture. Text entry and scripted input remain usable independently of recognizer availability. |
| C02 | Choose live input on a fresh test install; inspect processing disclosure. | On-device versus potentially remote processing is clear. A remote-capable path requires consent before the first-start button enables; selecting the provider alone requests no permission. |
| C03 | Press first-start, deny microphone permission once, then retry. | No capture after denial. If Android permits another request, explicit retry can ask again; no automatic retry loop. |
| C04 | Deny until Android stops offering the dialog; open app permission settings. Return once without granting, then grant and return again. | While denied, settings recovery remains available. After grant, first-start enables without an unrelated UI interaction. Settings return never starts capture; a new explicit start is required. |
| C05 | Start one Japanese utterance and finish speaking. Wait without pressing another control. | The source result appears once, `MIC OFF` remains visible, and recognition never restarts automatically. Confirm both the app indicator and Android's microphone indicator become inactive. |
| C06 | Select the next speaker manually and start another utterance. Repeat at least 10 times, including silence/no-match. | One bounded segment per press, correct manual speaker label, no duplicate/stale results, no accumulating busy errors. Record count and failures. |
| C07 | Pause during speech; return to the utterance-ready state. | Capture cancels, partial draft is discarded, and both microphone indicators turn off. Resume returns to readiness; only the next explicit start captures. |
| C08 | End during speech and confirm. Also exercise an unresponsive service if reproducible. | Input turns off before completion. A final result may arrive once; after five seconds without a terminal result, forced cancellation completes without inventing a transcript. Mark the real timeout path NOT RUN if unavailable. |
| C09 | Press Back during capture; cancel the confirmation, then repeat and confirm exit. | Cancel keeps the session visible. Confirmed exit stops input before Quest is shown; no hidden capture or later reactivation. |
| C10 | While capturing, press Home, lock/unlock the screen, and switch apps; test each interruption separately. | Backgrounding cancels input. Return leaves it paused/off; neither unlock nor foreground return resumes capture. |
| C11 | Exercise an actual recognizer/service failure or unavailability, then retry where offered. | Error state has the microphone off; recoverable retry returns to readiness, with a separate next-start action. Unavailable/fatal paths retain a usable scripted fallback. Record the actual failure trigger; do not equate airplane mode with every service error. |
| C12 | Rotate while in setup, during capture, and after completion; test the smallest supported window and the device's largest font setting. | No capture restart on recreation. Source data may be lost because it is memory-only. Microphone state and pause/end/exit controls remain readable and reachable by scrolling. |
| C13 | End a session containing recognized source text. | Original text only: no fabricated translations, summary, actions, or external writes. Returning to Quest does not persist/replay the transcript. |
| C14 | Run a 10-minute session with manually started segments; record idle comparison under matching brightness/network conditions. | Record start/end battery %, segment count, elapsed time, service errors, and observed warmth/thermal status. No battery/thermal acceptance claim until these observations are reviewed. |

The gate stays pending until actual physical-device observations exist. Do not enable XR microphone capture solely because these cases pass with fakes on an AVD.

### Local result record

Create this record in the external evidence folder, with C01–C14 initially `NOT RUN`:

```text
Date/time and operator:
Device model / Android version / build fingerprint:
Physical device or emulator:
Recognizer service/version and processing disclosure:
Commit / tree / dirty status / patch SHA-256 (if applicable):
APK SHA-256:
Build command / exit code / original log and hash:
Automated test reports (separate from physical observations):
C01 ... C14: NOT RUN | actual observation | local evidence reference
Battery/thermal baseline and 10-minute observations:
Unreproduced paths / failures / remaining gate:
```

## Same-device contract smoke test

This proves the current two-app contract only. Both APKs must be installed on the same Android device or AVD.

1. Install `app/build/outputs/apk/debug/app-debug.apk`.
2. Install `dex-companion/build/outputs/apk/debug/dex-companion-debug.apk`.
3. Share selected plain text from another app to **Quest HUD DeX**.
4. Confirm the title, source URL, and selected text before sending.
5. Use keyboard `Tab` or pointer input to select **Send to Quest HUD**.
6. Verify Quest HUD opens Reader mode with the same title, URL, text, and `Quest HUD DeX` source label.
7. Return to Quest mode, force-stop both apps, relaunch them from their launcher icons, and confirm the prior clip does not reappear.

Pass criteria:

- no permission prompt, account prompt, or network request
- no blank or silently truncated selected text
- invalid non-HTTP(S) URLs remain blocked in the companion
- the center of view stays free of persistent controls
- no `AndroidRuntime` fatal exception

## Samsung DeX companion UAT

Install only the companion APK on the Samsung device and validate its local experience independently:

- share selected text from the intended browser into **Quest HUD DeX**
- test maximized, windowed, narrow, and portrait-compatible sizes
- navigate title, URL, selected text, and send using keyboard, mouse, and touch
- confirm `Tab` leaves the multiline editor and reaches the send button
- confirm blank text disables send and invalid URLs show an actionable error
- confirm the app requests no runtime permissions and retains no clip history after process death

Pressing send cannot reach a separate XR headset until a cross-device transport is implemented. A same-device Quest HUD installation may be used only as a contract smoke test.

## Android XR receiver UAT

Install only the Quest HUD APK on the headset. Until cross-device transport exists, inject a local `text/plain` share through ADB or another app on that headset.

Verify:

- Reader opens with title, URL, text, and source label intact
- Quest panels are hidden while Reader is active
- vertical, horizontal, depth, and cylinder modes remain readable
- drag, pinch, play/pause, and depth controls work with headset input
- title and source metadata are legible without obstructing the center view
- **QUESTS** returns safely and the received clip is not persisted
- comfort remains acceptable for at least 10 minutes

Record device model, OS/build, Quest HUD commit SHA, APK SHA-256 values, pass/fail per item, screenshots, and any comfort notes.

## Cross-device gate

A Samsung DeX device and a separate Android XR headset cannot exchange an Android `ACTION_SEND` intent directly. Cross-device UAT begins only after a reviewed transport provides:

- explicit discovery and pairing
- mutual user confirmation or an equivalent authenticated trust step
- encrypted local transfer
- bounded `ReaderClip` payload validation on both devices
- visible send, receive, success, rejection, and retry states
- no background collection or automatic page harvesting
- a documented permission and data-retention model
