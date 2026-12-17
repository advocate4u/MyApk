#include <jni.h>
#include <string>
#include <vector>
#include "whisper.h"

extern "C" JNIEXPORT jstring JNICALL
Java_com_myapk_assistant_speech_WhisperNative_nativeTranscribe(
    JNIEnv *env, jobject, jstring modelPath, jshortArray pcm, jstring language) {
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    const char *lang = env->GetStringUTFChars(language, nullptr);
    const jsize count = env->GetArrayLength(pcm);
    std::vector<jshort> samples(static_cast<size_t>(count));
    env->GetShortArrayRegion(pcm, 0, count, samples.data());

    whisper_context_params context_params = whisper_context_default_params();
    context_params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path, context_params);
    env->ReleaseStringUTFChars(modelPath, path);
    if (!ctx) {
        env->ReleaseStringUTFChars(language, lang);
        return env->NewStringUTF("ERROR:MODEL_LOAD");
    }

    std::vector<float> audio(samples.size());
    for (size_t i = 0; i < samples.size(); ++i) audio[i] = samples[i] / 32768.0f;

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = 4;
    params.language = (std::string(lang) == "auto") ? nullptr : lang;
    params.translate = false;
    params.no_context = true;
    params.single_segment = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;

    const int result = whisper_full(ctx, params, audio.data(), static_cast<int>(audio.size()));
    std::string output;
    if (result == 0) {
        const int segments = whisper_full_n_segments(ctx);
        for (int i = 0; i < segments; ++i) {
            const char *part = whisper_full_get_segment_text(ctx, i);
            if (part) output += part;
        }
    }
    whisper_free(ctx);
    env->ReleaseStringUTFChars(language, lang);
    if (result != 0) return env->NewStringUTF("ERROR:TRANSCRIPTION");
    return env->NewStringUTF(output.c_str());
}
