package io.github.internetbugs.localainotif;

/**
 * Minimal JNI bridge matching the prebuilt liblocalai_llm.so symbol names.
 * The native MNN-LLM engine is loaded once and reused by MnnLocalModel.
 */
public final class LlmEngine {
    private static volatile boolean sBaseLoaded;
    private static volatile boolean sHtpOpsLoaded;
    private static volatile boolean sHtpOpsFailed;

    private LlmEngine() {}

    public static synchronized boolean ensureBaseLoaded() {
        if (sBaseLoaded) return true;
        try {
            System.loadLibrary("MNN");
            System.loadLibrary("localai_llm");
            sBaseLoaded = true;
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static synchronized boolean ensureHtpOpsLoaded() {
        if (sHtpOpsLoaded) return true;
        if (sHtpOpsFailed) return false;
        if (!ensureBaseLoaded()) return false;
        try {
            System.loadLibrary("MNN_htpops");
            sHtpOpsLoaded = true;
            return true;
        } catch (Throwable ignored) {
            sHtpOpsFailed = true;
            return false;
        }
    }

    public static native int nativeHexagonArch();

    public static native long nativeCreate(
            byte[] configPath,
            byte[] backend,
            byte[] options,
            boolean npuBody
    );

    public static native byte[] nativeGenerate(
            long ptr,
            byte[] systemPrompt,
            byte[] userPrompt,
            int maxNewTokens,
            int expectedJsonItems
    );

    public static native void nativeDestroy(long ptr);
}
