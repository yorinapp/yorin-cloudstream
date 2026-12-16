// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// Same flags and output as Android's android.util.Base64, over java.util.Base64.
package android.util;

import java.nio.charset.StandardCharsets;

public final class Base64 {
    public static final int DEFAULT = 0;
    public static final int NO_PADDING = 1;
    public static final int NO_WRAP = 2;
    public static final int CRLF = 4;
    public static final int URL_SAFE = 8;
    public static final int NO_CLOSE = 16;

    private Base64() {
    }

    public static byte[] decode(String str, int flags) {
        return decode(str.getBytes(StandardCharsets.US_ASCII), flags);
    }

    public static byte[] decode(byte[] input, int flags) {
        return decode(input, 0, input.length, flags);
    }

    /** Lenient like Android's: whitespace is skipped, padding is optional, both alphabets are read. */
    public static byte[] decode(byte[] input, int offset, int len, int flags) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = offset; i < offset + len; i++) {
            char c = (char) (input[i] & 0xff);
            if (c == '-') c = '+';
            else if (c == '_') c = '/';
            if (c == '=' || Character.isWhitespace(c)) continue;
            sb.append(c);
        }
        int rem = sb.length() % 4;
        if (rem == 2) sb.append("==");
        else if (rem == 3) sb.append('=');
        try {
            return java.util.Base64.getDecoder().decode(sb.toString());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("bad base-64", e);
        }
    }

    public static String encodeToString(byte[] input, int flags) {
        return new String(encode(input, flags), StandardCharsets.US_ASCII);
    }

    public static String encodeToString(byte[] input, int offset, int len, int flags) {
        return new String(encode(input, offset, len, flags), StandardCharsets.US_ASCII);
    }

    public static byte[] encode(byte[] input, int flags) {
        return encode(input, 0, input.length, flags);
    }

    public static byte[] encode(byte[] input, int offset, int len, int flags) {
        byte[] slice = java.util.Arrays.copyOfRange(input, offset, offset + len);
        java.util.Base64.Encoder encoder = (flags & URL_SAFE) != 0 ? java.util.Base64.getUrlEncoder() : java.util.Base64.getEncoder();
        if ((flags & NO_PADDING) != 0) encoder = encoder.withoutPadding();
        String out = encoder.encodeToString(slice);
        if ((flags & NO_WRAP) == 0 && !out.isEmpty()) {
            String newline = (flags & CRLF) != 0 ? "\r\n" : "\n";
            StringBuilder wrapped = new StringBuilder();
            for (int i = 0; i < out.length(); i += 76) {
                wrapped.append(out, i, Math.min(out.length(), i + 76)).append(newline);
            }
            out = wrapped.toString();
        }
        return out.getBytes(StandardCharsets.US_ASCII);
    }
}
