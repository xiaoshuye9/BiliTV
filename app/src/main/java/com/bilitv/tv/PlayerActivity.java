package com.bilitv.tv;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.source.ConcatenatingMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.ui.AspectRatioFrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class PlayerActivity extends Activity implements Player.Listener {
    private static final String TAG = "BiliTV";

    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final ExecutorService probePool = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static final Set<String> GOOD_HOSTS = Collections.synchronizedSet(new HashSet<>());
    private static final int PROBE_CONNECT_MS = 1800;
    private static final int PROBE_READ_MS = 2200;
    private static final long PROBE_WAIT_MS = 2500;

    private FrameLayout root;
    private FrameLayout videoFrame;
    private TextureView videoTexture;
    private DanmakuView danmakuView;
    private ExoPlayer player;

    private boolean danmakuOn;
    private String danmakuCid = "";

    private LinearLayout topBar;
    private TextView titleText;
    private TextView subText;

    private LinearLayout bottomBar;
    private ProgressBar progressBar;
    private TextView timeText;
    private TextView btnQuality;
    private TextView btnDanmaku;
    private TextView btnParts;

    private FrameLayout loadLayer;
    private ProgressBar loadSpinner;
    private TextView loadText;
    private TextView retryButton;

    private FrameLayout panelLayer;
    private FrameLayout panelCard;
    private LinearLayout panelList;
    private TextView panelTitle;

    private TextView toastText;
    private ProgressBar bufferSpinner;

    private FrameLayout seekLayer;
    private ProgressBar seekBar;
    private TextView seekBig;
    private TextView seekTotal;
    private TextView seekHint;
    private long seekBaseMs;
    private long pendingSeekMs;
    private boolean seekActive;
    private long seekLastDelta = 10000;

    private String bvid = "";
    private String cid = "";
    private long aid;
    private long lastReportAt;
    private String videoTitle = "";
    private String upName = "";
    private List<PageItem> pages = new ArrayList<>();
    private int pageIndex = 0;

    private int targetQn = 120;
    private int currentQn = 80;
    private JSONArray supportFormats;
    private JSONObject lastPlayData;

    private boolean controlsVisible;
    private boolean panelOpen;
    private boolean panelIsQuality;
    private int errorStage = 0;
    private int loadGeneration = 0;
    private long lastPos = 0;
    private Boolean hevcSupported;

    private final Runnable hideRunnable = () -> {
        View focus = getCurrentFocus();
        if (!panelOpen && (focus == btnQuality || focus == btnDanmaku || focus == btnParts)) {
            ui.postDelayed(this.hideRunnable, 3000);
            return;
        }
        hideControls();
    };
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            ui.postDelayed(this, 500);
        }
    };

    private final Runnable commitSeekRunnable = () -> {
        if (!seekActive || player == null) return;
        seekActive = false;
        player.seekTo(pendingSeekMs);
        lastPos = pendingSeekMs;
        updateProgress();
        ui.postDelayed(() -> {
            if (!seekActive) {
                seekLayer.animate().alpha(0f).setDuration(220).withEndAction(() -> {
                    if (!seekActive) seekLayer.setVisibility(View.GONE);
                }).start();
            }
        }, 450);
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        bvid = getIntent().getStringExtra("bvid");
        if (bvid == null) bvid = "";
        videoTitle = getIntent().getStringExtra("title");
        if (videoTitle == null) videoTitle = "";
        targetQn = Prefs.getInt("quality", 120);

        buildUi();
        setupPlayer();
        loadView();
    }

    private int dp(float v) {
        return Util.dp(this, v);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);

        videoFrame = new FrameLayout(this);
        videoFrame.setBackgroundColor(Color.BLACK);
        videoFrame.setFocusable(false);
        videoTexture = new TextureView(this);
        FrameLayout.LayoutParams textureLp = new FrameLayout.LayoutParams(-1, -1);
        textureLp.gravity = Gravity.CENTER;
        videoFrame.addView(videoTexture, textureLp);
        root.addView(videoFrame, new FrameLayout.LayoutParams(-1, -1));

        danmakuView = new DanmakuView(this);
        danmakuView.setTextScale(Util.danmakuScale());
        danmakuView.setFocusable(false);
        danmakuView.setClickable(false);
        danmakuOn = !"0".equals(Prefs.get("danmaku", "1"));
        danmakuView.setEnabledDanmaku(danmakuOn);
        root.addView(danmakuView, new FrameLayout.LayoutParams(-1, -1));

        // Top bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.VERTICAL);
        topBar.setPadding(dp(44), dp(14), dp(44), dp(14));
        topBar.setBackgroundColor(0xCC000000);
        topBar.setAlpha(0f);
        topBar.setVisibility(View.GONE);
        titleText = Util.text(this, videoTitle, 18, Color.WHITE, true);
        titleText.setSingleLine(true);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        topBar.addView(titleText, new LinearLayout.LayoutParams(-1, -2));
        subText = Util.text(this, "", 12, 0xFFB9BBC4, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(4);
        topBar.addView(subText, subLp);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(-1, dp(82), Gravity.TOP);
        root.addView(topBar, topLp);

        // Bottom bar
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(44), dp(10), dp(44), dp(18));
        bottomBar.setBackgroundColor(0xB3000000);
        bottomBar.setAlpha(0f);
        bottomBar.setVisibility(View.GONE);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(1000);
        progressBar.setProgress(0);
        progressBar.setProgressTintList(ColorStateList.valueOf(Util.COLOR_PINK));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x55FFFFFF));
        progressBar.setMinimumHeight(dp(3));
        bottomBar.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(5)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = dp(10);
        bottomBar.addView(row, rowLp);

        timeText = Util.text(this, "00:00 / 00:00", 12, 0xFFC9CBD2, false);
        row.addView(timeText);
        row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        btnQuality = barButton("画质");
        btnQuality.setOnClickListener(v -> openPanel(true));
        row.addView(btnQuality);

        btnDanmaku = barButton(danmakuOn ? "弹幕开" : "弹幕关");
        btnDanmaku.setOnClickListener(v -> toggleDanmaku());
        LinearLayout.LayoutParams danmakuLp = new LinearLayout.LayoutParams(-2, -2);
        danmakuLp.leftMargin = dp(12);
        row.addView(btnDanmaku, danmakuLp);

        btnParts = barButton("选集");
        btnParts.setVisibility(View.GONE);
        btnParts.setOnClickListener(v -> openPanel(false));
        LinearLayout.LayoutParams partsLp = new LinearLayout.LayoutParams(-2, -2);
        partsLp.leftMargin = dp(12);
        row.addView(btnParts, partsLp);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(bottomBar, bottomLp);

        // Buffering spinner
        bufferSpinner = new ProgressBar(this);
        bufferSpinner.setIndeterminate(true);
        bufferSpinner.setIndeterminateTintList(ColorStateList.valueOf(Util.COLOR_PINK));
        bufferSpinner.setVisibility(View.GONE);
        FrameLayout.LayoutParams bufLp = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER);
        root.addView(bufferSpinner, bufLp);

        // Seek preview
        seekLayer = new FrameLayout(this);
        seekLayer.setBackground(Util.round(this, 0xE6101116, 14));
        seekLayer.setPadding(dp(24), dp(16), dp(24), dp(16));
        seekLayer.setVisibility(View.GONE);

        LinearLayout seekBox = new LinearLayout(this);
        seekBox.setOrientation(LinearLayout.VERTICAL);
        seekLayer.addView(seekBox, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setOrientation(LinearLayout.HORIZONTAL);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        seekBox.addView(seekRow, new LinearLayout.LayoutParams(-1, -2));

        seekBig = Util.text(this, "00:00", 27, Color.WHITE, true);
        seekRow.addView(seekBig);
        seekTotal = Util.text(this, "/ 00:00", 14, 0xFFB9BBC4, false);
        LinearLayout.LayoutParams totalLp = new LinearLayout.LayoutParams(-2, -2);
        totalLp.leftMargin = dp(8);
        seekRow.addView(seekTotal, totalLp);
        seekRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        seekHint = Util.text(this, "快进 10 秒", 12, Util.COLOR_PINK, false);
        seekRow.addView(seekHint);

        seekBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        seekBar.setMax(1000);
        seekBar.setProgressTintList(ColorStateList.valueOf(Util.COLOR_PINK));
        seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x55FFFFFF));
        seekBar.setMinimumHeight(dp(4));
        LinearLayout.LayoutParams seekBarLp = new LinearLayout.LayoutParams(-1, dp(5));
        seekBarLp.topMargin = dp(12);
        seekBox.addView(seekBar, seekBarLp);

        FrameLayout.LayoutParams seekLp = new FrameLayout.LayoutParams(dp(640), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        seekLp.bottomMargin = dp(140);
        root.addView(seekLayer, seekLp);

        // Toast
        toastText = Util.text(this, "", 15, Color.WHITE, true);
        toastText.setGravity(Gravity.CENTER);
        toastText.setBackground(Util.round(this, 0xD9101116, 10));
        toastText.setPadding(dp(22), dp(10), dp(22), dp(10));
        toastText.setAlpha(0f);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        toastLp.bottomMargin = dp(160);
        root.addView(toastText, toastLp);

        // Loading layer
        loadLayer = new FrameLayout(this);
        loadLayer.setBackgroundColor(0xD9000000);
        loadLayer.setVisibility(View.GONE);
        loadLayer.setFocusable(true);

        LinearLayout loadBox = new LinearLayout(this);
        loadBox.setOrientation(LinearLayout.VERTICAL);
        loadBox.setGravity(Gravity.CENTER_HORIZONTAL);
        loadBox.setMinimumWidth(dp(320));
        loadSpinner = new ProgressBar(this);
        loadSpinner.setIndeterminate(true);
        loadSpinner.setIndeterminateTintList(ColorStateList.valueOf(Util.COLOR_PINK));
        loadBox.addView(loadSpinner, new LinearLayout.LayoutParams(dp(44), dp(44)));
        loadText = Util.text(this, "正在加载…", 15, 0xFFD7D9E0, false);
        loadText.setGravity(Gravity.CENTER);
        loadText.setPadding(0, dp(16), 0, 0);
        loadBox.addView(loadText);
        retryButton = Util.text(this, "重试", 15, Color.WHITE, true);
        retryButton.setGravity(Gravity.CENTER);
        retryButton.setFocusable(true);
        retryButton.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2));
        retryButton.setPadding(dp(32), dp(10), dp(32), dp(10));
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> {
            errorStage = 0;
            loadMedia(targetQn, lastPos);
        });
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(20);
        loadBox.addView(retryButton, retryLp);
        loadLayer.addView(loadBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(loadLayer, new FrameLayout.LayoutParams(-1, -1));

        // Panel layer
        panelLayer = new FrameLayout(this);
        panelLayer.setBackgroundColor(0x99000000);
        panelLayer.setVisibility(View.GONE);
        panelLayer.setClickable(true);

        panelCard = new FrameLayout(this);
        panelCard.setBackground(Util.round(this, 0xF21F2027, 16));
        panelCard.setPadding(dp(20), dp(18), dp(20), dp(18));
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(dp(430), dp(560), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        panelLp.rightMargin = dp(56);
        panelLayer.addView(panelCard, panelLp);

        LinearLayout panelInner = new LinearLayout(this);
        panelInner.setOrientation(LinearLayout.VERTICAL);
        panelCard.addView(panelInner, new FrameLayout.LayoutParams(-1, -1));

        panelTitle = Util.text(this, "选择画质", 18, Color.WHITE, true);
        panelInner.addView(panelTitle);
        TextView panelHint = Util.text(this, "返回键关闭", 11, 0xFF858793, false);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dp(4);
        panelInner.addView(panelHint, hintLp);

        ScrollView panelScroll = new ScrollView(this);
        panelScroll.setVerticalScrollBarEnabled(false);
        panelScroll.setClipToPadding(false);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollLp.topMargin = dp(14);
        panelInner.addView(panelScroll, scrollLp);

        panelList = new LinearLayout(this);
        panelList.setOrientation(LinearLayout.VERTICAL);
        panelScroll.addView(panelList, new ScrollView.LayoutParams(-1, -2));

        root.addView(panelLayer, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
        root.requestFocus();
    }

    private TextView barButton(String text) {
        TextView b = Util.text(this, text, 14, Color.WHITE, false);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setPadding(dp(18), dp(8), dp(18), dp(8));
        b.setBackground(Util.round(this, 0x33FFFFFF, 8));
        b.setOnFocusChangeListener((v, focused) -> b.setBackground(focused
                ? Util.roundStroke(this, Util.COLOR_PINK, 8, Color.WHITE, 2)
                : Util.round(this, 0x33FFFFFF, 8)));
        return b;
    }

    private void setupPlayer() {
        player = new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build(), true);
        player.setWakeMode(C.WAKE_MODE_LOCAL);
        player.addListener(this);
        player.setVideoTextureView(videoTexture);
    }

    private void loadView() {
        showLoading("正在获取视频信息…");
        final int gen = ++loadGeneration;
        io.execute(() -> {
            try {
                JSONObject d = Api.view(bvid);
                final String title = d.optString("title", videoTitle);
                final String up = d.optJSONObject("owner") != null ? d.optJSONObject("owner").optString("name") : "";
                final long aidValue = d.optLong("aid");
                List<PageItem> ps = new ArrayList<>();
                JSONArray arr = d.optJSONArray("pages");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        PageItem p = new PageItem();
                        p.page = o.optInt("page", i + 1);
                        p.cid = o.optString("cid");
                        p.part = o.optString("part");
                        p.duration = o.optInt("duration");
                        ps.add(p);
                    }
                }
                if (ps.isEmpty()) {
                    PageItem p = new PageItem();
                    p.page = 1;
                    p.cid = d.optString("cid");
                    p.part = title;
                    p.duration = d.optInt("duration");
                    ps.add(p);
                }
                final List<PageItem> pagesFinal = ps;
                ui.post(() -> {
                    if (gen != loadGeneration) return;
                    videoTitle = title;
                    upName = up;
                    aid = aidValue;
                    pages = pagesFinal;
                    int index = 0;
                    String wantCid = getIntent().getStringExtra("cid");
                    if (wantCid != null && !wantCid.isEmpty()) {
                        for (int i = 0; i < pages.size(); i++) {
                            if (wantCid.equals(pages.get(i).cid)) {
                                index = i;
                                break;
                            }
                        }
                    }
                    pageIndex = index;
                    cid = pages.get(index).cid;
                    titleText.setText(title);
                    subText.setText(up + (pages.size() > 1 ? " · 共 " + pages.size() + " P" : "")
                            + " · " + (isVip() ? "大会员" : "普通账号"));
                    btnParts.setVisibility(pages.size() > 1 ? View.VISIBLE : View.GONE);
                    long start = getIntent().getLongExtra("start_ms", -1);
                    loadMedia(targetQn, start);
                });
            } catch (Exception e) {
                final String msg = msg(e);
                ui.post(() -> {
                    if (gen == loadGeneration) showError("获取视频信息失败：" + msg);
                });
            }
        });
    }

    private boolean isVip() {
        return "1".equals(Prefs.get("vip", "0"));
    }

    private long resumePosition() {
        int saved = Prefs.getInt("pos_" + bvid + "_" + cid, 0);
        return saved > 5000 ? saved : 0;
    }

    private void loadMedia(int qn, long startPos) {
        errorStage = 0;
        hideSeek();
        startPlayInternal(qn, startPos);
    }

    private void startPlayInternal(int qn, long startPos) {
        final int gen = ++loadGeneration;
        final long pos = startPos >= 0 ? startPos : resumePosition();
        lastPos = pos;
        loadDanmaku(cid);
        player.pause();
        showLoading("正在解析播放地址…");

        io.execute(() -> {
            JSONObject data = null;
            try {
                data = Api.playurl(bvid, cid, qn);
            } catch (Exception e) {
                Log.w(TAG, "playurl failed", e);
            }

            if (data != null) {
                JSONObject dash = data.optJSONObject("dash");
                if (dash != null) {
                    SelectedRep sv = selectVideo(dash, qn);
                    SelectedRep sa = sv == null ? null : selectAudio(dash);
                    if (sv != null && sa != null) {
                        String xml = null;
                        try {
                            xml = MpdBuilder.build(dash, sv.rep, sv.url, sa.rep, sa.url);
                        } catch (Exception e) {
                            Log.w(TAG, "mpd build failed", e);
                        }
                        if (xml != null) {
                            try {
                                File f = new File(getCacheDir(), "bili_stream.mpd");
                                try (FileOutputStream fo = new FileOutputStream(f)) {
                                    fo.write(xml.getBytes(StandardCharsets.UTF_8));
                                }
                                final JSONObject dataFinal = data;
                                final File fileFinal = f;
                                ui.post(() -> {
                                    if (gen != loadGeneration) return;
                                    lastPlayData = dataFinal;
                                    currentQn = dataFinal.optInt("quality", qn);
                                    supportFormats = dataFinal.optJSONArray("support_formats");
                                    playDash(fileFinal, pos);
                                });
                                return;
                            } catch (Exception e) {
                                Log.w(TAG, "mpd write failed", e);
                            }
                        }
                    }
                }
            }

            // Progressive (HTML5) fallback
            try {
                Prog prog = fetchProgressive();
                ui.post(() -> {
                    if (gen != loadGeneration) return;
                    lastPlayData = prog.data;
                    currentQn = prog.data.optInt("quality", 64);
                    supportFormats = prog.data.optJSONArray("support_formats");
                    playProgressive(prog.urls, pos);
                });
            } catch (Exception e) {
                final String msg = msg(e);
                ui.post(() -> {
                    if (gen == loadGeneration) showError("解析失败：" + msg);
                });
            }
        });
    }

    private void loadProgressive(long pos) {
        final int gen = ++loadGeneration;
        showLoading("正在切换兼容播放…");
        io.execute(() -> {
            try {
                Prog prog = fetchProgressive();
                ui.post(() -> {
                    if (gen != loadGeneration) return;
                    lastPlayData = prog.data;
                    currentQn = prog.data.optInt("quality", 64);
                    supportFormats = prog.data.optJSONArray("support_formats");
                    playProgressive(prog.urls, pos);
                });
            } catch (Exception e) {
                final String msg = msg(e);
                ui.post(() -> {
                    if (gen == loadGeneration) showError("播放失败：" + msg);
                });
            }
        });
    }

    private DataSource.Factory dataSourceFactory() {
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", Api.REFERER);
        headers.put("User-Agent", Api.UA);
        String cookie = Prefs.cookieHeader();
        if (!cookie.isEmpty()) headers.put("Cookie", cookie);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(Api.UA)
                .setDefaultRequestProperties(headers)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(25000)
                .setAllowCrossProtocolRedirects(true);
        return new DefaultDataSource.Factory(this, http);
    }

    private void playDash(File file, long pos) {
        try {
            MediaSource ms = new DashMediaSource.Factory(dataSourceFactory())
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(file)));
            player.setMediaSource(ms);
            player.prepare();
            if (pos > 0) player.seekTo(pos);
            player.play();
            hideLoading();
            peekTopBar();
            updateQualityButton();
            updateProgress();
        } catch (Exception e) {
            showError("播放器初始化失败：" + msg(e));
        }
    }

    private void playProgressive(List<String> urls, long pos) {
        try {
            DataSource.Factory dsf = dataSourceFactory();
            MediaSource source;
            if (urls.size() == 1) {
                source = new ProgressiveMediaSource.Factory(dsf)
                        .createMediaSource(MediaItem.fromUri(urls.get(0)));
            } else {
                MediaSource[] arr = new MediaSource[urls.size()];
                for (int i = 0; i < urls.size(); i++) {
                    arr[i] = new ProgressiveMediaSource.Factory(dsf)
                            .createMediaSource(MediaItem.fromUri(urls.get(i)));
                }
                source = new ConcatenatingMediaSource(arr);
            }
            player.setMediaSource(source);
            player.prepare();
            if (pos > 0) player.seekTo(pos);
            player.play();
            hideLoading();
            peekTopBar();
            updateQualityButton();
            updateProgress();
        } catch (Exception e) {
            showError("播放器初始化失败：" + msg(e));
        }
    }

    private static class SelectedRep {
        final JSONObject rep;
        final String url;

        SelectedRep(JSONObject rep, String url) {
            this.rep = rep;
            this.url = url;
        }
    }

    private static class Prog {
        JSONObject data;
        List<String> urls;
    }

    private boolean hasSegment(JSONObject rep) {
        JSONObject seg = rep.optJSONObject("segment_base");
        return seg != null && !seg.optString("index_range").isEmpty()
                && !seg.optString("initialization").isEmpty();
    }

    private SelectedRep selectVideo(JSONObject dash, int requestQn) {
        JSONArray arr = dash.optJSONArray("video");
        if (arr == null) return null;
        List<JSONObject> candidates = new ArrayList<>();
        List<JSONObject> all = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || !hasSegment(o)) continue;
            int codec = o.optInt("codecid", 7);
            if (codec == 13) continue; // AV1 not supported by most TV decoders
            if (codec == 12 && !hevcSupported()) continue;
            if (codec != 7 && codec != 12) continue;
            all.add(o);
            int q = o.optInt("id", 0);
            if (requestQn <= 0 || q <= requestQn) candidates.add(o);
        }
        if (candidates.isEmpty()) candidates = all;

        Collections.sort(candidates, (a, b) -> {
            int qa = a.optInt("id", 0);
            int qb = b.optInt("id", 0);
            if (qa != qb) return qb - qa;
            boolean xa = hasXyHost(a);
            boolean xb = hasXyHost(b);
            if (xa != xb) return xa ? -1 : 1;
            int ca = a.optInt("codecid", 7);
            int cb = b.optInt("codecid", 7);
            return (ca == 7 ? 0 : 1) - (cb == 7 ? 0 : 1);
        });

        int tried = 0;
        for (JSONObject o : candidates) {
            if (tried++ >= 6) break;
            String u = probeRep(o);
            if (u != null) {
                Log.i(TAG, "selected video id=" + o.optInt("id") + " codec=" + o.optInt("codecid", 7)
                        + " host=" + hostOf(u));
                return new SelectedRep(o, u);
            }
        }
        return null;
    }

    private SelectedRep selectAudio(JSONObject dash) {
        JSONArray arr = dash.optJSONArray("audio");
        if (arr == null) return null;
        List<JSONObject> candidates = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || !hasSegment(o)) continue;
            candidates.add(o);
        }
        Collections.sort(candidates, (a, b) -> {
            boolean xa = hasXyHost(a);
            boolean xb = hasXyHost(b);
            if (xa != xb) return xa ? -1 : 1;
            boolean aa = a.optString("codecs", "").startsWith("mp4a");
            boolean ba = b.optString("codecs", "").startsWith("mp4a");
            if (aa != ba) return aa ? -1 : 1;
            return b.optInt("bandwidth", 0) - a.optInt("bandwidth", 0);
        });
        int tried = 0;
        for (JSONObject o : candidates) {
            if (tried++ >= 4) break;
            String u = probeRep(o);
            if (u != null) {
                Log.i(TAG, "selected audio bw=" + o.optInt("bandwidth") + " host=" + hostOf(u));
                return new SelectedRep(o, u);
            }
        }
        return null;
    }

    private boolean hasXyHost(JSONObject rep) {
        String base = rep.optString("baseUrl", "");
        if (!base.isEmpty() && hostOf(base).startsWith("xy")) return true;
        JSONArray backups = rep.optJSONArray("backupUrl");
        if (backups != null) {
            for (int i = 0; i < backups.length(); i++) {
                if (hostOf(backups.optString(i, "")).startsWith("xy")) return true;
            }
        }
        return false;
    }

    private String probeRep(JSONObject rep) {
        List<String> urls = new ArrayList<>();
        List<String> xy = new ArrayList<>();
        List<String> other = new ArrayList<>();
        String base = rep.optString("baseUrl", "");
        if (!base.isEmpty()) {
            if (hostOf(base).startsWith("xy")) xy.add(base);
            else other.add(base);
        }
        JSONArray backups = rep.optJSONArray("backupUrl");
        if (backups != null) {
            for (int i = 0; i < backups.length(); i++) {
                String u = backups.optString(i, "");
                if (u.isEmpty()) continue;
                if (hostOf(u).startsWith("xy")) xy.add(u);
                else other.add(u);
            }
        }
        urls.addAll(xy);
        urls.addAll(other);
        if (urls.isEmpty()) return null;

        // Previously verified CDN hosts are used immediately.
        for (String u : urls) {
            if (GOOD_HOSTS.contains(hostOf(u))) return u;
        }
        // xy hosts are the ones that normally work on TV networks. Do not
        // spend several seconds probing them before playback starts.
        for (String u : urls) {
            String host = hostOf(u);
            if (host.startsWith("xy")) {
                GOOD_HOSTS.add(host);
                return u;
            }
        }

        // For other hosts, race the first few URLs instead of probing them
        // one after another with 4-5 second timeouts.
        int tries = Math.min(urls.size(), 3);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < tries; i++) {
            final String u = urls.get(i);
            futures.add(probePool.submit(() -> probeUrl(u) ? u : null));
        }
        for (Future<String> f : futures) {
            try {
                String u = f.get(PROBE_WAIT_MS, TimeUnit.MILLISECONDS);
                if (u != null) {
                    GOOD_HOSTS.add(hostOf(u));
                    return u;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String hostOf(String url) {
        try {
            return new URL(url).getHost();
        } catch (Exception e) {
            return "";
        }
    }

    private boolean probeUrl(String url) {
        String host = hostOf(url);
        if (GOOD_HOSTS.contains(host) || host.startsWith("xy")) {
            GOOD_HOSTS.add(host);
            return true;
        }
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(PROBE_CONNECT_MS);
            c.setReadTimeout(PROBE_READ_MS);
            c.setRequestProperty("User-Agent", Api.UA);
            c.setRequestProperty("Referer", Api.REFERER);
            String cookie = Prefs.cookieHeader();
            if (!cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
            c.setRequestProperty("Range", "bytes=0-1023");
            c.setRequestProperty("Accept", "*/*");
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code == 200 || code == 206) {
                GOOD_HOSTS.add(host);
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private Prog fetchProgressive() throws Exception {
        JSONObject p = Api.playurlProgressive(bvid, cid, 80);
        JSONArray durl = p.optJSONArray("durl");
        if (durl == null || durl.length() == 0) throw new Exception("没有可用的播放地址");
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < durl.length(); i++) {
            String u = durl.getJSONObject(i).optString("url");
            if (!u.isEmpty() && probeUrl(u)) urls.add(u);
        }
        if (urls.isEmpty()) throw new Exception("CDN 无法访问，请稍后重试");
        Prog prog = new Prog();
        prog.data = p;
        prog.urls = urls;
        return prog;
    }

    private boolean hevcSupported() {
        if (hevcSupported != null) return hevcSupported;
        boolean ok = false;
        try {
            android.media.MediaCodecList list = new android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if ("video/hevc".equalsIgnoreCase(type)) {
                        ok = true;
                        break;
                    }
                }
                if (ok) break;
            }
        } catch (Exception ignored) {
        }
        hevcSupported = ok;
        return ok;
    }

    private void updateQualityButton() {
        btnQuality.setText("画质 · " + qualityName(currentQn));
    }

    private String qualityName(int q) {
        if (supportFormats != null) {
            for (int i = 0; i < supportFormats.length(); i++) {
                JSONObject o = supportFormats.optJSONObject(i);
                if (o != null && o.optInt("quality") == q) {
                    String n = o.optString("new_description", "");
                    if (n.isEmpty()) n = o.optString("display_desc", "");
                    if (!n.isEmpty()) return n;
                }
            }
        }
        switch (q) {
            case 127: return "8K";
            case 126: return "杜比视界";
            case 125: return "HDR";
            case 120: return "4K";
            case 116: return "1080P60";
            case 112: return "1080P+";
            case 80: return "1080P";
            case 74: return "720P60";
            case 64: return "720P";
            case 32: return "480P";
            case 16: return "360P";
            default: return "自动";
        }
    }

    private void updateProgress() {
        if (player == null) return;
        long dur = player.getDuration();
        long pos = player.getCurrentPosition();
        if (pos < 0) pos = 0;
        lastPos = pos;
        if (danmakuView != null && danmakuOn) {
            danmakuView.setPosition(pos, player.isPlaying());
        }
        if (player.isPlaying()) {
            reportProgress();
        }
        if (dur > 0 && dur != C.TIME_UNSET) {
            progressBar.setProgress((int) (pos * 1000 / dur));
            timeText.setText(Util.clock(pos) + " / " + Util.clock(dur));
        } else {
            timeText.setText(Util.clock(pos) + " / 00:00");
        }
    }

    private void showLoading(String msg) {
        loadLayer.setVisibility(View.VISIBLE);
        loadSpinner.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.GONE);
        loadText.setText(msg);
        if (!panelOpen) root.requestFocus();
    }

    private void hideLoading() {
        loadLayer.setVisibility(View.GONE);
    }

    private void showError(String msg) {
        closePanel();
        loadLayer.setVisibility(View.VISIBLE);
        loadSpinner.setVisibility(View.GONE);
        loadText.setText(msg);
        retryButton.setVisibility(View.VISIBLE);
        retryButton.requestFocus();
        bufferSpinner.setVisibility(View.GONE);
    }

    private void peekTopBar() {
        topBar.setVisibility(View.VISIBLE);
        topBar.animate().alpha(1f).setDuration(200).start();
        ui.postDelayed(() -> {
            if (!controlsVisible) {
                topBar.animate().alpha(0f).setDuration(300).withEndAction(() -> {
                    if (!controlsVisible) topBar.setVisibility(View.GONE);
                }).start();
            }
        }, 3200);
    }

    private void showControls(boolean focusQuality) {
        if (panelOpen) return;
        controlsVisible = true;
        bottomBar.setVisibility(View.VISIBLE);
        topBar.setVisibility(View.VISIBLE);
        bottomBar.animate().alpha(1f).setDuration(150).start();
        topBar.animate().alpha(1f).setDuration(150).start();
        if (focusQuality) {
            btnQuality.requestFocus();
        } else if (btnParts.getVisibility() == View.VISIBLE) {
            btnParts.requestFocus();
        } else {
            btnQuality.requestFocus();
        }
        resetHide();
    }

    private void hideControls() {
        if (!controlsVisible) return;
        controlsVisible = false;
        View focus = getCurrentFocus();
        if (focus == btnQuality || focus == btnDanmaku || focus == btnParts) root.requestFocus();
        bottomBar.animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (!controlsVisible) bottomBar.setVisibility(View.GONE);
        }).start();
        topBar.animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (!controlsVisible) topBar.setVisibility(View.GONE);
        }).start();
        ui.removeCallbacks(hideRunnable);
    }

    private void resetHide() {
        ui.removeCallbacks(hideRunnable);
        if (controlsVisible && !panelOpen) {
            ui.postDelayed(hideRunnable, 6000);
        }
    }

    private void toggleDanmaku() {
        danmakuOn = !danmakuOn;
        Prefs.put("danmaku", danmakuOn ? "1" : "0");
        danmakuView.setEnabledDanmaku(danmakuOn);
        btnDanmaku.setText(danmakuOn ? "弹幕开" : "弹幕关");
        if (danmakuOn && player != null) {
            danmakuView.setPosition(Math.max(0, player.getCurrentPosition()), player.isPlaying());
        }
        showToast(danmakuOn ? "弹幕已开启" : "弹幕已关闭");
        resetHide();
    }

    private void loadDanmaku(String forCid) {
        if (forCid == null || forCid.isEmpty() || forCid.equals(danmakuCid)) return;
        danmakuCid = forCid;
        io.execute(() -> {
            try {
                final List<DanmakuItem> list = Api.danmaku(forCid);
                ui.post(() -> {
                    if (!forCid.equals(danmakuCid) || danmakuView == null) return;
                    danmakuView.setDanmaku(list);
                    if (player != null) {
                        danmakuView.setPosition(Math.max(0, player.getCurrentPosition()), player.isPlaying());
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void togglePlay() {
        if (player == null) return;
        if (player.isPlaying()) {
            player.pause();
            savePosition();
            showToast("已暂停");
        } else {
            if (player.getPlaybackState() == Player.STATE_ENDED) player.seekTo(0);
            player.play();
            showToast("播放");
        }
    }

    private void startSeek(long deltaMs) {
        if (player == null) return;
        long dur = player.getDuration();
        if (dur <= 0 || dur == C.TIME_UNSET) return;
        if (!seekActive) {
            seekBaseMs = player.getCurrentPosition();
            pendingSeekMs = seekBaseMs;
            seekActive = true;
        }
        pendingSeekMs += deltaMs;
        if (pendingSeekMs < 0) pendingSeekMs = 0;
        if (pendingSeekMs > dur - 800) pendingSeekMs = Math.max(0, dur - 800);
        seekLastDelta = pendingSeekMs - seekBaseMs;
        updateSeekUi(dur);
        seekLayer.setVisibility(View.VISIBLE);
        seekLayer.animate().cancel();
        seekLayer.setAlpha(1f);
        ui.removeCallbacks(commitSeekRunnable);
        ui.postDelayed(commitSeekRunnable, 650);
    }

    private void updateSeekUi(long dur) {
        seekBig.setText(Util.clock(pendingSeekMs));
        seekTotal.setText("/ " + Util.clock(dur));
        seekBar.setProgress((int) Math.min(1000, pendingSeekMs * 1000 / Math.max(1, dur)));
        long d = seekLastDelta;
        seekHint.setText((d >= 0 ? "快进 " : "快退 ") + Math.abs(d) / 1000 + " 秒");
        seekHint.setTextColor(d >= 0 ? Util.COLOR_PINK : Util.COLOR_BLUE);
    }

    private void hideSeek() {
        seekActive = false;
        ui.removeCallbacks(commitSeekRunnable);
        if (seekLayer != null) seekLayer.setVisibility(View.GONE);
    }

    private void showToast(String msg) {
        toastText.animate().cancel();
        toastText.setText(msg);
        toastText.setAlpha(1f);
        toastText.animate().alpha(0f).setStartDelay(900).setDuration(300).start();
    }

    private void reportProgress() {
        if (aid <= 0 || cid.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (now - lastReportAt < 15000) return;
        lastReportAt = now;
        final long a = aid;
        final String c = cid;
        final long sec = Math.max(0, lastPos / 1000);
        io.execute(() -> {
            try {
                Api.reportHistory(a, c, sec);
            } catch (Exception ignored) {
            }
        });
    }

    private void savePosition() {
        if (player == null || cid.isEmpty()) return;
        long p = player.getCurrentPosition();
        if (p > 3000) Prefs.putInt("pos_" + bvid + "_" + cid, (int) p);
        reportProgress();
    }

    private void openPanel(boolean quality) {
        panelOpen = true;
        panelIsQuality = quality;
        panelTitle.setText(quality ? "选择画质" : "选择分P");
        panelList.removeAllViews();
        panelLayer.setVisibility(View.VISIBLE);
        panelLayer.setAlpha(0f);
        panelLayer.animate().alpha(1f).setDuration(150).start();

        TextView firstFocus = null;
        if (quality) {
            JSONArray sf = supportFormats;
            if (sf != null && sf.length() > 0) {
                for (int i = 0; i < sf.length(); i++) {
                    JSONObject o = sf.optJSONObject(i);
                    if (o == null) continue;
                    final int q = o.optInt("quality", 0);
                    String name = o.optString("new_description", "");
                    if (name.isEmpty()) name = qualityName(q);
                    boolean needVip = o.optInt("need_vip", 0) == 1;
                    String label = name + (needVip && !isVip() ? "（大会员）" : "") + (q == currentQn ? "   ✓" : "");
                    TextView row = panelRow(label, q == currentQn, () -> {
                        if (q == currentQn) {
                            closePanel();
                            return;
                        }
                        if (needVip && !isVip()) {
                            showToast("该画质需要大会员");
                            return;
                        }
                        Prefs.putInt("quality", q);
                        targetQn = q;
                        closePanel();
                        loadMedia(q, Math.max(player.getCurrentPosition(), 0));
                    });
                    panelList.addView(row);
                    if (q == currentQn) firstFocus = row;
                }
            } else {
                int[] qs = {127, 120, 116, 80, 64, 32};
                for (int q : qs) {
                    final int qq = q;
                    TextView row = panelRow(qualityName(q), q == currentQn, () -> {
                        closePanel();
                        loadMedia(qq, Math.max(player.getCurrentPosition(), 0));
                    });
                    panelList.addView(row);
                    if (q == currentQn) firstFocus = row;
                }
            }
        } else {
            for (int i = 0; i < pages.size(); i++) {
                final int idx = i;
                PageItem p = pages.get(i);
                String label = "P" + p.page + "  " + p.part;
                if (p.duration > 0) label += "  (" + Util.duration(p.duration) + ")";
                TextView row = panelRow(label, i == pageIndex, () -> {
                    if (idx == pageIndex) {
                        closePanel();
                        return;
                    }
                    closePanel();
                    pageIndex = idx;
                    cid = pages.get(idx).cid;
                    lastPos = 0;
                    loadMedia(targetQn, 0);
                });
                panelList.addView(row);
                if (i == pageIndex) firstFocus = row;
            }
        }

        int rows = panelList.getChildCount();
        int height = Math.min(dp(80) + rows * dp(72) + dp(26), dp(620));
        ViewGroup.LayoutParams lp = panelCard.getLayoutParams();
        lp.height = height;
        panelCard.setLayoutParams(lp);

        if (firstFocus == null && rows > 0) firstFocus = (TextView) panelList.getChildAt(0);
        if (firstFocus != null) {
            final TextView f = firstFocus;
            ui.postDelayed(f::requestFocus, 60);
        }
    }

    private TextView panelRow(String label, boolean selected, Runnable action) {
        TextView row = Util.text(this, label, 16, selected ? Util.COLOR_PINK : Util.COLOR_ON_DARK, selected);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setBackground(selected ? Util.round(this, 0x33FB7299, 8) : Util.round(this, 0x00000000, 8));
        row.setOnFocusChangeListener((v, focused) -> row.setBackground(focused
                ? Util.roundStroke(this, 0xFF3A3B46, 8, Util.COLOR_PINK, 2)
                : (selected ? Util.round(this, 0x33FB7299, 8) : Util.round(this, 0x00000000, 8))));
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(2);
        row.setLayoutParams(lp);
        return row;
    }

    private void closePanel() {
        if (!panelOpen) return;
        panelOpen = false;
        panelLayer.setVisibility(View.GONE);
        root.requestFocus();
        resetHide();
    }

    private String msg(Exception e) {
        String m = e.getMessage();
        return m == null || m.isEmpty() ? "网络异常" : m;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int k = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (panelOpen) {
                if (k == KeyEvent.KEYCODE_BACK) {
                    closePanel();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
            if (loadLayer.getVisibility() == View.VISIBLE) {
                return super.dispatchKeyEvent(event);
            }

            View focus = getCurrentFocus();
            boolean inBar = focus == btnQuality || focus == btnDanmaku || focus == btnParts;

            switch (k) {
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (inBar) return super.dispatchKeyEvent(event);
                    togglePlay();
                    resetHide();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (inBar) return super.dispatchKeyEvent(event);
                    startSeek(-10000);
                    resetHide();
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (inBar) return super.dispatchKeyEvent(event);
                    startSeek(10000);
                    resetHide();
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    showControls(true);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    showControls(false);
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    togglePlay();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    startSeek(30000);
                    return true;
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    startSeek(-30000);
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    if (controlsVisible) {
                        hideControls();
                        return true;
                    }
                    break;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onVideoSizeChanged(VideoSize videoSize) {
        if (videoSize.width <= 0 || videoSize.height <= 0 || videoSize.pixelWidthHeightRatio <= 0) return;
        float aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height;
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int vw;
        int vh;
        if (aspect > (float) sw / sh) {
            vw = sw;
            vh = Math.max(1, (int) (sw / aspect));
        } else {
            vh = sh;
            vw = Math.max(1, (int) (sh * aspect));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(vw, vh);
        lp.gravity = Gravity.CENTER;
        videoTexture.setLayoutParams(lp);
    }

    @Override
    public void onPlaybackStateChanged(int playbackState) {
        if (playbackState == Player.STATE_BUFFERING) {
            if (loadLayer.getVisibility() != View.VISIBLE) {
                bufferSpinner.setVisibility(View.VISIBLE);
            }
        } else {
            bufferSpinner.setVisibility(View.GONE);
        }
        if (playbackState == Player.STATE_READY) {
            hideLoading();
            updateQualityButton();
            updateProgress();
        }
        if (playbackState == Player.STATE_ENDED) {
            savePosition();
            showControls(true);
            showToast("播放结束");
        }
    }

    @Override
    public void onPlayerError(PlaybackException error) {
        Log.e(TAG, "playback error code=" + error.errorCode, error);
        bufferSpinner.setVisibility(View.GONE);
        long pos = Math.max(lastPos, 0);
        if (errorStage == 0) {
            errorStage = 1;
            showToast("播放异常，尝试 1080P 兼容模式…");
            startPlayInternal(80, pos);
        } else if (errorStage == 1) {
            errorStage = 2;
            showToast("尝试兼容播放模式…");
            loadProgressive(pos);
        } else {
            showError("播放失败（" + error.getErrorCodeName() + "）");
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null && player.isPlaying()) {
            player.pause();
        }
        savePosition();
    }

    @Override
    protected void onStop() {
        super.onStop();
        savePosition();
    }

    @Override
    protected void onStart() {
        super.onStart();
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    @Override
    protected void onDestroy() {
        savePosition();
        ui.removeCallbacksAndMessages(null);
        io.shutdownNow();
        probePool.shutdownNow();
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
