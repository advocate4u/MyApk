# MyAssist engineering baseline

## Product constraints
- Standalone and cross-app modes share the same local core.
- Offline and local-only by default; no mandatory network dependency.
- Sensitive actions require an explicit confirmation.
- Floating controls are opt-in and disabled by default.

## Architecture
- `core/config`: versioned, device-local user preferences.
- `core/performance`: centralized resource policy for low-RAM, power-save and responsive modes.
- `feature/home`: standalone dashboard and navigation.
- `feature/floating`: overlay handle and expandable panel.
- `feature/voice`: speech input and installed Android TTS integration.
- `feature/knowledge`: document import, OCR and local retrieval.
- `data/local`: encrypted/local persistence adapters (to be added before storing sensitive records).

Feature packages should depend on core interfaces, not on each other. Avoid introducing a dependency solely for convenience.

## Performance rules
1. Do not run an always-on polling loop.
2. Do not initialize speech recognition, TTS or an AI model until the user invokes that feature.
3. Do not load an LLM at app startup; load on demand and release after the configured idle timeout.
4. Keep document processing sequential on low-RAM or power-save devices.
5. Use WorkManager only for deferrable work; do not use it for continuous listening.
6. Keep overlay views static while idle; no waveform animation unless actively recording.
7. Persist settings asynchronously and avoid frequent disk writes.
8. Respect Android battery saver and low-RAM signals.
9. Measure cold start, memory, CPU, thermal state and battery on the target Galaxy S21 FE before enabling expensive defaults.

## Initial defaults
- Performance mode: Balanced
- Floating assistant: Off until explicitly enabled
- Wake phrase: Off (Android background microphone restrictions apply)
- Decorative animations: Off
- Background inference: Never
- Concurrent document jobs: 1 on low-RAM / power-save devices, otherwise at most 2

## Important limitation
These policies reduce unnecessary work but cannot guarantee zero battery use, zero heat, or a fixed memory footprint. Local AI model size, speech provider behavior, document size, device temperature and Android/OEM policies all affect resource use.
