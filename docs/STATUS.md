# MyAssist status — Phase 0 and Phase 1

Baseline audited: c803cad864e754b403575e4357fa5b3a73d1e253. CI outcomes are not stated until this implementation commit's workflow completes.

## Implemented
| Capability | Status | Source path and class |
|---|---|---|
| Main editor and app shell | Implemented | app/src/main/java/com/myapk/assistant/MainActivity.kt — MainActivity |
| Floating handle and panel | Implemented (prototype) | app/src/main/java/com/myapk/assistant/EdgeHandleService.kt — EdgeHandleService |
| Boot restoration | Implemented (prototype) | app/src/main/java/com/myapk/assistant/BootReceiver.kt — BootReceiver |
| Basic resource policy | Implemented (basic) | app/src/main/java/com/myapk/assistant/core/performance/RuntimePolicy.kt — RuntimePolicy |
| Keystore AES-GCM primitive | Implemented | app/src/main/java/com/myapk/assistant/security/KeystoreAesGcm.kt — KeystoreAesGcm |
| AES-GCM encrypted DataStore wrapper | Implemented | app/src/main/java/com/myapk/assistant/data/SecurePreferencesStore.kt — SecurePreferencesStore |
| SQLCipher database opener | Implemented | app/src/main/java/com/myapk/assistant/data/EncryptedDatabase.kt — EncryptedDatabase |
| Risk decision policy | Implemented | app/src/main/java/com/myapk/assistant/security/ActionRisk.kt — ConfirmationEngine |
| Hash-chain audit log | Implemented (in-memory) | app/src/main/java/com/myapk/assistant/security/AuditLog.kt — AuditLog |
| Document-origin action firewall | Implemented (policy primitive) | app/src/main/java/com/myapk/assistant/security/PromptInjectionFirewall.kt — PromptInjectionFirewall |
| Key invalidation decision policy | Implemented | app/src/main/java/com/myapk/assistant/security/KeyInvalidationRecovery.kt — KeyInvalidationRecovery |

## Partial
| Capability | Status | Source path and class |
|---|---|---|
| Existing app preferences | Partial | app/src/main/java/com/myapk/assistant/core/config/AssistantSettings.kt — AssistantSettings still uses legacy SharedPreferences; migration pending |
| Speech | Partial / blocked | app/src/main/java/com/myapk/assistant/MainActivity.kt — MainActivity.startDictation() warns and blocks Android SpeechRecognizer pending offline engine |
| SQLCipher lifecycle | Partial | app/src/main/java/com/myapk/assistant/data/EncryptedDatabase.kt — EncryptedDatabase opens DB; schema/migrations/recovery need hardening |
| Audit durability | Partial | app/src/main/java/com/myapk/assistant/security/AuditLog.kt — AuditLog is in-memory, not yet persisted to SQLCipher |
| Thermal/RAM governor | Partial | app/src/main/java/com/myapk/assistant/core/performance/RuntimePolicy.kt — RuntimePolicy lacks thermal callbacks and model unloading |

## Missing
| Capability | Status | Source path and class |
|---|---|---|
| Local LLM/model manager | Missing | No class under app/src/main/java/com/myapk/assistant/core-ai/ |
| whisper.cpp offline STT | Missing | No class under app/src/main/java/com/myapk/assistant/core-speech/ |
| Knowledge Studio/OCR/RAG | Missing | No class under app/src/main/java/com/myapk/assistant/knowledge/ |
| IME/accessibility insertion | Missing | No InputMethodService or accessibility service class registered in app/src/main/AndroidManifest.xml |
| Action dispatcher wired to confirmation | Missing | ConfirmationEngine in security/ActionRisk.kt is not wired to automation dispatcher |
| Full encrypted preference migration | Missing | AssistantSettings in core/config/AssistantSettings.kt still uses SharedPreferences |
| Durable SQLCipher audit storage | Missing | AuditLog in security/AuditLog.kt is not connected to EncryptedDatabase |
| Physical device verification | Missing | No S21 FE test report exists |

## Tested
| Test/check | Status | Source path and class |
|---|---|---|
| Risk-level unit tests | Added; CI pending | app/src/test/java/com/myapk/assistant/security/ConfirmationEngineTest.kt — ConfirmationEngineTest |
| Audit integrity tests | Added; CI pending | app/src/test/java/com/myapk/assistant/security/AuditLogTest.kt — AuditLogTest |
| Key invalidation recovery tests | Added; CI pending | app/src/test/java/com/myapk/assistant/security/KeyInvalidationRecoveryTest.kt — KeyInvalidationRecoveryTest |
| Document prompt-injection tests | Added; CI pending | app/src/test/java/com/myapk/assistant/security/PromptInjectionFirewallTest.kt — PromptInjectionFirewallTest |
| Merged manifest network permission check | Added; CI pending | .github/workflows/android.yml — build job; scripts/check_no_internet_permission.py |
| APK build | CI pending | .github/workflows/android.yml — build job |
| Samsung Galaxy S21 FE | Not verified on device | No device test performed |

## Offline policy
MainActivity blocks Android SpeechRecognizer because the system provider cannot be assumed offline. whisper.cpp integration is Phase 2. CI inspects the merged manifest and fails on INTERNET or ACCESS_NETWORK_STATE permissions, including dependency manifest merges.

## Limitations
- SecurePreferencesStore is a new encrypted DataStore foundation; existing AssistantSettings is not yet migrated.
- EncryptedDatabase is a SQLCipher opening foundation; schema, migrations and robust key lifecycle need hardening.
- AuditLog is hash-chained but in-memory; persistence is pending.
- Invalidated Keystore keys cannot decrypt old ciphertext; the app must require explicit reset/recovery rather than silently recreating data.
- Not verified on device: no physical Samsung Galaxy S21 FE test has been performed.
- Phase 2 has not started.