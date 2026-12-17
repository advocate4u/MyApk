# My Assistant

A standalone Android companion assistant for Hindi and English text tasks. Package: `com.myapk.assistant`.

## Current features
- Hindi (hi-IN) and English (en-IN) speech dictation through Android's configured speech-recognition service. Offline recognition depends on the provider and installed language model; this version does not yet bundle a dedicated offline speech model.
- Read-aloud / text-to-speech through the phone's installed default Android TTS engine. Offline playback depends on an installed offline voice.
- Editable text area, basic whitespace cleanup, basic Roman-Hindi word conversion, copy and share.
- Android text-selection integration through `ACTION_PROCESS_TEXT` where supported.
- Edge-style floating handle: user enables it from the app, grants Android's "Display over other apps" permission, and can tap or drag the handle while using other apps.
- Ongoing foreground notification while the floating handle service is enabled; the handle can be disabled from the app.
- Opt-in restoration after device reboot where Android permits the foreground service start. Android battery/background policies can still stop the service.

## Build
GitHub Actions builds a debug APK on pushes to `main`. Download the `MyAssistant-debug` artifact from the Actions run.

## Samsung Galaxy S21 FE
The floating handle uses Android's overlay permission and foreground-service APIs. It is a separate companion app, not a Samsung Keyboard plugin or a replacement for Samsung Edge Panels. Samsung/Android may restrict overlays or background services depending on settings and power management. Physical-device testing is still required.

## Planned next milestones
1. Test overlay positioning, tap, drag, reboot restoration and battery behavior on the Galaxy S21 FE.
2. Add a truly local Hindi/English speech-recognition engine and verify airplane-mode dictation.
3. Add a compact assistant panel and contextual text actions.
4. Add phone-management integrations incrementally using Android-supported APIs, explicit permissions and confirmation for sensitive actions.

## Privacy and permissions
- Microphone permission is requested when dictation is started.
- Display-over-other-apps permission is requested only when the user enables the floating handle.
- Foreground service is used to keep the user-enabled handle available.
- Boot receiver restores only a previously enabled handle.
- No app-owned cloud AI API or text upload is configured in this version.
