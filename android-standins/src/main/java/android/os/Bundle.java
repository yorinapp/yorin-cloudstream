// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.os;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class Bundle {
    private final Map<String, Object> values = new HashMap<>();

    public Bundle() {
    }

    public boolean containsKey(String key) { return values.containsKey(key); }
    public Object get(String key) { return values.get(key); }
    public Set<String> keySet() { return values.keySet(); }
    public boolean isEmpty() { return values.isEmpty(); }
    public void remove(String key) { values.remove(key); }
    public void putString(String key, String value) { values.put(key, value); }
    public String getString(String key) { Object v = values.get(key); return v instanceof String ? (String) v : null; }
    public String getString(String key, String defaultValue) { String v = getString(key); return v != null ? v : defaultValue; }
    public void putInt(String key, int value) { values.put(key, value); }
    public int getInt(String key) { return getInt(key, 0); }
    public int getInt(String key, int defaultValue) { Object v = values.get(key); return v instanceof Integer ? (Integer) v : defaultValue; }
    public void putLong(String key, long value) { values.put(key, value); }
    public long getLong(String key) { return getLong(key, 0L); }
    public long getLong(String key, long defaultValue) { Object v = values.get(key); return v instanceof Long ? (Long) v : defaultValue; }
    public void putBoolean(String key, boolean value) { values.put(key, value); }
    public boolean getBoolean(String key) { return getBoolean(key, false); }
    public boolean getBoolean(String key, boolean defaultValue) { Object v = values.get(key); return v instanceof Boolean ? (Boolean) v : defaultValue; }
}
