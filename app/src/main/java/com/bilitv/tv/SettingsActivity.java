package com.bilitv.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private TextView themeValue;
    private TextView qualityValue;
    private TextView danmakuValue;
    private TextView danmakuSizeValue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        buildUi();
    }

    private int dp(float v) {
        return Util.dp(this, v);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Util.pageBg());

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(44), 0, dp(44), 0);
        page.addView(header, new LinearLayout.LayoutParams(-1, dp(84)));

        TextView back = Util.text(this, "返回", 14, Util.COLOR_TEXT_DIM, false);
        back.setFocusable(true);
        back.setPadding(dp(10), dp(10), dp(18), dp(10));
        back.setOnClickListener(v -> finish());
        back.setOnFocusChangeListener((v, f) -> back.setTextColor(f ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM));
        header.addView(back);

        TextView title = Util.text(this, "设置", 22, Util.COLOR_TEXT, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.leftMargin = dp(14);
        header.addView(title, titleLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(44), dp(6), dp(44), dp(40));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        themeValue = addRow(content, "界面深浅", themeLabel(), () -> {
            int theme = 1 - Prefs.getInt("theme", 0);
            Prefs.putInt("theme", theme);
            themeValue.setText(themeLabel());
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            finish();
        });

        qualityValue = addRow(content, "默认画质", qualityLabel(), () -> {
            int q = Prefs.getInt("quality", 120);
            int next;
            if (q >= 120) next = 116;
            else if (q >= 116) next = 80;
            else if (q >= 80) next = 64;
            else next = 120;
            Prefs.putInt("quality", next);
            qualityValue.setText(qualityLabel());
        });

        danmakuValue = addRow(content, "弹幕", danmakuLabel(), () -> {
            boolean on = !"0".equals(Prefs.get("danmaku", "1"));
            Prefs.put("danmaku", on ? "0" : "1");
            danmakuValue.setText(danmakuLabel());
        });

        danmakuSizeValue = addRow(content, "弹幕大小", danmakuSizeLabel(), () -> {
            int size = (Prefs.getInt("danmaku_size", 0) + 1) % 3;
            Prefs.putInt("danmaku_size", size);
            danmakuSizeValue.setText(danmakuSizeLabel());
        });

        addRow(content, "清除播放记录", "立即清除", () -> {
            Prefs.clearPlayback();
            toast("播放记录已清除");
        });

        addRow(content, "退出登录", "", () -> confirmLogout());

        addRow(content, "应用更新", "检查更新", () ->
                startActivity(new Intent(this, UpdateActivity.class)));

        addRow(content, "关于", "v" + versionName(), () ->
                new AlertDialog.Builder(this, Util.dialogTheme())
                        .setTitle("关于 Bili TV")
                        .setMessage("版本 " + versionName() + "\n开源第三方 B 站电视客户端\n本项目与哔哩哔哩官方无关，遵循 MIT License\n\n第三方组件：AndroidX Media3 / ExoPlayer（Apache-2.0）、ZXing（Apache-2.0）")
                        .setPositiveButton("知道了", null)
                        .show());

        setContentView(root);
        back.requestFocus();
    }

    private TextView addRow(LinearLayout parent, String label, String value, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(24), dp(16), dp(24), dp(16));
        row.setBackground(Util.round(this, Util.COLOR_CARD, 11));

        TextView name = Util.text(this, label, 16, Util.COLOR_TEXT, false);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView val = Util.text(this, value, 14, Util.COLOR_PINK, false);
        row.addView(val);

        row.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(focused
                    ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 11, Util.COLOR_PINK, 2)
                    : Util.round(this, Util.COLOR_CARD, 11));
            name.setTextColor(focused ? Util.COLOR_PINK : Util.COLOR_TEXT);
        });
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        parent.addView(row, lp);
        return val;
    }

    private String themeLabel() {
        return Prefs.getInt("theme", 0) == 1 ? "黑色" : "白色";
    }

    private String qualityLabel() {
        int q = Prefs.getInt("quality", 120);
        if (q >= 120) return "4K 超清（最高）";
        if (q >= 116) return "1080P 60帧";
        if (q >= 80) return "1080P";
        if (q >= 64) return "720P";
        return "480P";
    }

    private String danmakuSizeLabel() {
        int size = Prefs.getInt("danmaku_size", 0);
        if (size == 0) return "小（默认）";
        if (size == 2) return "大";
        return "中";
    }

    private String danmakuLabel() {
        return "0".equals(Prefs.get("danmaku", "1")) ? "关闭" : "开启";
    }

    private String versionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName;
        } catch (Exception e) {
            return "2.2";
        }
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this, Util.dialogTheme())
                .setTitle("退出登录")
                .setMessage("确定要退出当前账号吗？")
                .setPositiveButton("退出", (d, w) -> {
                    Api.logout();
                    Intent i = new Intent(this, LoginActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (themeValue != null) themeValue.setText(themeLabel());
        if (qualityValue != null) qualityValue.setText(qualityLabel());
        if (danmakuValue != null) danmakuValue.setText(danmakuLabel());
        if (danmakuSizeValue != null) danmakuSizeValue.setText(danmakuSizeLabel());
    }
}
