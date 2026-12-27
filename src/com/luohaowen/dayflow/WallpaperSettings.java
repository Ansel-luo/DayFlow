package com.luohaowen.dayflow;

import android.content.Context;
import android.content.SharedPreferences;

final class WallpaperSettings {
    private static final String PREFS = "dayflow_prefs";
    static final String KEY_URI = "wallpaper_uri";
    static final String KEY_ALPHA = "wallpaper_alpha";
    static final int DEFAULT_ALPHA = 60;

    private WallpaperSettings() {
    }

    static String getUri(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_URI, "");
    }

    static int getAlpha(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ALPHA, DEFAULT_ALPHA);
    }

    static void setUri(Context context, String uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_URI, uri == null ? "" : uri).apply();
    }

    static void setAlpha(Context context, int alpha) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_ALPHA, Math.max(0, Math.min(100, alpha))).apply();
    }
}
