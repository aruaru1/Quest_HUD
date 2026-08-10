# Quest HUD development instructions

## Context entrypoints

- Start repository work by reading `README.md`, `docs/PROJECT_STATUS.md`, `docs/DECISIONS.md`, and `docs/IMPLEMENTATION_PLAN.md`, then inspect the current Git state and source.
- Treat `docs/CHATGPT_HANDOFF_2026-08-10.md` as a historical handoff snapshot, not the live status source. When documents disagree, current source and Git history win.
- Keep this repository and its Codex project rooted at `C:\Users\ks\CLOUD\Projects\Quest_HUD`. Do not create another source folder when registering the project in Codex.
- `Creation_Application` is provenance and incubation context only. Do not move, delete, or edit it as part of Quest HUD work unless the user explicitly places that repository in scope.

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
