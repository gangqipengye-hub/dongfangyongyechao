package android.content;

import java.util.HashMap;
import java.util.Map;
import android.hardware.input.InputManager;

public class Context implements SharedPreferences, SharedPreferences.Editor {
    public final InputManager manager = new InputManager();
    public final Map<String, Integer> data = new HashMap<>();
    public <T> T getSystemService(Class<T> type) {return type.cast(manager);}
    public SharedPreferences getSharedPreferences(String name, int mode) {return this;}
    public int getInt(String name, int fallback) {return data.getOrDefault(name, fallback);}
    public Editor edit() {return this;}
    public Editor putInt(String name, int value) {data.put(name, value); return this;}
    public boolean contains(String name) {return data.containsKey(name);}
    public Editor remove(String name) {data.remove(name); return this;}
    public void apply() {}
}
