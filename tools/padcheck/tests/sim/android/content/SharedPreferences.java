package android.content;

public interface SharedPreferences {
    int getInt(String name, int fallback);
    Editor edit();
    boolean contains(String name);
    interface Editor {
        Editor putInt(String name, int value);
        Editor remove(String name);
        void apply();
    }
}
