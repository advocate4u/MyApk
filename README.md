# MyAssist

MyAssist is intended to be an offline-first personal phone assistant and secretary for Hindi, English and Hinglish. Its original product vision and testable acceptance criteria are documented in [docs/PRODUCT-VISION.md](docs/PRODUCT-VISION.md). Package: `com.myapk.assistant`.

## Implemented in this repository

- Home, Assistant, Knowledge Studio and Settings screens. The Home screen now includes a single instruction entry point for the currently supported deterministic command set; this is not yet a general conversational AI.
- User-enabled floating assistant handle with drag/size/opacity settings and keyboard-visibility integration. The handle is designed to appear when the on-screen keyboard is detected; OEM behavior must be verified on a physical device.
- Offline dictation through whisper.cpp. The user must import a compatible multilingual GGML model; no speech model is bundled or downloaded.
- Read-aloud through the phone's selected Android TTS engine. Offline speech requires an installed voice that does not require a network connection.
- Text cleanup, basic Roman-Hindi conversion, copy/share and Android `ACTION_PROCESS_TEXT` integration.
- Preview-and-confirm cursor insertion through the enabled accessibility service. It uses the clipboard, replaces its current contents, and requires the user to confirm before insertion.
- Private Knowledge Studio import for PDF, DOCX, XLSX, TXT and common image files. New document imports are encrypted at rest with Android Keystore AES-GCM. Older plaintext imports remain readable and can be explicitly migrated.
- On-device PDF/image OCR using bundled Devanagari/Latin recognition, with bounded page, image and output sizes.
- Local lexical search with source filename and PDF page references. Extracted text is cached only in process memory with entry/size bounds; plaintext extraction is not persisted to disk.
- English/Hindi RTI application template builder with optional locally retrieved source excerpts. This is deterministic formatting and lexical retrieval, not an LLM, model training or legal advice.
- Android 15+ edge-to-edge system-bar insets keep the app header and bottom tabs clear of the status bar and gesture/navigation area; the content area adjusts when the keyboard appears.
- Dictation reports missing microphone permission, missing imported model or unavailable native runtime separately; it never silently falls back to network speech. Read-aloud waits for TTS initialization and chooses an installed offline voice for the selected language.
- Voice phone-command mode transcribes spoken commands locally and routes supported deterministic Hindi/English patterns to a review step. It does not yet understand arbitrary natural-language conversation.
- Spoken contact lookup supports commands such as "Call Mom" and "Text Rahul saying I am running late". With explicit Contacts permission, MyAssist finds matching phone entries, asks you to choose if multiple matches exist, then opens the dialer or SMS composer with the selected number. No manual number entry is required for saved contacts.
- Deterministic offline Hindi/English command router for a limited supported command set. Recognized actions are shown in a review dialog and passed through the encrypted action dispatcher/audit log before Android hand-off; unsupported phrasing is rejected.
- Phone Control Center for flashlight, media volume, brightness (with system permission), Wi-Fi, Bluetooth pairing, mobile data/SIM, hotspot, airplane mode, NFC, location, DND and battery settings. Android system panels handle restricted radio changes.
- Personal Secretary forms for dialer/SMS composer, calendar events/reminders and alarms. Meeting/reminder instructions prefill a reviewable title; the user chooses date/time and completes the calendar action.
- Security action-risk checks and offline APK permission auditing.

## Offline and privacy guarantees

- The merged APK is checked by CI to ensure it does not request `android.permission.INTERNET`.
- Documents are processed locally. Newly imported Knowledge Studio files are encrypted at rest. Legacy plaintext files are identified in the UI until the user explicitly encrypts them.
- The Whisper model is user-imported and remains on-device. Dictation does not fall back to Android's online speech-recognition service.
- The app uses the system-selected TTS engine and reports whether a suitable offline voice is available.
- Cursor insertion does not inspect typed field contents. After explicit confirmation it uses Android accessibility paste; this replaces the current clipboard.
- OCR and extracted text are bounded. The process-local extraction cache is cleared when the app process exits and is not written to disk.

## Build and APK audit

GitHub Actions builds a debug APK on pushes to `main`. Download the `MyAssistant-debug` artifact from the successful Actions run. CI runs manifest policy checks, Android lint, unit tests, the native/Gradle build and a pre-install APK audit.

The APK audit verifies package ID, version metadata, absence of INTERNET permission and APK signature integrity. **It does not prove that the APK can update an already-installed copy.** Before installing over an existing MyAssist installation, compare the signing-certificate SHA-256 digest in the audit report with the installed app's certificate. A certificate mismatch prevents an in-place update. Do not uninstall the existing app to work around a mismatch unless its local data has been backed up and the user explicitly accepts data loss.

For a connected Android device, use `bash scripts/safe_install_apk.sh path/to/app-debug.apk`. It finds the installed package, extracts its installed base APK, compares package ID, signing-certificate SHA-256 and version code, then uses `adb install -r` only when the update is compatible. It never uninstalls the app or bypasses a signature/version mismatch. Set `ADB_SERIAL` when multiple devices are connected. Android's own installer/Play Protect scan remains in control.

## Required physical-device acceptance

CI cannot verify Samsung One UI behavior. Follow [the device acceptance checklist](docs/DEVICE-ACCEPTANCE.md) on the target phone. Overlay behavior, accessibility paste, clipboard replacement, reboot restoration, microphone recording, offline Hindi/English transcription, offline TTS and encrypted-document migration all require physical testing.

- Personal secretary hand-offs for dialer, SMS composer, calendar events/reminders, alarms and messaging/calendar apps. MyAssist does not silently place calls, send SMS, read private messages or bypass Android confirmation screens.

## Known limitations

- No full local LLM or general conversational assistant is integrated. The command router handles a limited set of deterministic patterns; RTI drafting uses a fixed template and lexical source retrieval.
- Wake-word activation is not implemented/verified.
- Secretary actions hand off to Android apps. MyAssist does not independently sync/read SMS, manage calls in the background, or guarantee that a calendar/alarm provider is installed.
- Offline dictation requires the user to import a compatible model; recognition quality and memory use depend on that model and device.
- Keyboard detection, floating-window behavior and cursor insertion require Android settings and physical-device verification.
- Audit/security primitives are not a substitute for a full independent security review.
- The current RTI retrieval pass is intentionally bounded to a small set of recent documents; it is not a complete legal research engine.

## Android target

- Application ID: `com.myapk.assistant`
- Minimum SDK: 29
- Target/compile SDK: 35
- Java/Kotlin target: 17
- Native ABI: arm64-v8a

