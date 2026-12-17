package android.content;

/** بديل صغير لواجهة أندرويد حتى تعمل ملفات النواة المشتركة (Ai) على ويندوز كما هي. */
public interface SharedPreferences {
    String getString(String key, String def);
    int getInt(String key, int def);
    boolean getBoolean(String key, boolean def);
    long getLong(String key, long def);
    Editor edit();

    interface Editor {
        Editor putString(String key, String v);
        Editor putInt(String key, int v);
        Editor putBoolean(String key, boolean v);
        Editor putLong(String key, long v);
        Editor remove(String key);
        void apply();
        boolean commit();
    }
}
