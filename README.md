# Little Kanban

A small, fast, offline personal Kanban board for Android. Columns you can rename and reorder, cards you move with a swipe, a focus timer that logs honest time, and one compact statistics table. No account, no internet, no libraries.

Download the latest APK from [Releases](../../releases). Pre-releases (alpha) are work in progress.

## Build

Needs the Android SDK (platform 36, build-tools 36.0.0) and a `signing.env` next to `build.sh`:

```
KS_FILE=kanban.keystore
KS_PASS=...
```

Then `ANDROID_SDK_ROOT=/path/to/sdk bash build.sh`. Tests: `bash tests/run.sh`. GitHub Actions builds, tests, runs an emulator smoke test and publishes a release for every `v*` tag.
