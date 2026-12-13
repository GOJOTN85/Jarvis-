# GOJO security model

## Secrets

- **No API key is ever in the source, the APK's resources, or git.** The user pastes it
  into Settings at runtime.
- It is written to **`EncryptedSharedPreferences` backed by a Keystore master key**
  (`AES256_GCM`, AES256_SIV for keys). See `core/GojoSettings.kt`.
- If a device's Keystore is broken the code falls back to plain preferences so the app
  still runs, and that is the *only* case where the key is not at-rest encrypted.
- No secret is logged. No exception message contains the key.

## Network

- Only `https://generativelanguage.googleapis.com` is contacted (`network_security_config.xml`
  forbids cleartext for everything).
- Request bodies contain the user's prompt, recent turns, and up to five memory items.
  Nothing else. No device identifiers, no contact list, no files.
- Offline mode blocks all cloud calls even when a key is present.

## Permissions, and why each one exists

| Permission | Used for | Not used for |
| --- | --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Gemini calls, online status | analytics, ads |
| `RECORD_AUDIO` | push-to-talk, wake word (only while its notification shows) | background recording |
| `POST_NOTIFICATIONS` | reminder + ongoing service notifications | marketing |
| `SYSTEM_ALERT_WINDOW` | the optional floating bubble | drawing over other apps' content |
| `CAMERA` | torch only (`CameraManager.setTorchMode`, no frames captured) | photos, video |
| `FOREGROUND_SERVICE*` | wake word, bubble, screen share — all show a notification | silent background work |
| `SCHEDULE_EXACT_ALARM` | reminders firing on time | anything else |

## Accessibility service

- Disabled by default, enabled only by the user in Android settings, and Android shows
  its own consent screen with the service description.
- `onAccessibilityEvent` is a **no-op**: GOJO reads the screen only when the user asks
  ("read the screen"), not continuously, and never persists or transmits event content.
- Password fields are skipped (`isPassword`), and typing only targets non-password
  editable fields.
- It cannot bypass security prompts; it performs ordinary clicks/scrolls/back/home.

## Screen sharing

- Only after the Android MediaProjection consent dialog. An ongoing notification is
  always visible while it runs, and the user can stop it from GOJO.
- Frames are OCR'd **on device** with ML Kit, then the bitmap is recycled. Only the
  extracted text is kept, in memory, and only sent to Gemini if the user explicitly
  taps "Summarise screen".

## Destructive actions

Tap, type, forget-memory and any future send/publish/delete action are gated behind
`Command.needsConfirmation` plus the *Confirm sensitive actions* setting, which shows a
dialog before execution. GOJO never generates and runs code, and never executes shell
commands.

## Reporting

This is a personal project repository. Open an issue, or if it is sensitive, contact the
repository owner directly rather than filing publicly.
