// Yorin stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// A java.net.URI underneath; the parts Android's Uri offers for reading.
package android.net;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class Uri {
    public static final Uri EMPTY = new Uri("");

    private final String text;
    private URI uri;

    private Uri(String text) {
        this.text = text;
    }

    public static Uri parse(String uriString) {
        return new Uri(uriString);
    }

    private URI uri() {
        if (uri == null) {
            try {
                uri = new URI(text);
            } catch (Exception e) {
                uri = URI.create("");
            }
        }
        return uri;
    }

    public String getScheme() { return uri().getScheme(); }
    public String getHost() { return uri().getHost(); }
    public int getPort() { return uri().getPort(); }
    public String getAuthority() { return uri().getAuthority(); }
    public String getPath() { return uri().getPath(); }
    public String getEncodedPath() { return uri().getRawPath(); }
    public String getQuery() { return uri().getQuery(); }
    public String getEncodedQuery() { return uri().getRawQuery(); }
    public String getFragment() { return uri().getFragment(); }

    public List<String> getPathSegments() {
        String path = getPath();
        if (path == null || path.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String s : path.split("/")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    public String getLastPathSegment() {
        List<String> segments = getPathSegments();
        return segments.isEmpty() ? null : segments.get(segments.size() - 1);
    }

    public String getQueryParameter(String key) {
        List<String> values = getQueryParameters(key);
        return values.isEmpty() ? null : values.get(0);
    }

    public List<String> getQueryParameters(String key) {
        List<String> out = new ArrayList<>();
        String query = getEncodedQuery();
        if (query == null) return out;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String name = decodeQuery(eq < 0 ? pair : pair.substring(0, eq));
            if (name.equals(key)) out.add(eq < 0 ? "" : decodeQuery(pair.substring(eq + 1)));
        }
        return out;
    }

    public Set<String> getQueryParameterNames() {
        Set<String> out = new LinkedHashSet<>();
        String query = getEncodedQuery();
        if (query == null) return out;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            out.add(decodeQuery(eq < 0 ? pair : pair.substring(0, eq)));
        }
        return out;
    }

    /** A query's parts: '+' is a space there, as Android's getQueryParameter reads it. */
    private static String decodeQuery(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    /** '%'-escapes decoded; '+' stays '+'. */
    public static String decode(String s) {
        if (s == null) return null;
        return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    /** {@code file:///path}, as on Android. */
    public static Uri fromFile(java.io.File file) {
        try {
            return new Uri("file://" + new URI(null, null, file.getAbsolutePath(), null).getRawPath());
        } catch (java.net.URISyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public Builder buildUpon() {
        Builder b = new Builder();
        URI u = uri();
        b.scheme = u.getScheme();
        b.authority = u.getRawAuthority();
        b.path = new StringBuilder(u.getRawPath() == null ? "" : u.getRawPath());
        b.query = u.getRawQuery() == null ? null : new StringBuilder(u.getRawQuery());
        b.fragment = u.getRawFragment();
        return b;
    }

    public static final class Builder {
        private String scheme;
        private String authority;
        private StringBuilder path = new StringBuilder();
        private StringBuilder query;
        private String fragment;

        public Builder() {
        }

        public Builder scheme(String scheme) { this.scheme = scheme; return this; }
        public Builder authority(String authority) { this.authority = encode(authority).replace("%3A", ":").replace("%40", "@"); return this; }
        public Builder encodedAuthority(String authority) { this.authority = authority; return this; }
        public Builder path(String path) { this.path = new StringBuilder(encode(path).replace("%2F", "/")); return this; }
        public Builder encodedPath(String path) { this.path = new StringBuilder(path); return this; }
        public Builder fragment(String fragment) { this.fragment = encode(fragment); return this; }
        public Builder encodedFragment(String fragment) { this.fragment = fragment; return this; }
        public Builder query(String query) { this.query = query == null ? null : new StringBuilder(encode(query).replace("%3D", "=").replace("%26", "&")); return this; }
        public Builder encodedQuery(String query) { this.query = query == null ? null : new StringBuilder(query); return this; }
        public Builder clearQuery() { this.query = null; return this; }

        public Builder appendPath(String segment) {
            return appendEncodedPath(encode(segment));
        }

        public Builder appendEncodedPath(String segment) {
            if (path.length() == 0 || path.charAt(path.length() - 1) != '/') path.append('/');
            path.append(segment.startsWith("/") ? segment.substring(1) : segment);
            return this;
        }

        public Builder appendQueryParameter(String key, String value) {
            if (query == null) query = new StringBuilder(); else query.append('&');
            query.append(encode(key)).append('=').append(value == null ? "" : encode(value));
            return this;
        }

        public Uri build() {
            StringBuilder out = new StringBuilder();
            if (scheme != null) out.append(scheme).append(':');
            if (authority != null) out.append("//").append(authority);
            out.append(path);
            if (query != null) out.append('?').append(query);
            if (fragment != null) out.append('#').append(fragment);
            return new Uri(out.toString());
        }

        @Override
        public String toString() {
            return build().toString();
        }
    }

    public static String encode(String s) {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static String decodeString(String s) {
        return decodeQuery(s);
    }

    @Override
    public String toString() {
        return text;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Uri && ((Uri) o).text.equals(text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }
}
