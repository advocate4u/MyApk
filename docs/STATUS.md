# MyAssist status — implementation tracker

**Earlier tested baseline:** `a89f2de2ec04de6122e97a943eb75b50c8f41197`  
**GitHub Actions run:** https://github.com/advocate4u/MyApk/actions/runs/50025108492  
**CI result:** PASS — merged-manifest network check, unit tests, debug APK build and artifact upload all completed successfully.  
**Device result:** **Not verified on device** — no physical Samsung Galaxy S21 FE test has been performed. Cursor insertion must be tested with Samsung Keyboard and third-party apps. Latest tested baseline: CI passed on `dc66c7b`; subsequent offline RTI drafting changes are under CI validation.

## UI and Knowledge Studio progress

| Capability | Status | Notes |
|---|---|---|
| Four-tab app navigation: Home, Assistant, Knowledge, Settings | Implemented in UI | `MainActivity.buildUi()` |
| Assistant writing/dictation workspace | Implemented UI; offline speech runtime partial | Uses the imported local Whisper model path; requires device testing |
| Knowledge document picker for PDF, DOCX, XLSX, TXT and images | Implemented | Android Storage Access Framework; multi-select |
| Copy selected documents into app-private encrypted storage | Implemented in code; CI validation pending | `app/src/main/java/com/myapk/assistant/knowledge/KnowledgeDocumentStore.kt` — `KnowledgeDocumentStore`; streaming AES-GCM with Android Keystore key; 100 MB per-file cap |
| Knowledge document list and delete | Implemented UI | Shows local files and allows explicit deletion |
| PDF/image OCR | Implemented in code; CI/device validation pending | Bundled on-device Latin and Devanagari models; scanned PDFs rendered page-by-page locally |
| Local passage search with page references | Implemented in code; CI validation pending | `app/src/main/java/com/myapk/assistant/knowledge/KnowledgeSearchEngine.kt` — `KnowledgeSearchEngine`; currently lexical retrieval over extracted passages |
| Embeddings, semantic RAG and AI-generated answers | Missing | No local embedding model or offline LLM is connected |
| Full AI chat and source-grounded drafting | Missing | Requires offline LLM runtime and retrieval pipeline |
| Full visual design polish, adaptive layouts and accessibility audit | Partial | Basic native views; device QA still required |

| Offline TXT / Markdown / CSV text extraction | Implemented | Local extraction with output size cap |
| Offline DOCX text extraction | Implemented | Reads `word/document.xml`; XML external entities disabled; bounded ZIP/XML parsing |
| RTI draft studio | Implemented in code; CI validation pending | `app/src/main/java/com/myapk/assistant/knowledge/RtiDraftBuilder.kt` — deterministic Hindi/English application templates, required-field/size validation, numbered information requests and up to eight local source-file/page references with bounded exact excerpts; `MainActivity.showRtiDraftDialog()` retrieves from up to eight local documents. This is retrieval-assisted templating, not an LLM or legal advice. |
| Offline XLSX text extraction | Implemented in code; CI validation pending | Reads shared/inline strings and cached values from multiple worksheets; bounded ZIP/XML parsing; no formula recalculation |
| Knowledge preview action | Implemented | Shows extracted text or an honest unsupported-format message |
| Atomic document import | Implemented | Temporary copy then rename; 100 MB cap |
| PDF/image OCR | Implemented in code; CI/device validation pending | `app/src/main/java/com/myapk/assistant/knowledge/OfflineDocumentOcr.kt` — `OfflineDocumentOcr`; uses Android `PdfRenderer` and bundled ML Kit Latin+Devanagari model |
| Local source passage retrieval | Implemented in code; CI validation pending | `app/src/main/java/com/myapk/assistant/knowledge/KnowledgeSearchEngine.kt` — `KnowledgeSearchEngine`; deterministic lexical ranking with page marker retention |
| Encrypted document import and transient decryption | Implemented in code; CI validation pending | `app/src/main/java/com/myapk/assistant/knowledge/KnowledgeDocumentStore.kt` — `KnowledgeDocumentStore`; plaintext cache is deleted after processing and stale remnants cleaned on next use |
| Automated extractor tests | Added | TXT, DOCX and XLSX fixtures; PDF path is delegated to the on-device OCR processor; CI validation pending |
| Legacy plaintext document migration | Implemented in code; CI validation pending | `KnowledgeDocumentStore.encryptLegacyCopy()` verifies the encrypted copy by decrypting and comparing SHA-256 before UI offers plaintext deletion after explicit confirmation |

