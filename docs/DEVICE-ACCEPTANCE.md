# MyAssist physical-device acceptance checklist

Target: Samsung Galaxy S21 FE, One UI 8 / Android 16. Record OS build, app version, APK SHA-256 and signing-certificate SHA-256 with the test results.

> These checks cannot be completed by GitHub Actions. Mark each item only after observing it on the phone.

## Installation and identity

- [ ] Record currently installed package/version and export or back up any important local documents/settings.
- [ ] Compare the new APK's signing-certificate SHA-256 with the installed package certificate before attempting an update.
- [ ] Confirm package ID is `com.myapk.assistant`, version code increases, and Android accepts the update without uninstalling.
- [ ] Confirm no INTERNET permission is present in the installed package.

## Floating assistant and keyboard

- [ ] Grant overlay permission from the app's explicit enable action.
- [ ] Enable MyAssist keyboard visibility accessibility service in Android settings.
- [ ] Open Samsung Keyboard in Notes, WhatsApp, Chrome and WPS: bubble appears while keyboard is visible.
- [ ] Close keyboard: bubble/panel hides as designed.
- [ ] Tap bubble: panel opens; verify it does not auto-expand on keyboard appearance.
- [ ] Drag bubble to each screen edge, rotate screen, relaunch app and confirm position remains usable.
- [ ] Verify size and opacity settings survive process restart.
- [ ] Disable feature and confirm overlay/foreground notification stops.
- [ ] Reboot with restoration enabled and verify Android permits restoration; repeat with it disabled.

## Phone instructions and secretary

- [ ] Enter "turn on flashlight", review the proposed action, confirm, and verify the torch turns on only after the review.
- [ ] Enter "turn off flashlight" while the torch is on; verify the explicit off instruction is not treated as a toggle.
- [ ] Enter "turn on Bluetooth" and verify Android's Bluetooth panel opens; pair a new device using the system UI.
- [ ] Enter "connect to paired device" and verify the Bluetooth/device UI opens without claiming a connection succeeded.
- [ ] Test Wi-Fi, mobile data, hotspot, airplane mode, location, DND and battery-saver instructions; confirm Android restricted settings are handed off to system UI.
- [ ] Cancel a reviewed command and verify no action launches.
- [ ] Review a call instruction and confirm only the dialer opens; no call is placed.
- [ ] Review an SMS instruction and confirm only the composer opens; no message is sent.
- [ ] Review a meeting/reminder instruction, verify its text is prefilled as a title, choose date/time and duration, and complete it in the calendar app.
- [ ] Set an alarm and verify Android shows its alarm creation UI.

- [ ] On Android 15 / Samsung One UI, verify the status bar does not overlap the header and the four bottom tabs sit above the system navigation/gesture area.
- [ ] Open Assistant with the keyboard visible; verify the content resizes and the bottom navigation does not cover the text editor or microphone controls.
- [ ] Deny microphone permission and tap Start dictation; verify permission guidance appears without a crash.
- [ ] Grant microphone permission with no imported model; verify the Import model prompt appears and no online recognizer is invoked.
- [ ] Import a valid GGML Whisper model and dictate English, then Hindi; verify recognized text is inserted into the writing field.
- [ ] Test a build/device where the native speech library cannot load; verify a readable offline-runtime error appears instead of an app crash.
- [ ] Tap Read aloud immediately after opening Assistant; verify the request waits for TTS initialization.
- [ ] Test an installed offline English and Hindi TTS voice; verify the selected language is spoken and no network voice is chosen.

- [ ] Import a multilingual Whisper model and select Auto detect; speak "Call Mom" and verify local contact lookup finds the saved contact without typing a number.
- [ ] Deny Contacts permission during "Call Mom"; verify MyAssist explains why lookup cannot proceed and does not open an incorrect contact.
- [ ] Grant Contacts permission; test duplicate names and verify a chooser displays each matching name and number before dialer hand-off.
- [ ] Speak "Text Rahul saying I am running late"; verify the correct contact and message body are prefilled in the SMS composer, but not sent.
- [ ] Speak "मुझे पापा को फोन करो"; verify Hindi contact-name lookup resolves पापा and asks for confirmation.
- [ ] Speak "turn on flashlight"; verify the confirmation dialog appears before torch control is handed to Phone Control Center.
- [ ] Speak a command with Auto detect in both Hindi and English and verify it is transcribed and routed to the correct review step.

## Dictation and TTS (airplane mode)

- [ ] Import a compatible multilingual GGML model from local storage.
- [ ] Enable airplane mode and verify Hindi dictation.
- [ ] Enable airplane mode and verify English dictation.
- [ ] Test stop, silence, 30-second limit, low-memory/error handling and repeated sessions.
- [ ] Confirm no network fallback is attempted when model/voice is unavailable.
- [ ] Confirm selected system TTS can read Hindi and English with offline voices; verify stop-reading.

## Cursor insertion and clipboard

- [ ] In a non-sensitive editable field, create a draft and review the preview.
- [ ] Cancel once and confirm no text is inserted.
- [ ] Confirm insertion and verify text appears at the cursor in Notes, WhatsApp, Gmail, Chrome and WPS where supported.
- [ ] Confirm clipboard is replaced only after explicit insertion confirmation and explain this to the user.
- [ ] Verify password fields are never targeted and no typed text is read.
- [ ] Disable accessibility service and verify the app reports that insertion is unavailable without crashing.

## Knowledge Studio and RTI

- [ ] Import TXT, DOCX, XLSX, text PDF, scanned PDF and image files; verify unsupported/corrupt/oversized files fail safely.
- [ ] Confirm new source files are encrypted at rest and plaintext temporary extraction files are removed after processing.
- [ ] Search twice: second search in the same process should reuse cached extraction; edit/replace a source file and confirm stale cache is invalidated.
- [ ] Confirm PDF search results show the correct page and source filename.
- [ ] Import a legacy plaintext document, run Encrypt & replace, verify encrypted copy, and verify original removal occurs only after successful verification and user confirmation.
- [ ] Simulate an encryption/migration failure and verify original document remains.
- [ ] Build English and Hindi RTI drafts; verify required fields, numbered requests, source excerpts and source-page labels.
- [ ] Confirm the UI does not describe the deterministic RTI template as an LLM or legal opinion.
- [ ] Delete a document after confirmation and confirm it disappears from the list and subsequent search.

## Evidence to attach to release record

- [ ] Screenshot/video of floating bubble lifecycle.
- [ ] Hindi and English airplane-mode dictation results.
- [ ] TTS offline voice status.
- [ ] Cursor insertion and clipboard behavior.
- [ ] Knowledge search result with source/page citation.
- [ ] APK and installed-certificate SHA-256 comparison.
- [ ] Any crashes, Android permission prompts or OEM-specific restrictions.
