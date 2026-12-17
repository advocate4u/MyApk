# My Assistant

A standalone Android companion app for Hindi and English dictation and text assistance. Package: `com.myapk.assistant`.

## Features
- Hindi (hi-IN) and English (en-IN) speech dictation using Android's configured speech-recognition service.
- Read-aloud / text-to-speech using the phone's already installed default Android TTS engine (such as Samsung or Google TTS); no TTS engine is bundled in this APK and no separate TTS app is required if a compatible engine is already enabled.
- Editable text area.
- Basic whitespace and line-break cleanup.
- Small offline Roman-Hindi word conversion helper (not a full transliteration engine or translation service).
- Copy and share text.
- Android text-selection integration through `ACTION_PROCESS_TEXT` where the host app supports it.
- No cloud AI integration and no text upload in this initial version.

## Build
GitHub Actions builds a debug APK on every push to `main` and supports manual runs. Download the `MyAssistant-debug` artifact from the Actions run.

## Samsung Galaxy S21 FE
The app uses Android's installed speech-recognition service. Recognition language availability, offline support, and accuracy depend on the speech provider and device configuration. This app is a separate assistant; it is not a plugin running inside Samsung Keyboard.

## Permissions and privacy
Microphone permission is requested only when dictation is started. Speech processing is handled by the configured Android speech service; whether it is fully on-device depends on that service. No app-owned cloud API is configured.


Build status: GitHub Actions workflow is configured at `.github/workflows/android.yml`.
