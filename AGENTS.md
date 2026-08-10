# Quest HUD development instructions

## Product boundary

- Quest HUD is an explicitly launched Android XR application, not a system-wide overlay.
- Keep the center of the user's view unobstructed and keep reward effects brief.
- Do not add continuous recording, facial recognition, contacts access, or third-party game assets.
- Request Google scopes only after an explicit user action and keep access tokens out of logs and persistent storage unless a reviewed encrypted design is introduced.

## Engineering workflow

- Use `codex/*` feature branches and stage only files belonging to the current change.
- Keep GitHub Actions token permissions read-only and pin actions to commit SHAs.
- Before publishing changes, run `testDebugUnitTest`, `lintDebug`, and `assembleDebug` with the Gradle wrapper.
- Treat Jetpack XR as preview software: verify spatial capability at runtime and keep the 2D fallback functional.
- Never commit `local.properties`, OAuth credentials, signing keys, calendar/task data, or generated APKs.
