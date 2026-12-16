// Yorin stand-in for the Android class of the same name: fromHtml gives the text as Android shows it (line breaks for
// <br> and blocks, entities decoded), without the styling.
package android.text;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Html {
    public static final int FROM_HTML_MODE_LEGACY = 0;
    public static final int FROM_HTML_MODE_COMPACT = 63;
    public static final int TO_HTML_PARAGRAPH_LINES_CONSECUTIVE = 0;

    private static final Pattern BREAK = Pattern.compile("(?i)<br\\s*/?>");
    private static final Pattern BLOCK_END = Pattern.compile("(?i)</(p|div|h[1-6]|li|blockquote)\\s*>");
    private static final Pattern DROPPED = Pattern.compile("(?is)<(script|style)[^>]*>.*?</\\1\\s*>");
    private static final Pattern TAG = Pattern.compile("(?s)<[^>]*>");
    private static final Pattern ENTITY = Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);");

    private Html() {
    }

    public static Spanned fromHtml(String source) {
        return fromHtml(source, FROM_HTML_MODE_LEGACY);
    }

    public static Spanned fromHtml(String source, int flags) {
        String paragraph = flags == FROM_HTML_MODE_LEGACY ? "\n\n" : "\n";
        String s = DROPPED.matcher(source).replaceAll("");
        s = BREAK.matcher(s).replaceAll("\n");
        s = BLOCK_END.matcher(s).replaceAll(paragraph);
        s = TAG.matcher(s).replaceAll("");
        s = s.replaceAll("[ \\t\\x0B\\f\\r]+", " ");
        return new SpannableString(decode(s).trim());
    }

    public static Spanned fromHtml(String source, int flags, Object imageGetter, Object tagHandler) {
        return fromHtml(source, flags);
    }

    public static String escapeHtml(CharSequence text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '<': out.append("&lt;"); break;
                case '>': out.append("&gt;"); break;
                case '&': out.append("&amp;"); break;
                default:
                    if (c > 0x7E || c < ' ') out.append("&#").append((int) c).append(';');
                    else out.append(c);
            }
        }
        return out.toString();
    }

    private static String decode(String s) {
        Matcher m = ENTITY.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String e = m.group(1);
            String r;
            if (e.startsWith("#x") || e.startsWith("#X")) r = new String(Character.toChars(Integer.parseInt(e.substring(2), 16)));
            else if (e.startsWith("#")) r = new String(Character.toChars(Integer.parseInt(e.substring(1))));
            else {
                switch (e) {
                    case "amp": r = "&"; break;
                    case "lt": r = "<"; break;
                    case "gt": r = ">"; break;
                    case "quot": r = "\""; break;
                    case "apos": r = "'"; break;
                    case "nbsp": r = " "; break;
                    default: r = m.group(0);
                }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(r));
        }
        m.appendTail(out);
        return out.toString();
    }
}
