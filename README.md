# GOJO AI — Android Assistant

Fresh native Android application built with Kotlin and Jetpack Compose.

## Version 1.0.0

- Application ID: `com.gojo.assistant`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17

## Current features

- Dark futuristic Compose chat interface.
- Gemini API integration with configurable model name.
- API key stored locally with AndroidX encrypted preferences.
- Speech-to-text through Android's system speech recognizer.
- Text-to-speech responses.
- Loading state and basic network/API error reporting.
- Local-mode prompt when no API key is configured.

## Setup

1. Build and install the **GOJO-APK** artifact from GitHub Actions.
2. Open GOJO AI and select **Settings**.
3. Enter your Gemini API key and model (default: `gemini-2.0-flash`).
4. Save and send a message.

Get a key from Google AI Studio: https://aistudio.google.com/app/apikey

## Build

GitHub Actions builds on pushes to `gojo` or `main`, and supports manual runs.

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy and limitations

- Message text is sent to Google Gemini only after a key is configured and the user sends a prompt.
- The API key is stored in encrypted Android preferences; it is not hardcoded in the source.
- Speech recognition starts only after the user taps the microphone and grants microphone permission.
- The device's speech-recognition provider may process audio according to Android speech settings.
- This is a clean new foundation. Wake-word listening, phone-wide automation, overlays, accessibility actions, and social integrations are not yet implemented.