## Implemented

| Capability | Status | Source file path and class |
|---|---|---|
| Android launcher icon from repository-root `MyAssistLogo.png` | Implemented | `app/src/main/AndroidManifest.xml` — `<application android:icon/android:roundIcon>`; `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` — adaptive icon; `app/src/main/res/drawable-nodpi/myassist_logo.png` — source artwork copy |
| Main app shell, editor, writing and text utilities | Implemented | `app/src/main/java/com/myapk/assistant/MainActivity.kt` — `MainActivity` |
| Floating handle and expandable quick-action panel | Implemented (prototype) | `app/src/main/java/com/myapk/assistant/EdgeHandleService.kt` — `EdgeHandleService` |
| Conditional boot restoration | Implemented | `app/src/main/java/com/myapk/assistant/BootReceiver.kt` — `BootReceiver` |
| Basic resource policy | Implemented (basic policy only) | `app/src/main/java/com/myapk/assistant/core/performance/RuntimePolicy.kt` — `RuntimePolicy` |
| Android Keystore AES-256-GCM key management | Implemented | `app/src/main/java/com/myapk/assistant/security/KeystoreAesGcm.kt` — `KeystoreAesGcm` |
| AES-GCM encrypted DataStore values | Implemented | `app/src/main/java/com/myapk/assistant/data/SecurePreferencesStore.kt` — `SecurePreferencesStore` |
| Encrypted settings and one-time legacy migration | Implemented | `app/src/main/java/com/myapk/assistant/core/config/AssistantSettings.kt` — `AssistantSettings.load()`, `AssistantSettings.save()` |
| SQLCipher database opening with Keystore-wrapped random key | Implemented | `app/src/main/java/com/myapk/assistant/data/EncryptedDatabase.kt` — `EncryptedDatabase` |
| SQLCipher-backed audit persistence | Implemented | `app/src/main/java/com/myapk/assistant/security/AuditLog.kt` — `SqlCipherAuditLogPersistence` |
| Persistent audit-log construction and app-session event | Implemented | `app/src/main/java/com/myapk/assistant/security/SecurityStore.kt` — `SecurityStore`; `app/src/main/java/com/myapk/assistant/MainActivity.kt` — `MainActivity.onCreate()` |
| Risk-level decision policy | Implemented (policy primitive) | `app/src/main/java/com/myapk/assistant/security/ActionRisk.kt` — `ConfirmationEngine` |
| Hash-chained audit integrity verification | Implemented | `app/src/main/java/com/myapk/assistant/security/AuditLog.kt` — `AuditLog`, `AuditLogVerifier` |
| Document/model-origin action blocking rule | Implemented (policy primitive) | `app/src/main/java/com/myapk/assistant/security/PromptInjectionFirewall.kt` — `PromptInjectionFirewall` |
| Key invalidation recovery decision policy | Implemented (policy primitive) | `app/src/main/java/com/myapk/assistant/security/KeyInvalidationRecovery.kt` — `KeyInvalidationRecovery` |
| Offline-only manifest CI guard | Implemented | `.github/workflows/android.yml` — `build` job; `scripts/check_no_internet_permission.py` |

## Partial

