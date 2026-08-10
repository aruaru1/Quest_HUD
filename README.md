# Quest HUD

Quest HUD is an Android XR prototype that turns a daily plan into a compact game-like interface.

## Prototype scope

- top direction and distance HUD
- left and right quest panels
- sample quests that work without credentials
- Google Calendar read-only and Google Tasks read/write authorization
- Calendar/Tasks REST synchronization after explicit consent
- short completion reward animation
- spatial three-panel layout on Android XR with a responsive 2D fallback

Google access tokens are held in memory only. No OAuth client secret or user data belongs in this repository.

## Build

Use JDK 17 and Android SDK 36 or newer.

```powershell
$env:JAVA_HOME = 'C:\Users\ks\DevTools\android-xr\jdk17'
$env:ANDROID_HOME = 'C:\Users\ks\DevTools\android-xr\android-sdk'
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

See [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) for milestones and Google Cloud setup requirements.
