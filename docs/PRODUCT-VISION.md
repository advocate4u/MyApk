# MyAssist product vision and acceptance baseline

## Product definition

MyAssist is a personal, offline-first Android phone assistant and secretary. It is not primarily a dictation editor, a dashboard of disconnected tools, or a cloud chatbot.

The main interaction is one assistant surface: the user speaks or types an instruction in Hindi, English, or Hinglish; MyAssist interprets it; identifies the requested capability and any missing details; presents a clear confirmation when required; performs the action through supported Android APIs or system screens; and reports the outcome aloud and on screen.

All personal data, speech processing, command interpretation, and local knowledge processing remain on the device. No INTERNET permission or mandatory network service is allowed.

## Required user experience

### 1. One assistant, multiple entry points
- A primary assistant screen with one obvious text/microphone input, conversation-style request and result history, and a visible listening/processing/action state.
- A movable compact floating bubble, with an expandable translucent panel.
- The floating assistant can be opened by explicit tap; it must not unexpectedly cover text fields or system controls.
- When a keyboard is visible, the floating entry point can be offered without forcing the user to leave the current app.
- Wake phrase is optional and disabled by default. Only implement it if Android background microphone and foreground-service rules can be met transparently and without always-on recording.

### 2. Speech and language
- Offline multilingual speech recognition for Hindi, English and mixed Hindi-English.
- Model download/import, integrity validation, model selection, storage usage, and clear readiness/error states.
- Quick commands and long dictation must share the same speech engine but route to different workflows.
- Offline text-to-speech must read assistant confirmations and results, not only text in the writing editor.
- If a required model or offline TTS voice is missing, explain the exact setup step. Never silently fall back to online speech.

### 3. Phone and secretary capabilities
- Contact lookup by spoken or typed name; never require manual number entry for a saved contact.
- Calls open the dialer with the resolved contact; the user confirms the call in Android.
- Messages open the SMS composer with recipient and dictated draft; never silently send.
- Calendar events, meetings, reminders and alarms collect missing date/time/details, show a review, then hand off to the appropriate Android provider.
- Read aloud user-selected content and assistant results. Reading private SMS or notifications requires a separate explicit permission design and must never be implied as already supported.
- Device controls include flashlight, brightness, volume, Wi-Fi, Bluetooth/pairing, mobile data, hotspot, airplane mode, location, DND and battery saver. Respect Android restrictions and use system panels/settings when direct changes are prohibited.

### 4. Writing and keyboard integration
- Writing, rewriting, dictation, cleanup and read-aloud are available from the same assistant entry point.
- Support preview-and-confirm insertion at the focused cursor.
- Keyboard visibility detection must have a clear setup/status screen and must not read typed text or password fields.
- A custom IME is a separate deliverable; accessibility-based keyboard detection must not be described as a custom keyboard.

### 5. Local intelligence and privacy
- The command interpreter must distinguish supported commands, missing details, ambiguous requests and unsupported requests.
- A deterministic command router may execute only the explicitly supported command set. It must not pretend to understand arbitrary conversation.
- A local LLM may be added only after a compatible Android runtime, model format, memory footprint, model lifecycle and S21 FE performance are validated.
- Personal content and model output are untrusted input. Neither may bypass action-risk checks.
- Routine reversible actions may proceed only within an explicit user-configured policy. Calls, messages, destructive actions and other sensitive operations require confirmation.
- Keep an auditable local action history without logging message bodies, transcripts or other unnecessary personal content.

## Architecture direction

- A shared local assistant coordinator owns the conversation/request lifecycle and routes to capability interfaces.
- Speech recognition and TTS are independent adapters.
- Capability modules cover contacts/communication, calendar/reminders/alarms, device controls, writing/cursor insertion, and local knowledge.
- Android activities, services, overlays and keyboard integration are presentation/adapters; they must not contain duplicated command interpretation.
- Model storage and model runtime are separate from the conversation coordinator.
- Use bounded background work, lazy model loading, cancellation, and lifecycle-safe UI updates.

## Delivery and verification gates

A capability is not complete merely because a button or screen exists.

For each capability, record:
1. Implemented code path and permissions.
2. Unit tests for parsing, validation and policy.
3. Successful lint, tests, native build and APK audit.
4. Manual test on Samsung Galaxy S21 FE / One UI, including denial, cancellation, missing app/model and failure paths.
5. User-visible result and recovery path.

## Current honest baseline (2026-12-18)

- The repository has offline Whisper JNI recording/transcription, but the user must manually import a compatible model. This is not a complete speech-model download/management experience.
- The command router is deterministic and covers a limited set of patterns. It is not a conversational local AI.
- Contact lookup and confirmation hand-off exist in code for supported call/message commands.
- Secretary and device-control screens exist, but broad hands-free execution and device-level reliability have not been established on the target phone.
- The floating handle is opt-in and currently offers a quick-action panel; it is not a persistent conversational assistant.
- Keyboard support uses an accessibility service for visibility and explicit paste. It is not a custom keyboard/IME.
- Offline TTS depends on an installed offline voice from the phone's selected engine.
- Wake phrase, a local LLM, and full device acceptance on the target Samsung phone are not implemented/verified.

This baseline must be updated only when code, automated tests and device evidence support the change.
