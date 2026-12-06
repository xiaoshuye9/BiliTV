package com.bilitv.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class UpdateActivity extends Activity {
    private static final String GH_API =
            "https://api.github.com/repos/xiaoshuye9/BiliTV/releases?per_page=30";
    private static final String[] LATEST_JSON = {
            "https://raw.githubusercontent.com/xiaoshuye9/BiliTV/main/update/latest.json",
            "https://gcore.jsdelivr.net/gh/xiaoshuye9/BiliTV@main/update/latest.json",
            "https://cdn.jsdelivr.net/gh/xiaoshuye9/BiliTV@main/update/latest.json"
    };

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicBoolean downloading = new AtomicBoolean(false);

    private FrameLayout root;
    private LinearLayout content;
    private TextView tabGithub;
    private TextView tabDomestic;
    private TextView headerTitle;
    private TextView status;
    private ScrollView scroll;
    private FrameLayout downloadOverlay;
    private ProgressBar downloadBar;
    private TextView downloadText;
    private boolean isDetail = false;
    private boolean isDomestic = false;
    private List<Release> githubCache = new ArrayList<>();

    private static class Release {
        String tag;
        String name;
        String body;
        String date;
        String apkUrl;
        long size;
        boolean prerelease;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        buildUi();
        showGithub();
    }

    private int dp(float v) {
        return Util.dp(this, v);
    }

    private void buildUi() {
        root = new FrameLayout(this);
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
        back.setOnClickListener(v -> onBackPressed());
        back.setOnFocusChangeListener((v, f) -> back.setTextColor(f ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM));
        header.addView(back);

        headerTitle = Util.text(this, "应用更新", 22, Util.COLOR_TEXT, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.leftMargin = dp(14);
        header.addView(headerTitle, titleLp);

        TextView current = Util.text(this, "当前 v" + versionName(), 14, Util.COLOR_TEXT_DIM, false);
        LinearLayout.LayoutParams currentLp = new LinearLayout.LayoutParams(0, -2, 1f);
        current.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        currentLp.leftMargin = dp(16);
        header.addView(current, currentLp);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(dp(44), 0, dp(44), dp(12));
        page.addView(tabs, new LinearLayout.LayoutParams(-1, dp(66)));

        tabGithub = tab("GitHub 下载 · 所有版本");
        tabDomestic = tab("国内加速 · 最新正式版");
        tabs.addView(tabGithub);
        tabs.addView(tabDomestic);
        tabGithub.setOnClickListener(v -> showGithub());
        tabDomestic.setOnClickListener(v -> showDomestic());

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(44), dp(8), dp(44), dp(44));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        status = Util.text(this, "", 14, Util.COLOR_TEXT_DIM, false);
        status.setPadding(dp(4), dp(8), dp(4), dp(8));
        content.addView(status);

        buildDownloadOverlay();
        setContentView(root);
        back.requestFocus();
    }

    private TextView tab(String text) {
        TextView tv = Util.text(this, text, 15, Util.COLOR_TEXT_DIM, false);
        tv.setGravity(Gravity.CENTER);
        tv.setFocusable(true);
        tv.setPadding(dp(22), dp(10), dp(22), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(48));
        lp.rightMargin = dp(10);
        tv.setLayoutParams(lp);
        tv.setBackground(Util.round(this, Util.COLOR_CARD, 24));
        tv.setOnFocusChangeListener((v, f) -> updateTabs());
        return tv;
    }

    private void updateTabs() {
        styleTab(tabGithub, !isDomestic);
        styleTab(tabDomestic, isDomestic);
    }

    private void styleTab(TextView tv, boolean selected) {
        boolean focused = tv.hasFocus();
        tv.setTextColor(selected ? Util.COLOR_PINK : (focused ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM));
        tv.setBackground(selected
                ? Util.round(this, Util.softPink(), 24)
                : Util.round(this, focused ? Util.COLOR_CARD_FOCUS : Util.COLOR_CARD, 24));
    }

    private void showGithub() {
        isDetail = false;
        isDomestic = false;
        updateTabs();
        headerTitle.setText("应用更新");
        if (!githubCache.isEmpty()) {
            renderGithub(githubCache);
            return;
        }
        content.removeAllViews();
        status = Util.text(this, "正在获取 GitHub 版本列表…", 14, Util.COLOR_TEXT_DIM, false);
        status.setPadding(dp(4), dp(8), dp(4), dp(8));
        content.addView(status);
        tabGithub.requestFocus();
        io.execute(() -> {
            try {
                List<Release> list = fetchReleases();
                githubCache = list;
                ui.post(() -> {
                    if (isDomestic) return;
                    renderGithub(list);
                });
            } catch (Exception e) {
                ui.post(() -> showGithubError(e));
            }
        });
    }

    private List<Release> fetchReleases() throws Exception {
        Request req = new Request.Builder()
                .url(GH_API)
                .header("User-Agent", "BiliTV-Updater")
                .header("Accept", "application/vnd.github+json")
                .build();
        try (Response resp = Net.client().newCall(req).execute()) {
            if (!resp.isSuccessful()) {
                throw new Exception("GitHub API " + resp.code());
            }
            ResponseBody body = resp.body();
            if (body == null) throw new Exception("GitHub 返回为空");
            JSONArray arr = new JSONArray(body.string());
            List<Release> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null || o.optBoolean("draft", false)) continue;
                Release r = new Release();
                r.tag = o.optString("tag_name", "");
                r.name = o.optString("name", r.tag);
                r.body = o.optString("body", "");
                r.date = o.optString("published_at", "");
                if (r.date.length() > 10) r.date = r.date.substring(0, 10);
                r.prerelease = o.optBoolean("prerelease", false);
                JSONArray assets = o.optJSONArray("assets");
                if (assets != null) {
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a = assets.optJSONObject(j);
                        if (a == null) continue;
                        String n = a.optString("name", "");
                        if (n.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                            r.apkUrl = a.optString("browser_download_url", "");
                            r.size = a.optLong("size", 0);
                            break;
                        }
                    }
                }
                if (!r.tag.isEmpty()) out.add(r);
            }
            return out;
        }
    }

    private void renderGithub(List<Release> list) {
        isDetail = false;
        isDomestic = false;
        updateTabs();
        headerTitle.setText("应用更新");
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        status = Util.text(this,
                "所有版本都可选，支持升级或降级。点击卡片查看该版本介绍和下载按钮。",
                14, Util.COLOR_TEXT_DIM, false);
        status.setPadding(dp(4), dp(8), dp(4), dp(16));
        content.addView(status);
        if (list.isEmpty()) {
            addInfo("没有找到可用版本");
            return;
        }
        View first = null;
        for (Release r : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setFocusable(true);
            card.setClickable(true);
            card.setPadding(dp(22), dp(16), dp(22), dp(16));
            card.setBackground(Util.round(this, Util.COLOR_CARD, 11));
            card.setOnFocusChangeListener((v, f) -> card.setBackground(f
                    ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 11, Util.COLOR_PINK, 2)
                    : Util.round(this, Util.COLOR_CARD, 11)));

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView tag = Util.text(this, r.tag, 20, Util.COLOR_TEXT, true);
            top.addView(tag);
            if (r.prerelease) {
                TextView pre = Util.text(this, "预览版", 12, Util.COLOR_BLUE, true);
                pre.setPadding(dp(10), dp(3), dp(10), dp(3));
                pre.setBackground(Util.round(this, Util.softBlue(), 12));
                LinearLayout.LayoutParams preLp = new LinearLayout.LayoutParams(-2, -2);
                preLp.leftMargin = dp(10);
                top.addView(pre, preLp);
            }
            TextView date = Util.text(this, r.date, 13, Util.COLOR_TEXT_DIM, false);
            LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(0, -2, 1f);
            date.setGravity(Gravity.RIGHT);
            top.addView(date, dateLp);
            card.addView(top);

            if (!r.name.equals(r.tag) && !r.name.isEmpty()) {
                TextView name = Util.text(this, r.name, 15, Util.COLOR_TEXT_DIM, false);
                name.setPadding(0, dp(5), 0, 0);
                card.addView(name);
            }
            String size = r.size > 0 ? " · " + String.format(Locale.CHINA, "%.1f MB", r.size / 1048576.0) : "";
            TextView hint = Util.text(this, "点击查看介绍与下载" + size, 13, Util.COLOR_PINK, false);
            hint.setPadding(0, dp(8), 0, 0);
            card.addView(hint);

            card.setOnClickListener(v -> showReleaseDetail(r));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(10);
            content.addView(card, lp);
            if (first == null) first = card;
        }
        if (first != null) first.requestFocus();
    }

    private void showGithubError(Exception e) {
        content.removeAllViews();
        addInfo("GitHub 版本列表加载失败：" + e.getMessage());
        addButton("重试", this::showGithub);
    }

    private void showReleaseDetail(Release r) {
        isDetail = true;
        headerTitle.setText("版本详情");
        content.removeAllViews();
        scroll.scrollTo(0, 0);

        TextView tag = Util.text(this, r.tag, 28, Util.COLOR_TEXT, true);
        content.addView(tag);
        TextView meta = Util.text(this,
                (r.prerelease ? "预览版" : "正式版") + "  ·  " + r.date
                        + (r.size > 0 ? "  ·  " + String.format(Locale.CHINA, "%.1f MB", r.size / 1048576.0) : ""),
                14, Util.COLOR_TEXT_DIM, false);
        meta.setPadding(0, dp(8), 0, dp(18));
        content.addView(meta);

        TextView notes = Util.text(this, plain(r.body), 15, Util.COLOR_TEXT, false);
        notes.setLineSpacing(dp(6), 1f);
        notes.setPadding(dp(22), dp(18), dp(22), dp(18));
        notes.setBackground(Util.round(this, Util.COLOR_CARD, 11));
        content.addView(notes);

        TextView downgrade = Util.text(this,
                "提示：Android 系统默认禁止版本降级。安装低于当前版本的 APK 会被系统拒绝，需要先卸载当前版本；卸载会清除本机登录状态。",
                12, Util.COLOR_TEXT_DIM, false);
        downgrade.setLineSpacing(dp(4), 1f);
        downgrade.setPadding(0, dp(14), 0, 0);
        content.addView(downgrade);

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-1, dp(64));
        btnLp.topMargin = dp(18);
        TextView download = Util.text(this,
                r.apkUrl.isEmpty() ? "该版本没有 APK 文件" : "下载并安装",
                18, 0xFFFFFFFF, true);
        download.setGravity(Gravity.CENTER);
        download.setFocusable(true);
        download.setClickable(!r.apkUrl.isEmpty());
        download.setBackground(Util.round(this, Util.COLOR_PINK, 12));
        download.setOnFocusChangeListener((v, f) -> download.setBackground(
                Util.round(this, f ? 0xFFE85F89 : Util.COLOR_PINK, 12)));
        download.setOnClickListener(v -> {
            if (!r.apkUrl.isEmpty()) {
                downloadAndInstall(java.util.Collections.singletonList(r.apkUrl),
                        "BiliTV-" + safe(r.tag) + ".apk", null);
            }
        });
        content.addView(download, btnLp);
        download.requestFocus();
    }

    private void showDomestic() {
        isDetail = false;
        isDomestic = true;
        updateTabs();
        headerTitle.setText("国内加速");
        content.removeAllViews();
        status = Util.text(this, "正在获取最新正式版…", 14, Util.COLOR_TEXT_DIM, false);
        status.setPadding(dp(4), dp(8), dp(4), dp(8));
        content.addView(status);
        tabDomestic.requestFocus();
        io.execute(() -> {
            Exception last = null;
            for (String u : LATEST_JSON) {
                try {
                    JSONObject o = fetchLatest(u);
                    ui.post(() -> renderDomestic(o));
                    return;
                } catch (Exception e) {
                    last = e;
                }
            }
            final Exception err = last;
            ui.post(() -> {
                content.removeAllViews();
                addInfo("国内加速源加载失败：" + (err == null ? "未知错误" : err.getMessage()));
                addButton("重试", this::showDomestic);
            });
        });
    }

    private JSONObject fetchLatest(String url) throws Exception {
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", "BiliTV-Updater")
                .header("Accept", "application/json")
                .build();
        try (Response resp = Net.client().newCall(req).execute()) {
            if (!resp.isSuccessful()) throw new Exception("HTTP " + resp.code());
            ResponseBody body = resp.body();
            if (body == null) throw new Exception("空响应");
            return new JSONObject(body.string());
        }
    }

    private void renderDomestic(JSONObject o) {
        if (!isDomestic) return;
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        String ver = o.optString("versionName", "");
        int code = o.optInt("versionCode", 0);
        String notes = o.optString("notes", "");
        String url = o.optString("url", "");
        long size = o.optLong("size", 0);
        String sha = o.optString("sha256", "");

        TextView title = Util.text(this, "最新正式版  v" + ver, 28, Util.COLOR_TEXT, true);
        content.addView(title);
        TextView meta = Util.text(this,
                "国内 CDN 加速" + (size > 0 ? "  ·  " + String.format(Locale.CHINA, "%.1f MB", size / 1048576.0) : ""),
                14, Util.COLOR_TEXT_DIM, false);
        meta.setPadding(0, dp(8), 0, dp(16));
        content.addView(meta);

        TextView info = Util.text(this, plain(notes), 15, Util.COLOR_TEXT, false);
        info.setLineSpacing(dp(6), 1f);
        info.setPadding(dp(22), dp(18), dp(22), dp(18));
        info.setBackground(Util.round(this, Util.COLOR_CARD, 11));
        content.addView(info);

        int current = currentCode();
        boolean higher = code > 0 && current > code;
        boolean same = code > 0 && current == code;
        boolean noUpdate = higher || same;
        String label = higher ? "当前版本高于最新正式版"
                : same ? "当前已是最新正式版"
                : (url.isEmpty() ? "暂无下载地址" : "下载并安装");
        TextView btn = Util.text(this, label, 18, 0xFFFFFFFF, true);
        btn.setGravity(Gravity.CENTER);
        btn.setFocusable(true);
        btn.setClickable(!noUpdate && !url.isEmpty());
        btn.setBackground(Util.round(this, noUpdate ? 0xFF9AA0AE : Util.COLOR_PINK, 12));
        btn.setOnClickListener(v -> {
            if (!url.isEmpty()) {
                List<String> urls = new ArrayList<>();
                urls.add(url);
                JSONArray mirrors = o.optJSONArray("mirrors");
                if (mirrors != null) {
                    for (int i = 0; i < mirrors.length(); i++) {
                        String m = mirrors.optString(i, "");
                        if (!m.isEmpty()) urls.add(m);
                    }
                }
                downloadAndInstall(urls, "BiliTV-" + safe(ver) + ".apk", sha);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(64));
        lp.topMargin = dp(18);
        content.addView(btn, lp);
        btn.requestFocus();
    }

    private void buildDownloadOverlay() {
        downloadOverlay = new FrameLayout(this);
        downloadOverlay.setBackgroundColor(0xDD000000);
        downloadOverlay.setVisibility(View.GONE);
        downloadOverlay.setClickable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(48), dp(30), dp(48), dp(30));
        box.setBackground(Util.round(this, 0xFF161821, 16));
        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(dp(620), -2, Gravity.CENTER);
        downloadOverlay.addView(box, boxLp);

        downloadText = Util.text(this, "准备下载…", 16, 0xFFFFFFFF, false);
        downloadText.setGravity(Gravity.CENTER);
        box.addView(downloadText, new LinearLayout.LayoutParams(-1, -2));

        downloadBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        downloadBar.setMax(1000);
        downloadBar.setProgress(0);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(6));
        barLp.topMargin = dp(20);
        box.addView(downloadBar, barLp);

        root.addView(downloadOverlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void downloadAndInstall(List<String> urls, String filename, String expectedSha) {
        if (!downloading.compareAndSet(false, true)) return;
        downloadOverlay.setVisibility(View.VISIBLE);
        downloadBar.setProgress(0);
        downloadText.setText("准备下载…");
        io.execute(() -> {
            Exception last = null;
            for (String url : urls) {
                File f = null;
                try {
                    f = new File(getExternalFilesDir("updates"), filename);
                    File parent = f.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    Request req = new Request.Builder()
                            .url(url)
                            .header("User-Agent", "BiliTV-Updater")
                            .header("Accept", "*/*")
                            .build();
                    try (Response resp = Net.client().newCall(req).execute()) {
                        if (!resp.isSuccessful()) throw new Exception("HTTP " + resp.code());
                        ResponseBody body = resp.body();
                        if (body == null) throw new Exception("空响应");
                        long total = body.contentLength();
                        InputStream in = body.byteStream();
                        FileOutputStream out = new FileOutputStream(f);
                        byte[] buf = new byte[65536];
                        long done = 0;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            done += n;
                            final int pct = total > 0 ? (int) Math.min(1000, done * 1000 / total) : -1;
                            final long d = done, t = total;
                            ui.post(() -> {
                                if (pct >= 0) downloadBar.setProgress(pct);
                                downloadText.setText(t > 0
                                        ? "下载中  " + String.format(Locale.CHINA, "%.1f / %.1f MB", d / 1048576.0, t / 1048576.0)
                                        : "下载中  " + String.format(Locale.CHINA, "%.1f MB", d / 1048576.0));
                            });
                        }
                        out.close();
                        in.close();
                    }
                    if (expectedSha != null && !expectedSha.isEmpty()
                            && !expectedSha.equalsIgnoreCase(sha256(f))) {
                        throw new Exception("文件校验失败");
                    }
                    final File apk = f;
                    ui.post(() -> {
                        downloadText.setText("下载完成，正在打开安装器…");
                        installApk(apk);
                    });
                    return;
                } catch (Exception e) {
                    last = e;
                    if (f != null && f.exists()) f.delete();
                }
            }
            final Exception err = last;
            ui.post(() -> {
                downloading.set(false);
                downloadOverlay.setVisibility(View.GONE);
                Toast.makeText(this, "下载失败：" + (err == null ? "未知错误" : err.getMessage()), Toast.LENGTH_LONG).show();
            });
        });
    }

    private void installApk(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            ui.postDelayed(() -> {
                downloadOverlay.setVisibility(View.GONE);
                downloading.set(false);
            }, 1200);
        } catch (Exception e) {
            downloadOverlay.setVisibility(View.GONE);
            downloading.set(false);
            Toast.makeText(this, "无法打开安装器，请允许安装未知应用：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String sha256(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private void addInfo(String text) {
        TextView tv = Util.text(this, text, 15, Util.COLOR_TEXT_DIM, false);
        tv.setPadding(dp(4), dp(20), dp(4), dp(20));
        content.addView(tv);
    }

    private void addButton(String text, Runnable action) {
        TextView btn = Util.text(this, text, 16, 0xFFFFFFFF, true);
        btn.setGravity(Gravity.CENTER);
        btn.setFocusable(true);
        btn.setClickable(true);
        btn.setBackground(Util.round(this, Util.COLOR_PINK, 12));
        btn.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(56));
        lp.topMargin = dp(14);
        content.addView(btn, lp);
        btn.requestFocus();
    }

    private String plain(String s) {
        if (s == null) return "";
        return s.replace("```", "")
                .replace("**", "")
                .replace("__", "")
                .replace("###", "")
                .replace("##", "")
                .replace("#", "")
                .replace("`", "")
                .replace("\r", "");
    }

    private String safe(String s) {
        if (s == null) return "update";
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private int currentCode() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) info.getLongVersionCode() : info.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private String versionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName;
        } catch (Exception e) {
            return "1.4-preview";
        }
    }

    @Override
    public void onBackPressed() {
        if (isDetail) {
            isDetail = false;
            renderGithub(githubCache);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        io.shutdownNow();
        super.onDestroy();
    }
}
