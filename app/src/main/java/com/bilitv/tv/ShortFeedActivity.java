package com.bilitv.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class ShortFeedActivity extends Activity implements Player.Listener {
    private static final String[] CATEGORIES = {"猫", "萌宠", "美食", "风景", "手工", "旅行", "科普", "搞笑", "生活", "音乐", "绘画", "摄影"};
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final ExecutorService pageIo = Executors.newFixedThreadPool(3);
    private final Map<String, Integer> catPage = new HashMap<>();
    private final Deque<String> recentCats = new ArrayDeque<>();
    private final Random random = new Random();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<ShortVideo> items = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();

    private FrameLayout root;
    private FrameLayout videoFrame;
    private TextureView videoTexture;
    private DanmakuView danmakuView;
    private ExoPlayer player;

    private TextView titleView;
    private TextView authorView;
    private TextView statsView;
    private TextView indexView;
    private TextView toastView;
    private TextView loadingText;
    private LinearLayout loadingLayer;
    private ProgressBar spinner;
    private ProgressBar progress;

    private int index = -1;
    private int page = 1;
    private int loadGen;
    private long lastSwitch;
    private boolean loadingFeed;
    private long lastToastAt;
    private boolean destroyed;
    private boolean pendingNext;
    private int emptyRetries;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildUi();
        setupPlayer();
        page = 1 + random.nextInt(8);
        loadPage(page);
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
        danmakuView.setFocusable(false);
        danmakuView.setClickable(false);
        danmakuView.setEnabledDanmaku(!"0".equals(Prefs.get("danmaku", "1")));
        danmakuView.setArea(0.45f);
        danmakuView.setTextScale(Util.danmakuScale());
        root.addView(danmakuView, new FrameLayout.LayoutParams(-1, -1));

        GradientDrawable shade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xD9000000});
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.BOTTOM);
        bottom.setBackground(shade);
        bottom.setPadding(dp(48), dp(40), dp(48), dp(24));
        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(-1, dp(270), Gravity.BOTTOM);
        root.addView(bottom, bottomLp);

        LinearLayout authorRow = new LinearLayout(this);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);
        bottom.addView(authorRow);

        TextView at = Util.text(this, "@", 16, Util.COLOR_PINK, true);
        authorRow.addView(at);
        authorView = Util.text(this, "", 15, Color.WHITE, true);
        LinearLayout.LayoutParams authorLp = new LinearLayout.LayoutParams(-2, -2);
        authorLp.leftMargin = dp(4);
        authorRow.addView(authorView, authorLp);

        titleView = Util.text(this, "", 21, Color.WHITE, true);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(10);
        bottom.addView(titleView, titleLp);

        statsView = Util.text(this, "", 12, 0xFFC9CBD2, false);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(-1, -2);
        statsLp.topMargin = dp(8);
        bottom.addView(statsView, statsLp);

        TextView hint = Util.text(this, "↑↓ 无限切换视频    OK 播放/暂停    ←→ 快进    MENU 详情    返回退出",
                11, 0xFF9A9CA6, false);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dp(10);
        bottom.addView(hint, hintLp);

        // top badges
        TextView badge = Util.text(this, "刷视频", 12, 0xFFFFFFFF, true);
        badge.setPadding(dp(12), dp(4), dp(12), dp(4));
        badge.setBackground(Util.round(this, Util.COLOR_PINK, 7));
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(-2, -2);
        badgeLp.leftMargin = dp(44);
        badgeLp.topMargin = dp(30);
        root.addView(badge, badgeLp);

        indexView = Util.text(this, "", 13, 0xFFE6E8EF, false);
        indexView.setPadding(dp(10), dp(4), dp(10), dp(4));
        indexView.setBackground(Util.round(this, 0xCC000000, 6));
        indexView.setShadowLayer(4, 0, 1, 0xFF000000);
        FrameLayout.LayoutParams indexLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        indexLp.rightMargin = dp(44);
        indexLp.topMargin = dp(34);
        root.addView(indexView, indexLp);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Util.COLOR_PINK));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x55FFFFFF));
        FrameLayout.LayoutParams progressLp = new FrameLayout.LayoutParams(-1, dp(3), Gravity.BOTTOM);
        root.addView(progress, progressLp);

        toastView = Util.text(this, "", 14, Color.WHITE, true);
        toastView.setGravity(Gravity.CENTER);
        toastView.setBackground(Util.round(this, 0xCC000000, 9));
        toastView.setPadding(dp(20), dp(8), dp(20), dp(8));
        toastView.setAlpha(0f);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        toastLp.bottomMargin = dp(160);
        root.addView(toastView, toastLp);

        loadingLayer = new LinearLayout(this);
        loadingLayer.setOrientation(LinearLayout.VERTICAL);
        loadingLayer.setGravity(Gravity.CENTER_HORIZONTAL);
        loadingLayer.setBackgroundColor(0x99000000);
        loadingLayer.setMinimumWidth(dp(300));
        spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        loadingLayer.addView(spinner, new LinearLayout.LayoutParams(dp(44), dp(44)));
        loadingText = Util.text(this, "正在加载竖屏视频…", 14, 0xFFFFFFFF, false);
        loadingText.setGravity(Gravity.CENTER);
        loadingText.setPadding(0, dp(14), 0, 0);
        loadingLayer.addView(loadingText);
        FrameLayout.LayoutParams loadingLp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        root.addView(loadingLayer, loadingLp);

        setContentView(root);
        root.requestFocus();
    }

    private void setupPlayer() {
        player = new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build(), true);
        player.setWakeMode(C.WAKE_MODE_LOCAL);
        player.setVideoTextureView(videoTexture);
        player.addListener(this);
        ui.post(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            ui.postDelayed(this, 500);
        }
    };

    private void updateProgress() {
        if (player == null) return;
        long dur = player.getDuration();
        long pos = player.getCurrentPosition();
        if (dur > 0 && dur != C.TIME_UNSET) {
            progress.setProgress((int) (pos * 1000 / dur));
        }
        if (danmakuView != null) {
            danmakuView.setPosition(pos, player.isPlaying());
        }
    }

    private void prefetchIfNeeded() {
        if (!loadingFeed && page > 0 && index >= items.size() - 3) {
            loadPage(page);
        }
    }

    private List<String> pickCategories(int n) {
        List<String> pool = new ArrayList<>(Arrays.asList(CATEGORIES));
        pool.removeAll(recentCats);
        Collections.shuffle(pool, random);
        List<String> picked = new ArrayList<>(pool.subList(0, Math.min(n, pool.size())));
        for (String c : picked) {
            recentCats.addLast(c);
            while (recentCats.size() > 6) recentCats.removeFirst();
        }
        return picked;
    }

    private List<ShortVideo> interleave(List<ShortVideo> input) {
        List<ShortVideo> pool = new ArrayList<>(input);
        Collections.shuffle(pool, random);
        List<ShortVideo> out = new ArrayList<>();
        String last = "";
        while (!pool.isEmpty()) {
            int pick = 0;
            for (int i = 0; i < pool.size(); i++) {
                if (!pool.get(i).category.equals(last)) {
                    pick = i;
                    break;
                }
            }
            ShortVideo v = pool.remove(pick);
            out.add(v);
            last = v.category;
        }
        return out;
    }

    private void loadPage(int p) {
        if (loadingFeed) return;
        loadingFeed = true;
        if (items.isEmpty()) showLoading("正在加载视频…");
        final int forPage = p;
        io.execute(() -> {
            List<ShortVideo> list = null;
            String error = null;
            try {
                list = Api.shortFeed(forPage);
                if (list != null) Collections.shuffle(list);
            } catch (Exception e) {
                error = e.getMessage();
            }
            final List<ShortVideo> result = list;
            final String err = error;
            ui.post(() -> {
                if (destroyed || isFinishing()) return;
                loadingFeed = false;
                if (result == null || result.isEmpty()) {
                    page = forPage + 1;
                    if (emptyRetries < 3) {
                        emptyRetries++;
                        loadPage(forPage + 1);
                        return;
                    }
                    emptyRetries = 0;
                    if (items.isEmpty()) {
                        showError("没有找到视频" + (err == null ? "" : "：" + err));
                    } else {
                        toast("暂时没有更多，继续下滑重试");
                        hideLoading();
                    }
                    return;
                }
                emptyRetries = 0;
                page = forPage + 1;
                int oldSize = items.size();
                for (ShortVideo v : result) {
                    if (seen.add(v.bvid)) items.add(v);
                }
                if (index < 0) {
                    playIndex(0);
                } else {
                    hideLoading();
                    indexView.setText("第 " + (index + 1) + " 个");
                    if (pendingNext && items.size() > oldSize) {
                        pendingNext = false;
                        playIndex(oldSize);
                    } else {
                        prefetchIfNeeded();
                    }
                }
            });
        });
    }

    private void playIndex(int i) {
        if (destroyed || isFinishing() || isDestroyed() || player == null) return;
        if (i < 0) i = 0;
        if (items.isEmpty()) return;
        if (i >= items.size()) {
            pendingNext = true;
            loadPage(page);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastSwitch < 600 && i != 0) return;
        lastSwitch = now;

        index = i;
        final ShortVideo v = items.get(i);
        Log.i("BiliTV", "short play " + v.bvid + " cid=" + v.cid + " cat=" + v.category);
        indexView.setText("第 " + (i + 1) + " 个");
        authorView.setText(v.owner);
        titleView.setText(v.title);
        statsView.setText(Util.views(v.views) + "播放  ·  " + Util.duration(v.duration));
        danmakuView.setDanmaku(new ArrayList<>());
        loadDanmaku(v.cid);
        showLoading("正在解析视频…");
        prefetchIfNeeded();

        final int gen = ++loadGen;
        player.stop();
        player.clearMediaItems();
        io.execute(() -> {
            JSONObject data = null;
            try {
                data = Api.playurl(v.bvid, v.cid, 80);
            } catch (Exception ignored) {
            }
            if (data != null) {
                JSONObject dash = data.optJSONObject("dash");
                if (dash != null) {
                    JSONObject video = pickVideo(dash);
                    JSONObject audio = pickAudio(dash);
                    if (video != null && audio != null) {
                        try {
                            String xml = MpdBuilder.build(dash, video, pickedUrl(video), audio, pickedUrl(audio));
                            if (xml != null) {
                                File f = new File(getCacheDir(), "short_stream.mpd");
                                try (FileOutputStream fo = new FileOutputStream(f)) {
                                    fo.write(xml.getBytes(StandardCharsets.UTF_8));
                                }
                                ui.post(() -> {
                                    if (gen != loadGen) return;
                                    playDash(f);
                                });
                                return;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            // progressive fallback
            try {
                JSONObject p = Api.playurlProgressive(v.bvid, v.cid, 64);
                JSONArray durl = p.optJSONArray("durl");
                if (durl == null || durl.length() == 0) throw new Exception("no url");
                String u = durl.getJSONObject(0).optString("url");
                if (u.isEmpty() || !probeUrl(u)) throw new Exception("no cdn");
                ui.post(() -> {
                    if (gen != loadGen) return;
                    playProgressive(u);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (gen != loadGen) return;
                    toast("解析失败，自动下一个");
                    ui.postDelayed(() -> playIndex(index + 1), 800);
                });
            }
        });
    }

    private void loadDanmaku(final String cid) {
        if (cid == null || cid.isEmpty()) return;
        io.execute(() -> {
            try {
                final List<DanmakuItem> list = Api.danmaku(cid);
                ui.post(() -> {
                    if (destroyed || player == null || index < 0 || index >= items.size()) return;
                    if (!items.get(index).cid.equals(cid)) return;
                    danmakuView.setDanmaku(list);
                    danmakuView.setPosition(Math.max(0, player.getCurrentPosition()), player.isPlaying());
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void playDash(File file) {
        if (destroyed || isFinishing() || player == null) return;
        try {
            MediaSource ms = new DashMediaSource.Factory(dataSourceFactory())
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(file)));
            player.setMediaSource(ms);
            player.prepare();
            player.play();
            hideLoading();
            updateProgress();
        } catch (Exception e) {
            toast("播放器错误");
            ui.postDelayed(() -> playIndex(index + 1), 800);
        }
    }

    private void playProgressive(String url) {
        if (destroyed || isFinishing() || player == null) return;
        try {
            MediaSource ms = new ProgressiveMediaSource.Factory(dataSourceFactory())
                    .createMediaSource(MediaItem.fromUri(url));
            player.setMediaSource(ms);
            player.prepare();
            player.play();
            hideLoading();
            updateProgress();
        } catch (Exception e) {
            ui.postDelayed(() -> playIndex(index + 1), 800);
        }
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

    private JSONObject pickVideo(JSONObject dash) {
        JSONArray arr = dash.optJSONArray("video");
        if (arr == null) return null;
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optInt("codecid", 7) != 7) continue;
            if (o.optInt("id", 0) > 80) continue;
            list.add(o);
        }
        if (list.isEmpty()) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) list.add(o);
            }
        }
        Collections.sort(list, (a, b) -> b.optInt("id", 0) - a.optInt("id", 0));
        for (JSONObject o : list) {
            String u = probeRep(o);
            if (u != null) return withUrl(o, u);
        }
        return null;
    }

    private JSONObject withUrl(JSONObject rep, String url) {
        try {
            rep.put("_picked_url", url);
        } catch (Exception ignored) {
        }
        return rep;
    }

    private String pickedUrl(JSONObject rep) {
        return rep.optString("_picked_url", "");
    }

    private JSONObject pickAudio(JSONObject dash) {
        JSONArray arr = dash.optJSONArray("audio");
        if (arr == null) return null;
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) list.add(o);
        }
        Collections.sort(list, (a, b) -> b.optInt("bandwidth", 0) - a.optInt("bandwidth", 0));
        for (JSONObject o : list) {
            String u = probeRep(o);
            if (u != null) return withUrl(o, u);
        }
        return null;
    }

    private String probeRep(JSONObject rep) {
        List<String> urls = new ArrayList<>();
        String base = rep.optString("baseUrl", "");
        if (!base.isEmpty()) urls.add(base);
        JSONArray backups = rep.optJSONArray("backupUrl");
        if (backups != null) {
            for (int i = 0; i < backups.length(); i++) {
                String u = backups.optString(i, "");
                if (!u.isEmpty()) urls.add(u);
            }
        }
        for (int i = 0; i < Math.min(urls.size(), 5); i++) {
            if (probeUrl(urls.get(i))) return urls.get(i);
        }
        return null;
    }

    private boolean probeUrl(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(5000);
            c.setRequestProperty("User-Agent", Api.UA);
            c.setRequestProperty("Referer", Api.REFERER);
            String cookie = Prefs.cookieHeader();
            if (!cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
            c.setRequestProperty("Range", "bytes=0-1023");
            int code = c.getResponseCode();
            return code == 200 || code == 206;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void showLoading(String msg) {
        loadingText.setText(msg);
        spinner.setVisibility(View.VISIBLE);
        loadingLayer.setVisibility(View.VISIBLE);
    }

    private void hideLoading() {
        loadingLayer.setVisibility(View.GONE);
    }

    private void showError(String msg) {
        spinner.setVisibility(View.GONE);
        loadingText.setText(msg + "\n按返回键退出");
        loadingLayer.setVisibility(View.VISIBLE);
    }

    private void toast(String msg) {
        long now = System.currentTimeMillis();
        if (now - lastToastAt < 300) return;
        lastToastAt = now;
        toastView.animate().cancel();
        toastView.setText(msg);
        toastView.setAlpha(1f);
        toastView.animate().alpha(0f).setStartDelay(900).setDuration(250).start();
    }

    private void togglePlay() {
        if (player.isPlaying()) {
            player.pause();
            toast("已暂停");
        } else {
            player.play();
            toast("播放");
        }
    }

    private void seekBy(long delta) {
        long dur = player.getDuration();
        if (dur <= 0 || dur == C.TIME_UNSET) return;
        long to = Math.max(0, Math.min(dur - 500, player.getCurrentPosition() + delta));
        player.seekTo(to);
        toast((delta > 0 ? "快进 " : "快退 ") + Math.abs(delta) / 1000 + " 秒");
    }

    private void openDetail() {
        if (index < 0 || index >= items.size()) return;
        ShortVideo v = items.get(index);
        Intent i = new Intent(this, DetailActivity.class);
        i.putExtra("bvid", v.bvid);
        startActivity(i);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    playIndex(index - 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    playIndex(index + 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    togglePlay();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    seekBy(-5000);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    seekBy(5000);
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    openDetail();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    togglePlay();
                    return true;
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
        if (destroyed || player == null) return;
        if (playbackState == Player.STATE_READY) {
            hideLoading();
        } else if (playbackState == Player.STATE_ENDED) {
            ui.postDelayed(() -> playIndex(index + 1), 400);
        }
    }

    @Override
    public void onPlayerError(PlaybackException error) {
        if (destroyed) return;
        Log.e("BiliTV", "short player error", error);
        toast("播放失败，自动下一个");
        ui.postDelayed(() -> playIndex(index + 1), 900);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null && player.isPlaying()) player.pause();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ui.removeCallbacksAndMessages(null);
        io.shutdownNow();
        pageIo.shutdownNow();
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
