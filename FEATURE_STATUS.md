# FEATURE_STATUS

Honest ledger. "Implemented" means the code path exists and compiles in CI; unit-tested
where the logic is pure. **No physical-device pass has been done yet** — items marked ⚠️
are the ones most likely to need a device-specific fix.

## Implemented

| Area | Feature | Evidence |
| --- | --- | --- |
| UI | Dark Material 3 UI, animated AI core, chat, 5-tab dashboard | `ui/theme`, `ui/components`, `ui/screens` |
| UI | Listening / thinking / speaking states, waveform, status chips | `HomeScreen.kt` |
| AI | Gemini streaming via SSE, cancel, retryable error surfacing | `ai/GeminiProvider.kt`, `GeminiProviderTest` |
| AI | Configurable model, system prompt with device + memory context | `GojoViewModel.systemPrompt` |
| AI | Pluggable provider interface | `ai/AiProvider.kt` |
| Security | Key in Keystore-backed `EncryptedSharedPreferences`, never in source | `core/GojoSettings.kt` |
| Security | Cleartext traffic forbidden | `res/xml/network_security_config.xml` |
| Commands | English + Tamil/Tanglish parser | `command/CommandParser.kt`, `CommandParserTest` |
| Commands | Natural clock parsing ("at 7 pm", "in 10 min", "night 8 ku") | `command/TimeParser.kt`, `TimeParserTest` |
| Device | Open app by fuzzy name, list installed launcher apps | `device/DeviceController.kt` |
| Device | Settings deeplinks (Wi-Fi, BT, sound, display, notifications, accessibility…) | same |
| Device | Media volume %, up/down, mute | same |
| Device | Torch on/off via `CameraManager.setTorchMode` | same |
| Device | Battery, charging, network, Wi-Fi, device info | `core/DeviceProbe.kt` |
| Device | Alarm creation via `AlarmClock.ACTION_SET_ALARM` | `DeviceController.setAlarm` |
| Memory | Room-backed chat history, memories, drafts | `data/GojoDatabase.kt` |
| Memory | Add / delete / clear memory, recall, "forget X" | `CommandExecutor`, `MemoryScreen` |
| Reminders | Create, list, cancel; AlarmManager + boot re-arm + WorkManager sweep | `reminder/Reminders.kt` |
| Voice | Push-to-talk STT (device recognizer), TTS with rate + locale | `voice/Voice.kt` |
| Accessibility | Read screen text, tap by label, type, scroll, back, home; password fields skipped | `accessibility/GojoAccessibilityService.kt` |
| Screen | MediaProjection capture + on-device ML Kit OCR, ongoing notification | `screen/ScreenCaptureService.kt` |
| Overlay | Floating bubble: drag, tap to talk, long-press to hide | `overlay/FloatingAssistantService.kt` |
| Content | Caption / hashtag / script / reel / description / post / idea / image-prompt drafts | `GojoViewModel.generateContent`, `StudioScreen` |
| Safety | Confirmation dialog for tap / type / forget; setting to disable | `Command.needsConfirmation` |
| Vision | Live camera preview (front/back), on-device face counting | `vision/VisionController.kt` |
| Vision | Multimodal questions about the frame (see / look at me / read this / healthy) | `GeminiProvider.vision`, `VisionScreen` |
| Vision | Introduce people by name, "who is this?" against saved photos | `VisionScreen`, `Person` table |
| Vision | Local observation log, capped at 200 rows, switchable and deletable | `Observation` table |
| Vision | Explicit cloud-vision consent switch, off by default | `GojoSettings.cloudVision` |
| Voice | Streaming TTS — speaks each sentence as it arrives | `GojoViewModel.feedSpeech` |
| Device | Recent apps, notification shade, quick settings via accessibility | `GojoAccessibilityService` |
| Device | Screen reading across every window, not just the focused one | `allWindowsText()` |
| Setup | "Test key" button that really calls the model and reports the result | `GojoViewModel.testKey` |
| Offline | Rule-based commands, memory, reminders and history work with no network | parser + Room paths |
| CI | Unit tests + debug APK + `GOJO-APK` artifact on push to `gojo`/`main` | `.github/workflows/android-build.yml` |

