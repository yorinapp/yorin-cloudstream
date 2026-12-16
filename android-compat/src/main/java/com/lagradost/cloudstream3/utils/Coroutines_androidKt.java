// Yorin Server: CloudStream's library names this file facade *_androidKt in its Android build and *_jvmKt in its
// JVM build. Extensions are compiled against the Android build, so this class forwards to the JVM one.
package com.lagradost.cloudstream3.utils;

import kotlin.Unit;
import kotlin.jvm.functions.Function0;

public final class Coroutines_androidKt {
    private Coroutines_androidKt() {
    }

    public static void runOnMainThreadNative(Function0<Unit> work) {
        Coroutines_jvmKt.runOnMainThreadNative(work);
    }
}