| Capability | Status | Source file path and class |
|---|---|---|
| Settings API performance | Partial | `app/src/main/java/com/myapk/assistant/core/config/AssistantSettings.kt` — synchronous compatibility facade uses `runBlocking(Dispatchers.IO)`; migrate callers to suspend/Flow APIs to avoid blocking lifecycle/UI paths |
| Encrypted settings recovery UX | Partial | `app/src/main/java/com/myapk/assistant/data/SecurePreferencesStore.kt` — `SecureStoreRecoveryRequiredException` preserves ciphertext, but a user-facing recovery/reset flow is not yet implemented |
| SQLCipher lifecycle | Partial | `app/src/main/java/com/myapk/assistant/data/EncryptedDatabase.kt` — `EncryptedDatabase` opens the encrypted DB; schema versioning, migrations, corruption handling and key rotation remain |
| Audit error handling | Partial | `app/src/main/java/com/myapk/assistant/MainActivity.kt` — `MainActivity.onCreate()` records a session event on a background thread and logs initialization failure; a user-visible audit health state and broader action-event integration remain |
| Confirmation enforcement | Partial | `app/src/main/java/com/myapk/assistant/security/ActionDispatcher.kt` — policy gate is implemented and exposed by `SecurityStore`; it still needs wiring to a future automation intent pipeline and real external actions |
| Prompt-injection enforcement | Partial | `app/src/main/java/com/myapk/assistant/security/PromptInjectionFirewall.kt` and `ActionDispatcher.kt` — dispatcher blocks DOCUMENT and MODEL_OUTPUT origins; future document/LLM/action pipelines must use this dispatcher before execution |
| Speech | Partial / deliberately blocked | `app/src/main/java/com/myapk/assistant/MainActivity.kt` — `MainActivity.startDictation()` warns and blocks Android `SpeechRecognizer`; it is not treated as offline |
| Thermal and memory governor | Partial | `app/src/main/java/com/myapk/assistant/core/performance/RuntimePolicy.kt` — basic power/low-RAM policy exists; thermal callbacks, memory pressure handling and model unload logic remain |

## Missing

| Capability | Status | Source file path / class evidence |
|---|---|---|
| Offline LLM runtime and model manager | Missing | No implementation under `app/src/main/java/com/myapk/assistant/core-ai/` |
| whisper.cpp offline speech recognition | Missing (Phase 2) | No implementation under `app/src/main/java/com/myapk/assistant/core-speech/` |
| Verified local Hindi/English speech packs | Missing | No local speech model/pack manager under `app/src/main/java/com/myapk/assistant/core-speech/` |
| Knowledge Studio OCR | Implemented in code; CI/device validation pending | `app/src/main/java/com/myapk/assistant/knowledge/OfflineDocumentOcr.kt` — `OfflineDocumentOcr` |
| Embeddings, semantic retrieval and offline answer generation | Missing | Current search is lexical and returns source passages only; no model-generated answers |
| Custom keyboard / IME insertion | Missing | No `InputMethodService` class or IME service registration in `app/src/main/AndroidManifest.xml` |
| Accessibility-based cross-app insertion | Missing | No accessibility service class or service registration in `app/src/main/AndroidManifest.xml` |
| Full automation intent pipeline | Missing | Security policy dispatcher exists at `app/src/main/java/com/myapk/assistant/security/ActionDispatcher.kt`; no natural-language intent planner or app-action adapters are connected yet |
| Quick Settings tile and Samsung side-key integration | Missing | No `TileService` or side-key integration class in `app/src/main/AndroidManifest.xml` |
| Encrypted backup/restore and complete deletion workflow | Missing | No backup/restore implementation under `app/src/main/java/com/myapk/assistant/` |
| Physical device verification | Missing | No S21 FE device test report exists |

## Tested

