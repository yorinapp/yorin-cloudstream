// Yorin Server: CloudStream's library names this file facade *_androidKt in its Android build and *_jvmKt in its
// JVM build. Extensions are compiled against the Android build, so this class forwards to the JVM one.
package com.lagradost.cloudstream3.utils;

public final class SubtitleHelperPlatform_androidKt {
    private SubtitleHelperPlatform_androidKt() {
    }

    public static String getCurrentLocale() {
        return SubtitleHelperPlatform_jvmKt.getCurrentLocale();
    }

    public static String localizedLanguageName(String code, String locale) {
        return SubtitleHelperPlatform_jvmKt.localizedLanguageName(code, locale);
    }
}
