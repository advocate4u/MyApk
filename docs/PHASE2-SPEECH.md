# MyAssist Phase 2 — Offline speech

## Current implementation

- Pinned native engine: whisper.cpp v1.7.6 (Git commit `a8d002cfd879315632a579e73f0148d06959de36`), compiled for Android `arm64-v8a`.
- Runtime inference is local CPU inference through JNI. No HTTP client, remote speech endpoint, or Android `SpeechRecognizer` fallback is used.
- Microphone capture: Android `AudioRecord`, 16 kHz, mono, PCM16; 30-second maximum per recording.
- Lightweight energy-based voice activity trimming removes quiet leading/trailing frames. It is not a neural VAD and does not yet segment long continuous conversations.
- Model import is user initiated through Android's document picker. The app copies the selected model into private app storage, checks GGML magic and minimum size, computes SHA-256, and verifies the hash before use.
- Model selection is intentionally manual. The APK does not bundle a 75–500 MB model and does not download models. This preserves the app's no-INTERNET permission requirement.
- Current language selection uses Hindi or English chosen in the app. The language routing helper also supports an auto-detect mode for later UI integration.

## Importing a model

1. On a separate trusted source/device, obtain a multilingual whisper.cpp GGML model. Do not use an English-only `.en` model for Hindi.
2. Copy the model file to the Android phone using USB, local file transfer, or another method you trust.
3. In MyAssist, tap **Import offline speech model** and select the model file.
4. Start Dictate and grant microphone permission when Android asks.

For initial S21 FE testing, start with `ggml-tiny.bin` (multilingual). The multilingual `ggml-base.bin` may improve accuracy but needs more memory and processing time. These are model-size suggestions, not measured MyAssist benchmarks. Do not import a model if the phone is low on free storage.

## Privacy

- No app network permission is requested. CI checks the merged manifest, including dependency contributions.
- Audio is captured while the user actively starts dictation. The PCM buffer is passed to local JNI inference and is not written to a recording file.
- The imported model is stored in app-private internal storage. It is not automatically backed up to a cloud service.
- No audio history is saved by this speech feature.
- Android's installed TTS remains separate from speech recognition; TTS output may depend on the phone's installed voice package.

## Known limitations before Phase 2 can be called complete

- Model loading currently occurs for each transcription; persistent context reuse and explicit unload/idle timeout are not implemented yet.
- The current recorder uses a basic RMS energy gate, not a full VAD implementation.
- No streaming partial transcripts, punctuation editor, word-level timestamps, or speaker diarization.
- Model integrity currently verifies local import hash metadata, but does not authenticate a publisher signature. Only import models from a trusted source.
- Model selection is manual Hindi/English; automatic language detection is not yet exposed in the UI.
- Cancellation and lifecycle handling need physical-device testing.
- Native CI build must pass before a native runtime can be called build-verified.
- Performance, thermal behaviour, RAM, battery, Hindi/English accuracy, and microphone behaviour are **not verified on a Samsung Galaxy S21 FE**.

## Source map

| Feature | Source |
|---|---|
| Native whisper.cpp build | `app/src/main/cpp/CMakeLists.txt` |
| JNI inference bridge | `app/src/main/cpp/whisper_jni.cpp` |
| JNI Kotlin interface | `app/src/main/java/com/myapk/assistant/speech/WhisperNative.kt` |
| Model import, SHA-256 and validation | `app/src/main/java/com/myapk/assistant/speech/SpeechModelStore.kt` |
| Microphone capture and energy trimming | `app/src/main/java/com/myapk/assistant/speech/OfflineAudioRecorder.kt` |
| Language routing | `app/src/main/java/com/myapk/assistant/speech/SpeechLanguage.kt` |
| Dictation UI and insertion into editor | `app/src/main/java/com/myapk/assistant/MainActivity.kt` |
| Language routing tests | `app/src/test/java/com/myapk/assistant/speech/SpeechLanguageTest.kt` |