## Partially implemented / needs the device

| Feature | Reality |
| --- | --- |
| ⚠️ Wake word | Real foreground service that re-arms the platform recognizer and only then hands text to the app. Accuracy, latency and battery depend on the device speech service; some OEMs kill it. No custom hotword model. |
| ⚠️ Tamil STT/TTS | Uses the system engine. Works only if the device has a Tamil recognizer/voice installed. Otherwise it falls back to the default locale. |
| ⚠️ Accessibility actions | Correct use of the API, but real apps differ: labels may be missing, some screens block accessibility. Failures are reported, never faked. |
| ⚠️ Face recognition | There is **no biometric embedding model** bundled. "Who is this?" sends the live frame plus up to four photos you saved, and Gemini compares them. It can be wrong or unsure — it is told to say so. |
| ⚠️ Vision accuracy | Answers depend on light, angle and the model. Frames are 640px, so fine print is unreadable — use the OCR path for text. |
| ⚠️ Streaming speech | Chunk boundaries can clip an abbreviation ("Dr." reads as a full stop). |
| ⚠️ Screen OCR | Bundled ML Kit Latin model — good for English, weak for Tamil script. Frames are captured at screen resolution and cropped, so very tall screens may need a scroll-and-retry. |
| ⚠️ Overlay bubble | Works, but Android 12+ hides overlays over some system screens, and FGS type `specialUse` may draw extra Play Store review scrutiny. |
| Social media understanding | Only generic: read the visible screen/OCR text and summarise it. No platform APIs, no login handling, no automated posting — drafts only. |
| Content publishing | Copy/share sheet only. GOJO never posts for you. |
| Offline AI | None. Offline mode means "rules only"; there is no on-device LLM. Cloud replies require a key + connection and say so. |

## Not possible on stock Android (documented, not faked)

- Silent install/uninstall of other apps — requires the package installer + user confirmation.
- Programmatic Wi-Fi or mobile-data toggling (Android 10+) — settings panels only.
- Reading another app's content without accessibility or screen capture.
- Screenshots without the MediaProjection consent dialog.
- Background microphone without a visible foreground-service notification.
- Executing AI-generated code or shell commands — deliberately absent.
- **Continuous background camera watching.** A camera foreground service is possible, but
  Android shows a permanent notification, Play policy restricts background camera, and it
  drains battery fast. Vision therefore runs while GOJO is open. This is the main place
  where "Jarvis" cannot be literal.
- Root-level control (locking the device silently, toggling anything a normal app cannot
  reach). Accessibility + intents are the ceiling for an unrooted app.

## Verified by CI (commit-level truth)

| Check | Result |
| --- | --- |
| `gradle testDebugUnitTest` | ✅ 35 tests pass |
| `gradle assembleDebug` | ✅ APK built, uploaded as `GOJO-APK` |
| APK size | 14.0 MB debug (12.9 before camera; 55 MB originally — swapping bundled ML Kit OCR for the Play Services variant removed 41 MB of native libraries) |
| Release APK | `gojo-v2.0.0` release asset, downloadable |

## Test coverage

| Suite | Status |
| --- | --- |
| `CommandParserTest` | ✅ English, Tanglish, Tamil keywords, confirmations |
| `TimeParserTest` | ✅ absolute, relative, tomorrow, daily, Tanglish night |
| `GeminiProviderTest` | ✅ SSE parsing, request shape, 429 handling, missing key |
| Room DAO tests | ❌ not written (needs Robolectric or an emulator) |
| UI / Compose tests | ❌ not written |
| Accessibility service test | ❌ needs a device |
| Physical-device pass | ❌ **not done** — this is the biggest gap |

## Next steps that would add real value

1. A device pass on a real phone (reminders in Doze, accessibility on WhatsApp/YouTube, bubble drag).
2. Robolectric tests for the DAOs and the ViewModel command routing.
3. Streaming TTS (speak sentence-by-sentence instead of waiting for the full answer).
4. Tamil OCR model if Tamil screen reading matters.
5. Replace the ad-hoc system prompt with a small tool-calling loop so the model can pick
   from `Command` variants itself (still typed, still confirmed).
