# Development notes

## Toolchain

| Piece | Version |
| --- | --- |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 (Compose compiler plugin bundled) |
| kapt | bundled with Kotlin 2.0.21 (Room) |
| Gradle | 8.9 (CI; no wrapper committed) |
| compileSdk / targetSdk | 35 |
| minSdk | 26 |
| JDK | 17 |

## Local builds

```bash
export ANDROID_HOME=$HOME/Android/Sdk
gradle testDebugUnitTest
gradle assembleDebug
```

`assembleDebug` produces `app/build/outputs/apk/debug/app-debug.apk` with the
`.debug` application-id suffix, so it can sit next to a release build.

### Release signing

CI signs a release only when these repository secrets exist:

- `GOJO_KEYSTORE_BASE64` — base64 of your keystore (`base64 -w0 release.keystore`)
- `GOJO_KEYSTORE_PASSWORD`, `GOJO_KEY_ALIAS`, `GOJO_KEY_PASSWORD`

Nothing else is required, and no keystore is ever committed.

## Where to change what

- **Command vocabulary** → `command/CommandParser.kt` (pure, add a `Command` variant and
  a pattern; keep the tests next to it green).
- **Clock parsing** → `command/TimeParser.kt` (also pure; `TimeParserTest` covers
  English, Tanglish and relative times).
- **Any device action** → `device/DeviceController.kt` or
  `accessibility/GojoAccessibilityService.kt`, then wire the result in
  `command/CommandExecutor.kt`. Executors must report failure honestly instead of
  pretending something happened.
- **AI provider** → implement `AiProvider` (`ai/AiProvider.kt`) and swap it in
  `GojoContainer`.
- **Prompts / persona** → `ui/GojoViewModel.systemPrompt()`.
- **Look and feel** → `ui/theme/Theme.kt` and `ui/components/GojoComponents.kt`.

## Adding a feature — the checklist I use

1. Model it as a `Command` (or a pure function) first, with a unit test.
2. Execute it in `CommandExecutor` with an explicit failure path and, for anything
   irreversible, `needsConfirmation = true`.
3. Surface permission needs through `CommandResult.needsPermission` so the UI can send
   the user to the right settings screen.
4. Update `FEATURE_STATUS.md` — if it is not verified, say so.

## Testing

```bash
gradle testDebugUnitTest
```

Current suites: `CommandParserTest` (14 assertions groups across English/Tanglish),
`TimeParserTest` (clock rules), `GeminiProviderTest` (SSE parsing, request body shape,
HTTP 429 handling, missing-key short circuit — no network, uses MockWebServer).

There are no instrumented tests yet; the ones that matter most would be
`GojoAccessibilityService` (needs a device) and the Room DAOs (needs Robolectric or an
emulator). Both are listed in FEATURE_STATUS.md as gaps rather than pretended.