| Test/check | Result | Source file path and class |
|---|---|---|
| Confirmation engine risk levels | PASS in CI | `app/src/test/java/com/myapk/assistant/security/ConfirmationEngineTest.kt` — `ConfirmationEngineTest` |
| Audit log hash-chain integrity and tamper detection | PASS in CI | `app/src/test/java/com/myapk/assistant/security/AuditLogTest.kt` — `AuditLogTest` |
| Key invalidation recovery decision | PASS in CI | `app/src/test/java/com/myapk/assistant/security/KeyInvalidationRecoveryTest.kt` — `KeyInvalidationRecoveryTest` |
| Document/model-origin prompt-injection rule | PASS in CI | `app/src/test/java/com/myapk/assistant/security/PromptInjectionFirewallTest.kt` — `PromptInjectionFirewallTest` |
| Merged-manifest INTERNET permission check | PASS in CI — no INTERNET permission found | `.github/workflows/android.yml` — `build` job; `scripts/check_no_internet_permission.py` |
| Debug APK build | PASS in CI | `.github/workflows/android.yml` — `build` job |
| Debug APK artifact upload | PASS in CI | Workflow artifact `MyAssistant-debug`, artifact ID `17100244027` |
| Samsung Galaxy S21 FE runtime, overlay, thermal and battery tests | **Not verified on device** | No physical-device test performed |

## Offline and privacy guarantees

- The app manifest and merged dependency manifest were checked in CI; the merged manifest contains no `android.permission.INTERNET`.
- The app blocks Android `SpeechRecognizer` because the system speech provider cannot be assumed offline. Offline `whisper.cpp` is Phase 2 work.
- Durable assistant settings are AES-GCM encrypted before being written to DataStore. The AES key is Android Keystore-backed.
- Newly imported Knowledge Studio files are encrypted at rest with streaming AES-256-GCM using a separate Android Keystore key; plaintext is created only in a private temporary cache during local extraction and deleted afterward. Older pre-encryption imports are labeled as legacy plaintext; the user can explicitly request a verified encryption migration, and the original is removed only after successful verification.
- The SQLCipher database key is randomly generated and wrapped by an Android Keystore AES-GCM key.
- If a Keystore key becomes unavailable, encrypted settings/database key ciphertext is preserved and the app must require explicit recovery/reset. It must not silently replace the key and pretend old data is recoverable.
- No cloud AI or network speech fallback is implemented.

## Remaining Phase 1 hardening

1. Replace the synchronous settings compatibility facade with suspend/Flow-based DataStore access.
2. Add a user-facing key invalidation and encrypted-data recovery/reset screen.
3. Add SQLCipher schema versioning, migrations, corruption handling and key rotation.
4. Connect the existing `ActionDispatcher` policy gate to every future automation adapter before enabling autonomous actions.
5. Add instrumented tests for real Android Keystore invalidation and SQLCipher persistence on-device.
6. Verify runtime behaviour, overlay permissions, battery use, thermal response and data migration on the actual Samsung Galaxy S21 FE.

**Phase boundary:** Phase 0 and Phase 1 foundations are committed. Phase 2 speech work is in progress; refer to the speech sections above and the current Actions run for validation.


## Keyboard-aware floating assistant — implementation in progress

| Capability | Status | Source file path and class |
|---|---|---|
| Separate movable floating A button | Existing prototype | `app/src/main/java/com/myapk/assistant/EdgeHandleService.kt` — `EdgeHandleService` |
| Detect Android input-method window | Implemented using input-method window metadata only; no focused-view events; CI/device verification pending | `app/src/main/java/com/myapk/assistant/KeyboardVisibilityService.kt` — `KeyboardVisibilityService` |
| Show floating button when keyboard opens | Implemented; CI/device verification pending | `app/src/main/java/com/myapk/assistant/EdgeHandleService.kt` — `showHandle()`, keyboard visibility receiver |
| Hide floating button and close panel when keyboard closes | Implemented; CI/device verification pending | `app/src/main/java/com/myapk/assistant/EdgeHandleService.kt` — `removeHandle()`, keyboard visibility receiver |
| Expand panel only after explicit tap | Existing behaviour retained; never auto-expands | `app/src/main/java/com/myapk/assistant/EdgeHandleService.kt` — `togglePanel()` |
| Preview and confirm insertion into the previous app's focused field | Implemented in code; CI/device validation pending | `app/src/main/java/com/myapk/assistant/MainActivity.kt` — `previewAndInsertAtCursor()`; `app/src/main/java/com/myapk/assistant/KeyboardVisibilityService.kt` — `insertTextAtFocusedField()`; uses clipboard `ACTION_PASTE`, checks editable/password/enabled/visible flags, records the user-confirmed sensitive insertion through `SecurityStore`/`ActionDispatcher`, and never reads field text |
| Accessibility opt-in and disclosure | Implemented; CI/device verification pending | `app/src/main/AndroidManifest.xml`; `app/src/main/res/xml/myassist_accessibility_service.xml`; `app/src/main/res/values/strings.xml`; `MainActivity.promptForKeyboardDetection()` |

