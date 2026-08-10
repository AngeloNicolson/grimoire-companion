# Grimoire Companion

Android companion app for [Grimoire](https://github.com/AngeloNicolson/grimoire), the terminal flashcard drill system. Drills your decks on the go, in the style of the TUI.

- Syncs decks from a GitHub repo (zipball via the GitHub API — private repos need a fine-grained PAT with read-only Contents). Fully offline after sync.
- Same 3-stage mastery model as the desktop: New/Familiar/Strong with streak targets 3/2/1, wrong answers drop the stage and requeue the card into the next round.
- Same deck format: inline `Question :: Answer` cards and block `Q:/A:/ID:` cards, fence-aware, mixed forms supported.
- Progress stored locally in the desktop's `progress.json` schema (not yet synced between devices).

## Build

```sh
gradle assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Kotlin + Jetpack Compose, compileSdk 35, minSdk 26. Point `local.properties` at your Android SDK.
