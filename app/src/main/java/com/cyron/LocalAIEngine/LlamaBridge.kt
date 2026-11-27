package com.cyron.LocalAIEngine

/**
 * Thin JNI surface over the vendored llama.cpp build
 * (`libcyron_llama.so`, arm64-v8a).
 *
 * Every entry point is safe to call when the native library is missing: the
 * engine checks [available] first and reports a clear error instead of
 * crashing.
 */
object LlamaBridge {

    val available: Boolean = runCatching { System.loadLibrary("cyron_llama") }.isSuccess

    fun version(): String = runCatching { nativeVersion() }.getOrDefault("unavailable")

    external fun nativeVersion(): String

    external fun nativeLoadModel(path: String, threads: Int): Long

    external fun nativeCreateContext(model: Long, contextSize: Int, threads: Int): Long

    external fun nativeApplyChatTemplate(
        model: Long,
        roles: Array<String>,
        contents: Array<String>,
        addAssistant: Boolean,
    ): ByteArray

    external fun nativeGenerate(
        model: Long,
        context: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        seed: Int,
    ): ByteArray

    external fun nativeContextSize(context: Long): Int

    external fun nativeFreeContext(context: Long)

    external fun nativeFreeModel(model: Long)
}