**Privacy boundary:** the accessibility service checks the Android input-method window type and broadcasts only a boolean visibility state. On a separate, explicit insertion request only, it checks editable/password metadata and performs `ACTION_PASTE`; it does not read typed content or field values. This insertion path temporarily replaces the system clipboard with the approved draft; the user is informed before confirming. Physical testing with Samsung Keyboard and third-party keyboards on the Galaxy S21 FE remains required.

## Latest feature increment — Hindi / Hinglish phone-control intent (2026-12-18)

- Expanded the deterministic offline command vocabulary for common spoken variants such as "wifi chalu karo", "mobile data off", "bluetooth connect karo", "डेटा बंद करो", "इंटरनेट चालू करो", and "हवाई जहाज मोड बंद करो".
- Added an action-intent gate so explanatory or conversational mentions such as "please explain what Bluetooth is" and "I am worried about my mobile data bill" are not routed to the phone-control screen merely because they contain a device keyword.
- All parsed phone-control requests still open the MyAssist Phone Control Center for review; this parser does not claim to toggle restricted Android settings directly.
- Added unit tests for the new Hindi/Hinglish phrases and non-command examples.
- **Validation:** implementation and tests are committed; GitHub Actions validation is pending. No S21 FE device acceptance is claimed.


## Latest phone-control follow-up — lights and audio accessories (2026-12-18)

- Added English and Hindi/Hinglish routing terms for headphones, earphones, earbuds, headsets, car audio and smartwatches to the offline phone-control command vocabulary.
- Fixed a concrete routing mismatch: spoken "turn on light", "लाइट चालू करो" and related light phrases now reach the flashlight handler instead of opening the dashboard and then falling through as unsupported.
- Bluetooth/audio accessory requests hand off to Android's Bluetooth/device interface. MyAssist does not silently pair or connect devices; Android owns pairing prompts and connection permissions.
- Added parser test cases for "connect headphones" and "हेडफोन कनेक्ट करो".
- **Validation:** changes committed; latest CI run is queued/pending. The preceding run's lint and unit tests passed and debug APK compilation completed, but APK verification/artifact upload had not yet completed at the last check. No physical S21 FE testing is claimed.

 
## UI implementation increment — reference dashboard and assistant surfaces (2026-12-18)

- Updated the Assistant tab with a branded offline assistant welcome panel and direct Speak, Type, Draft and Read actions. Existing writing editor, command review, Whisper model import, installed TTS and cursor insertion paths remain the actual handlers; this does not claim arbitrary local-LLM chat.
- Updated Knowledge Studio with a dedicated hero header, clearer document library grouping, file-type labels and an Ask from files action wired to the existing on-device retrieval flow. Search results remain retrieved source passages, not generated legal advice.
- Reworked the floating overlay quick actions into a compact 2×3 Voice / Type / Draft / Search / Remind / Settings grid, retaining clipboard, secretary, Knowledge Studio and phone-control access. The bubble remains opt-in and appears under the existing keyboard-visibility policy; it is not an always-visible system-wide overlay.
- **Validation:** source changes committed; CI and physical-device acceptance are pending. Screenshot is a visual reference, not evidence of device behavior. Weather display, recent activity feed, true conversational local LLM and an interactive floating text prompt are not claimed as implemented.

- Added Settings cards for installed system TTS status, offline Whisper model readiness/import, and the app's no-Internet/local-processing privacy boundary. These link to existing Android TTS settings and local model import rather than pretending to bundle voices or a speech model.
