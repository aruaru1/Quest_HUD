# Quest HUD device UAT

This checklist separates the currently implemented same-device Android intent bridge from the future transport required between a Samsung DeX device and a separate Android XR headset.

## Automated preflight

Use JDK 17 and Android SDK 36 or newer, then run:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat :app:connectedDebugAndroidTest :dex-companion:connectedDebugAndroidTest
```

The connected tests verify the receiver mapping and every package-targeted handoff field on an attached emulator or device.

The AVD privacy smoke test must also show that the long-lived Quest HUD and DeX task records contain only their text-free internal open actions. The transient share activity and its original `ACTION_SEND` extras must disappear after the handoff completes.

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
