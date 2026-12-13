# GOJO — Android personal assistant

A native Android assistant written in Kotlin with Jetpack Compose and Material 3.
It talks (Gemini), it listens (device speech recognition), and it actually *does things*
on the phone: opens apps, toggles the torch, sets volume, sets reminders, reads the
screen you are looking at, and drafts content for you.

Install: **[GOJO-2.1.0-debug.apk](https://github.com/GOJOTN85/Jarvis-/releases/download/gojo-v2.1.0/GOJO-2.1.0-debug.apk)**
(14 MB, `com.gojo.assistant.debug`, installs alongside other builds).
Every push also produces an artifact: Actions → Build GOJO APK → `GOJO-APK`.

CI status: unit tests (35) + debug APK build are green on `gojo`.

> Built and compiled in CI. See [FEATURE_STATUS.md](FEATURE_STATUS.md) for exactly what
> is implemented, what is partial, and what Android simply does not allow. Nothing in
> that file is aspirational.

## What it does

**Talk to it**
- Chat UI with a live Gemini stream (answers appear as they are generated).
- Push-to-talk voice input, spoken replies, adjustable speech rate.
- English, Tamil and Tanglish input; the command parser understands all three
  ("Gojo, YouTube open pannu", "en battery evlo?").

**Do things on the phone** (all through public Android APIs)
- Open an installed app by fuzzy name ("open yt" → YouTube).
- Open Wi-Fi / Bluetooth / sound / display / notification / accessibility settings.
- Media volume to a percentage or up/down, torch on/off.
- Battery, charging, network and device info.
- Alarms and reminders ("remind me to study at 7 pm", "daily exercise reminder at 6:30 am").
- Read the current screen, tap a visible button, type into a field, scroll, go back/home
  — via an AccessibilityService the user enables.
- Screenshot OCR through MediaProjection + on-device ML Kit.
- Optional floating bubble and optional "gojo" wake word.

**See and recognise** (Vision tab)
- Live camera with on-device face counting — front or back.
- "What do you see?", "Look at me", "Read this", "Is this healthy?" — answered from the
  actual frame, not from a guess.
- Introduce people by name; "Who is this?" compares the live frame with your saved
  photos and says plainly when it does not know.
- Every frame stays on the phone unless you ask a question with **Camera vision** enabled
  (off by default); the observation log is local and deletable.

**Remember and create**
- Local memory (Room) that you control: add, edit, delete, clear.
- Reminders with AlarmManager, reboot re-arming and a WorkManager safety sweep.
- Content studio: captions, hashtags, reel ideas, scripts, YouTube descriptions, post
  drafts, image prompts — saved as drafts, copy/share to any app. Never auto-posts.

## Requirements

- Android 8.0 (API 26) or newer; targets API 35.
- JDK 17 for building, Android SDK platform 35 + build-tools 35.0.0.
- A Gemini API key from <https://ai.google.dev> (optional — the app is useful without it).

## Setup

```bash
git clone https://github.com/GOJOTN85/Jarvis-.git
cd Jarvis-
git checkout gojo
gradle testDebugUnitTest     # unit tests
gradle assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
```

No Gradle wrapper is committed; use Gradle 8.9+ (CI pins 8.9). Android Studio can open
the project directly after `git checkout gojo`.

## First run

1. Open **Settings** in the app and paste your Gemini key (stored Keystore-encrypted).
2. Grant microphone + notification permissions when asked.
3. Optional: **Device → Accessibility → Enable** to let GOJO read and tap on screen.
4. Optional: **Device → Floating bubble** (needs the overlay permission) and **Wake word**.
5. Try: `open youtube`, `battery evlo`, `torch on`, `remind me to call amma at 8 pm`.

## Architecture

```
app/src/main/java/com/gojo/assistant/
  MainActivity.kt          Compose host, permission + MediaProjection launchers
  GojoApp.kt               Application + manual DI container
  core/                    encrypted settings, notifications, device probes
  ai/                      AiProvider interface + Gemini streaming client
  command/                 Command model, multilingual parser, time parser, executor
  device/                  intents, apps, volume, torch, alarm, status
  data/                    Room entities, DAOs, database
  reminder/                scheduler, alarm/boot receivers, WorkManager sweep
  accessibility/           GojoAccessibilityService (read/click/type/scroll)
  screen/                  MediaProjection capture + ML Kit OCR
  overlay/                 FloatingAssistantService (bubble)
  voice/                   SpeechRecognizer + TextToSpeech, WakeWordService
  ui/                      ViewModel, theme, components, screens
```

Single-module MVVM: the ViewModel owns state and command routing; the executor only
touches Android APIs; the parser and time rules are pure Kotlin and unit tested.

## Known limitations

Android forbids or restricts several things this kind of app is often *claimed* to do.
GOJO does not fake them: silent install/uninstall, programmatic Wi-Fi or mobile-data
toggling, reading other apps' content without accessibility, screenshots without
consent, background microphone use without a visible notification. Details and the
fallbacks used are in [FEATURE_STATUS.md](FEATURE_STATUS.md).

## Licence / ownership

Personal project of GOJOTN85. Use at your own risk; no warranty.
