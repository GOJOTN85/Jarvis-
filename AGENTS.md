# GOJO — working notes for agents

Native Android assistant. Kotlin + Jetpack Compose + Material 3, MVVM, single `:app`
module. Repo `GOJOTN85/Jarvis-`, branch **`gojo`**.

## Ground truth about the build

- **There is no JDK, Gradle or Android SDK in this project's runtime.** Do not try to
  compile locally. GitHub Actions is the compiler: push to `gojo` and watch
  `gh run list` / `gh run watch`.
- CI: `.github/workflows/android-build.yml` → `gradle testDebugUnitTest`, then
  `gradle assembleDebug`, uploads artifact **`GOJO-APK`**, ~2–5 min per run.
- **Room uses kapt, not KSP.** KSP's plugin marker would not resolve in CI
  (`Plugin [id: 'com.google.devtools.ksp', version: '2.0.21-1.0.28'] was not found`)
  even though the marker exists on Maven Central. `kotlin-kapt` ships inside the Kotlin
  plugin, so it has nothing external to resolve. Do not switch back without proving
  resolution works.
- **ML Kit OCR is the Play Services variant on purpose**
  (`com.google.android.gms:play-services-mlkit-text-recognition`). The bundled
  `com.google.mlkit:text-recognition` added 41 MB of per-ABI `.so` files (55 MB → 12.9 MB).
  Trade-off: OCR needs Play Services and downloads the model once.
- `secrets` is **not** valid inside a step-level `if`. The keystore check is hoisted into
  a workflow-level `env.HAS_KEYSTORE`.

## Rules that matter more than features here

- **Never claim a feature works without evidence.** `FEATURE_STATUS.md` is a ledger, not
  marketing: implemented / partial / impossible-on-Android / untested-on-device.
- **Never fake a device action.** If a permission is missing, return
  `CommandResult.needsPermission` and tell the user which settings screen to open.
- Anything with consequences (tap, type, delete, send, publish) must set
  `Command.needsConfirmation = true` so the dialog runs.
- No API key in source, resources, tests, docs or git. It lives in
  `EncryptedSharedPreferences` behind a Keystore master key.
- Accessibility: `onAccessibilityEvent` stays a no-op. Read on demand only, skip
  `isPassword` nodes, never persist screen content.
- No generated-code execution, no shell, no silent audio, no silent screenshots.

## Layout cheat sheet

`core/` settings+probes · `ai/` provider + Gemini SSE · `command/` Command, parser, time
parser, executor · `device/` intents/volume/torch · `data/` Room · `reminder/`
scheduler+receivers+worker · `accessibility/` the service · `screen/` MediaProjection+OCR
· `overlay/` bubble · `voice/` STT/TTS/wake word · `ui/` ViewModel, theme, components,
screens.

## How to iterate

1. Touch code, keep it compiling (mind the imports — CI catches them one run later).
2. `git add -A && git commit && git push origin gojo`.
3. `gh run watch $(gh run list --limit 1 --json databaseId --jq '.[0].databaseId') --exit-status`.
4. On failure: `gh run view <id> --log-failed | grep -E "e: file|error:"`.
   On test failure: download the `test-reports` artifact and read the HTML.
5. Update `FEATURE_STATUS.md` whenever behaviour changes.

## Release

```bash
gh run download <run> -n GOJO-APK -D .tmp/apk
gh release create <tag> .tmp/app-debug.apk#GOJO-<ver>-debug.apk --notes-file .tmp/notes.md
```
