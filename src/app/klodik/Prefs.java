package app.klodik;

import android.content.Context;
import android.content.SharedPreferences;

/** Настройки Клодика (SharedPreferences). */
final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context ctx) { sp = ctx.getSharedPreferences("klodik", Context.MODE_PRIVATE); }

    /** Размер в «мелких пикселях» спрайта на 1 dp: 1 … 9, по умолчанию 3. */
    int size() { return sp.getInt("size", 3); }
    void size(int v) { sp.edit().putInt("size", Math.max(1, Math.min(9, v))).apply(); }

    boolean sounds() { return sp.getBoolean("sounds", false); }
    boolean chatter() { return sp.getBoolean("chatter", true); }
    boolean notes() { return sp.getBoolean("notes", true); }
    boolean pictures() { return sp.getBoolean("pictures", true); }
    boolean typeAlong() { return sp.getBoolean("typeAlong", true); }
    boolean breaks() { return sp.getBoolean("breaks", true); }

    boolean get(String key, boolean def) { return sp.getBoolean(key, def); }
    void set(String key, boolean v) { sp.edit().putBoolean(key, v).apply(); }

    boolean firstRun() { return sp.getBoolean("firstRun", true); }
    void firstRunDone() { sp.edit().putBoolean("firstRun", false).apply(); }
}
