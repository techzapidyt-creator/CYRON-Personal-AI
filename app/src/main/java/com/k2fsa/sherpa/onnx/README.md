# Sherpa-ONNX Kotlin API (vendored)

These Kotlin bindings are copied unmodified from **k2-fsa/sherpa-onnx** v2.0.3
(`sherpa-onnx/kotlin-api`), Apache-2.0 licensed, so CYRON can call the prebuilt
JNI layer directly. They are compiled into the app; only the subset of files the
engines need is included.

Native libraries live in `app/src/main/jniLibs/arm64-v8a/`
(`libsherpa-onnx-jni.so`, `libonnxruntime.so`), taken from the official
`sherpa-onnx-v2.0.3-android.tar.bz2` release. Only arm64-v8a is bundled because
the target device (OPPO Reno 8 5G) is 64-bit.

No model binaries are vendored or bundled: models are imported by the owner at
runtime through the Model Manager.
