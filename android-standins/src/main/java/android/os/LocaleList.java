// Yorin stand-in for the Android class of the same name: the system's locales are the JVM's default locale.
// Extension libraries read it for every request (Accept-Language), so the whole public API is here.
package android.os;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

public final class LocaleList {
    private static final LocaleList EMPTY = new LocaleList();
    private static LocaleList defaultList;

    private final Locale[] locales;

    public LocaleList(Locale... list) {
        LinkedHashSet<Locale> unique = new LinkedHashSet<>();
        for (Locale l : list) {
            if (l == null) {
                throw new NullPointerException("list[" + unique.size() + "] is null");
            }
            if (!unique.add(l)) {
                throw new IllegalArgumentException("list[" + unique.size() + "] is a repetition");
            }
        }
        this.locales = unique.toArray(new Locale[0]);
    }

    public Locale get(int index) {
        return index >= 0 && index < locales.length ? locales[index] : null;
    }

    public boolean isEmpty() {
        return locales.length == 0;
    }

    public int size() {
        return locales.length;
    }

    public int indexOf(Locale locale) {
        return Arrays.asList(locales).indexOf(locale);
    }

    public String toLanguageTags() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < locales.length; i++) {
            if (i > 0) out.append(',');
            out.append(locales[i].toLanguageTag());
        }
        return out.toString();
    }

    public Locale getFirstMatch(String[] supportedLocales) {
        for (Locale l : locales) {
            for (String s : supportedLocales) {
                if (Locale.forLanguageTag(s).getLanguage().equals(l.getLanguage())) return Locale.forLanguageTag(s);
            }
        }
        return supportedLocales.length > 0 ? Locale.forLanguageTag(supportedLocales[0]) : null;
    }

    public static LocaleList getEmptyLocaleList() {
        return EMPTY;
    }

    public static LocaleList forLanguageTags(String list) {
        if (list == null || list.isEmpty()) return EMPTY;
        List<Locale> out = new ArrayList<>();
        for (String tag : list.split(",")) {
            Locale l = Locale.forLanguageTag(tag.trim());
            if (!out.contains(l)) out.add(l);
        }
        return new LocaleList(out.toArray(new Locale[0]));
    }

    public static synchronized LocaleList getDefault() {
        return defaultList != null ? defaultList : new LocaleList(Locale.getDefault());
    }

    public static LocaleList getAdjustedDefault() {
        return getDefault();
    }

    public static synchronized void setDefault(LocaleList locales) {
        if (locales == null) throw new NullPointerException("locales is null");
        if (locales.isEmpty()) throw new IllegalArgumentException("locales is empty");
        defaultList = locales;
        Locale.setDefault(locales.get(0));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LocaleList && Arrays.equals(locales, ((LocaleList) other).locales);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(locales);
    }

    @Override
    public String toString() {
        return "[" + toLanguageTags() + "]";
    }
}
