package com.bilitv.tv;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static SharedPreferences sp;

    private Prefs() {
    }

    public static void init(Context context) {
        if (sp == null) {
            sp = context.getApplicationContext().getSharedPreferences("bilitv", Context.MODE_PRIVATE);
            if (!sp.getBoolean("defaults_28", false)) {
                sp.edit().putInt("quality", 120)
                        .putInt("danmaku_size", 0)
                        .putBoolean("defaults_28", true)
                        .apply();
            }
            if (!sp.getBoolean("defaults_29", false)) {
                sp.edit().putInt("quality", 120)
                        .putBoolean("defaults_29", true)
                        .apply();
            }
        }
    }

    public static String get(String key, String def) {
        return sp == null ? def : sp.getString(key, def);
    }

    public static void put(String key, String value) {
        if (sp != null) {
            sp.edit().putString(key, value).apply();
        }
    }

    public static int getInt(String key, int def) {
        return sp == null ? def : sp.getInt(key, def);
    }

    public static void putInt(String key, int value) {
        if (sp != null) {
            sp.edit().putInt(key, value).apply();
        }
    }

    public static boolean isLogin() {
        return get("SESSDATA", "").length() > 10;
    }

    public static String cookieHeader() {
        StringBuilder sb = new StringBuilder();
        String[] keys = {"SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid", "buvid3", "buvid4", "b_nut"};
        for (String k : keys) {
            String v = get(k, "");
            if (!v.isEmpty()) {
                if (sb.length() > 0) sb.append("; ");
                sb.append(k).append('=').append(v);
            }
        }
        return sb.toString();
    }

    public static void clearPlayback() {
        if (sp == null) return;
        SharedPreferences.Editor editor = sp.edit();
        for (String key : sp.getAll().keySet()) {
            if (key.startsWith("pos_")) editor.remove(key);
        }
        editor.apply();
    }
}
