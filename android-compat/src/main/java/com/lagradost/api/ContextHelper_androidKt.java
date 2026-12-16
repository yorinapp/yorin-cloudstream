// Yorin Server: CloudStream's library names this file facade *_androidKt in its Android build and *_jvmKt in its
// JVM build. Extensions are compiled against the Android build, so this class forwards to the JVM one.
package com.lagradost.api;

public final class ContextHelper_androidKt {
    private ContextHelper_androidKt() {
    }

    public static Object getContext() {
        return ContextHelper_jvmKt.getContext();
    }

    public static void setContext(Object context) {
        ContextHelper_jvmKt.setContext(context);
    }
}
