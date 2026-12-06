package com.bilitv.helper;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
    private static final String TARGET = "com.bilitv.tv";
    private static final String AUTHORITY = "com.bilitv.helper.fileprovider";

    private TextView title;
    private TextView status;
    private Button action;
    private Button remove;
    private File apk;
    private String version = "旧版";
    private boolean autoRemove = false;
    private boolean autoRemoveStarted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        autoRemove = getIntent() != null && getIntent().getBooleanExtra("auto_remove", false);
        copyIncoming();
        buildUi();
        refresh();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void copyIncoming() {
        Intent in = getIntent();
        String uriText = in == null ? null : in.getStringExtra("apk_uri");
        String ver = in == null ? null : in.getStringExtra("version");
        if (ver != null && !ver.isEmpty()) version = ver;
        File dir = new File(getExternalFilesDir(null), "updates");
        if (!dir.exists()) dir.mkdirs();
        if (uriText != null && !uriText.isEmpty()) {
            Uri uri = Uri.parse(uriText);
            File dest = new File(dir, "BiliTV-" + safe(version) + ".apk");
            try (InputStream is = getContentResolver().openInputStream(uri);
                 FileOutputStream os = new FileOutputStream(dest)) {
                if (is == null) throw new Exception("无法读取安装包");
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                apk = dest;
            } catch (Exception e) {
                apk = null;
                Toast.makeText(this, "接收安装包失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        if (apk == null) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.getName().endsWith(".apk")
                            && (apk == null || f.lastModified() > apk.lastModified())) {
                        apk = f;
                    }
                }
            }
        }
    }

    private String safe(String s) {
        return s == null ? "old" : s.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(80), dp(60), dp(80), dp(60));
        root.setBackgroundColor(0xFFF7F8FC);

        title = new TextView(this);
        title.setText("BiliTV 安装助手");
        title.setTextSize(34);
        title.setTextColor(0xFF1B1C22);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(20);
        status.setTextColor(0xFF555A68);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(26), 0, dp(30));
        root.addView(status);

        action = new Button(this);
        action.setTextSize(20);
        action.setAllCaps(false);
        action.setFocusable(true);
        action.setMinWidth(dp(520));
        action.setMinHeight(dp(70));
        root.addView(action);

        remove = new Button(this);
        remove.setText("删除安装助手");
        remove.setTextSize(14);
        remove.setAllCaps(false);
        remove.setFocusable(true);
        remove.setOnClickListener(v -> uninstallHelper());
        LinearLayout.LayoutParams removeLp = new LinearLayout.LayoutParams(-2, -2);
        removeLp.topMargin = dp(18);
        root.addView(remove, removeLp);

        TextView tip = new TextView(this);
        tip.setText("安装包保存在助手自己的目录，卸载 BiliTV 不会删除。");
        tip.setTextSize(13);
        tip.setTextColor(0xFF8A8F9C);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(26), 0, 0);
        root.addView(tip);

        setContentView(root);
        action.requestFocus();
    }

    private void refresh() {
        boolean installed = isInstalled(TARGET);
        if (autoRemove && installed && !autoRemoveStarted) {
            autoRemoveStarted = true;
            status.setText("BiliTV 已安装完成。\n\n正在自动打开助手的卸载确认…");
            action.setEnabled(false);
            action.postDelayed(this::uninstallHelper, 1200);
        }
        if (apk == null || !apk.exists()) {
            title.setText("BiliTV 安装助手");
            status.setText("没有收到安装包。\n请从 BiliTV 的“应用更新”里选择版本并下载。");
            action.setText("退出");
            action.setOnClickListener(v -> finish());
            return;
        }
        title.setText("BiliTV " + version);
        if (!installed) {
            status.setText("BiliTV 未安装。\n\n点击下面的按钮安装。");
            action.setText("安装 BiliTV");
            action.setOnClickListener(v -> installBiliTv());
        } else {
            int current = currentVersionCode();
            int archive = archiveVersionCode();
            if (archive > current) {
                status.setText("检测到更新：\n当前 " + current + "  →  新版 " + archive
                        + "\n\n直接覆盖安装，不需要卸载。");
                action.setText("安装更新");
                action.setOnClickListener(v -> installBiliTv());
            } else if (archive < current) {
                status.setText("这是降级包：\n当前 " + current + "  →  旧版 " + archive
                        + "\n\n需要先卸载 BiliTV，卸载后回到这里安装。");
                action.setText("卸载 BiliTV");
                action.setOnClickListener(v -> uninstallBiliTv());
            } else {
                status.setText("当前已经是这个版本。\n\n可以重新安装，或删除安装助手。");
                action.setText("重新安装");
                action.setOnClickListener(v -> installBiliTv());
            }
        }
        action.requestFocus();
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private int currentVersionCode() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(TARGET, 0);
            return android.os.Build.VERSION.SDK_INT >= 28
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private int archiveVersionCode() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager()
                    .getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            if (pi == null) return 0;
            return android.os.Build.VERSION.SDK_INT >= 28
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private void uninstallBiliTv() {
        try {
            Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + TARGET));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开卸载界面：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void installBiliTv() {
        try {
            Uri uri = FileProvider.getUriForFile(this, AUTHORITY, apk);
            grantUriPermission("com.android.packageinstaller", uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.setClassName("com.android.packageinstaller",
                    "com.android.packageinstaller.PackageInstallerActivity");
            i.setClipData(ClipData.newRawUri("BiliTV", uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开安装器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void uninstallHelper() {
        try {
            startActivity(new Intent(Intent.ACTION_DELETE,
                    Uri.parse("package:com.bilitv.helper")));
        } catch (Exception e) {
            Toast.makeText(this, "无法卸载助手：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.getBooleanExtra("auto_remove", false)) {
            autoRemove = true;
            autoRemoveStarted = false;
            if (action != null) refresh();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (action != null) refresh();
    }
}
