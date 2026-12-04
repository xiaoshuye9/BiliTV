package com.bilitv.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import java.util.Locale;

public final class Util {
    public static int COLOR_BG = 0xFFF5F6FA;
    public static int COLOR_CARD = 0xFFFFFFFF;
    public static int COLOR_CARD_FOCUS = 0xFFFFF3F7;
    public static final int COLOR_PINK = 0xFFFB7299;
    public static final int COLOR_BLUE = 0xFF00AEEC;
    public static int COLOR_TEXT = 0xFF1B1C22;
    public static int COLOR_TEXT_DIM = 0xFF6E7280;
    public static int COLOR_BUTTON_BG = 0xFFF0F2F7;
    public static int COLOR_BUTTON_STROKE = 0xFFDCE0EA;
    public static int COLOR_OVERLAY = 0xF7F5F6FA;
    public static int COLOR_DIVIDER = 0xFFE4E7EF;
    public static final int COLOR_ON_DARK = 0xFFF4F5F7;
    public static final int COLOR_ON_DARK_DIM = 0xFF9A9CA6;
    private static boolean darkTheme;

    private Util() {
    }

    public static int dialogTheme() {
        return darkTheme ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    public static boolean isDark() {
        return darkTheme;
    }

    public static void applyTheme(Context c) {
        setDark(Prefs.getInt("theme", 0) == 1);
    }

    public static void setDark(boolean dark) {
        darkTheme = dark;
        if (dark) {
            COLOR_BG = 0xFF1F2028;
            COLOR_CARD = 0xFF2A2B35;
            COLOR_CARD_FOCUS = 0xFF3A2D38;
            COLOR_TEXT = 0xFFF2F3F7;
            COLOR_TEXT_DIM = 0xFFA6A9B4;
            COLOR_BUTTON_BG = 0xFF30323D;
            COLOR_BUTTON_STROKE = 0xFF414451;
            COLOR_OVERLAY = 0xF21F2028;
            COLOR_DIVIDER = 0xFF383B47;
        } else {
            COLOR_BG = 0xFFF5F6FA;
            COLOR_CARD = 0xFFFFFFFF;
            COLOR_CARD_FOCUS = 0xFFFFF3F7;
            COLOR_TEXT = 0xFF1B1C22;
            COLOR_TEXT_DIM = 0xFF6E7280;
            COLOR_BUTTON_BG = 0xFFF0F2F7;
            COLOR_BUTTON_STROKE = 0xFFDCE0EA;
            COLOR_OVERLAY = 0xF7F5F6FA;
            COLOR_DIVIDER = 0xFFE4E7EF;
        }
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static float danmakuScale() {
        int level = Prefs.getInt("danmaku_size", 0);
        if (level == 0) return 0.82f;
        if (level == 2) return 1.28f;
        return 1f;
    }

    public static GradientDrawable pageBg() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                darkTheme ? new int[]{0xFF2A2230, 0xFF1D2A38} : new int[]{0xFFFFF0F7, 0xFFEAF7FF});
    }

    public static GradientDrawable headerBg() {
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                darkTheme ? new int[]{0xFF3A2835, 0xFF20303F} : new int[]{0xFFFFE8F3, 0xFFE8F7FF});
    }

    public static GradientDrawable profileBg() {
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                darkTheme ? new int[]{0xFF352733, 0xFF22313F} : new int[]{0xFFFFF3F8, 0xFFF0F9FF});
    }

    public static int cardTint(int hash) {
        int[] light = {0xFFFFFFFF, 0xFFFFF7FB, 0xFFF4FAFF, 0xFFFFFBF1};
        int[] dark = {0xFF2A2B35, 0xFF332733, 0xFF24313D, 0xFF332E24};
        return (darkTheme ? dark : light)[(hash & 0x7FFFFFFF) % 4];
    }

    public static int softPink() {
        return darkTheme ? 0x33FB7299 : 0xFFFFF0F5;
    }

    public static int softOrange() {
        return darkTheme ? 0x33FF9F43 : 0xFFFFF8EC;
    }

    public static int softBlue() {
        return darkTheme ? 0x3300AEEC : 0xFFEFF9FF;
    }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(Context c, int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = round(c, color, radiusDp);
        d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static String views(long n) {
        if (n >= 100000000L) return String.format(Locale.CHINA, "%.1f亿", n / 100000000.0);
        if (n >= 10000L) return String.format(Locale.CHINA, "%.1f万", n / 10000.0);
        return String.valueOf(n);
    }

    public static String duration(int sec) {
        if (sec < 0) sec = 0;
        int h = sec / 3600;
        int m = (sec % 3600) / 60;
        int s = sec % 60;
        if (h > 0) return String.format(Locale.CHINA, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.CHINA, "%02d:%02d", m, s);
    }

    public static String clock(long ms) {
        int sec = (int) (ms / 1000);
        return duration(sec);
    }

    public static void focusScale(View v, boolean focused) {
        v.animate().scaleX(focused ? 1.045f : 1f).scaleY(focused ? 1.045f : 1f)
                .setDuration(140).start();
        v.setElevation(focused ? dp(v.getContext(), 10) : 0);
    }

    public static int parseColor(String s, int def) {
        try {
            return Color.parseColor(s);
        } catch (Exception e) {
            return def;
        }
    }
}
