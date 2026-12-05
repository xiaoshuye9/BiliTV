package com.bilitv.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private final ExecutorService feedPool = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<VideoItem> items = new ArrayList<>();

    private LinearLayout content;
    private FrameLayout overlay;
    private TextView overlayText;
    private TextView retryButton;
    private ProgressBar overlaySpinner;
    private TextView userText;
    private TextView vipBadge;
    private CircleImageView avatar;
    private TextView feedRec;
    private TextView feedHot;
    private TextView feedRank;
    private int feed = 0;
    private final Random random = new Random();
    private int lastRecStart = 0;
    private int loadGen;
    private ScrollView scrollView;

    private int nextPage = 1;
    private boolean loading;
    private boolean hasMore = true;
    private View firstCard;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!Prefs.isLogin()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        buildUi();
        updateUser();
        loadUser();
        loadInitial();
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

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(44), 0, dp(44), 0);
        header.setBackground(Util.headerBg());

        ImageView logo = new ImageView(this);
        logo.setImageResource(Util.isDark() ? R.drawable.header_logo_dark : R.drawable.header_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("Bili TV");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(142), dp(44));
        header.addView(logo, logoLp);
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView searchBtn = Util.text(this, "搜索", 14, 0xFFFFFFFF, true);
        searchBtn.setGravity(Gravity.CENTER);
        searchBtn.setFocusable(true);
        searchBtn.setPadding(dp(22), dp(8), dp(22), dp(8));
        searchBtn.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2));
        searchBtn.setOnFocusChangeListener((v, focused) -> searchBtn.setBackground(focused
                ? Util.roundStroke(this, Util.COLOR_PINK, 8, 0xFFFFFFFF, 2)
                : Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2)));
        searchBtn.setOnClickListener(v -> {
            android.util.Log.i("BiliTV", "open search");
            startActivity(new Intent(this, SearchActivity.class));
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-2, -2);
        searchLp.rightMargin = dp(14);
        header.addView(searchBtn, searchLp);

        TextView refreshBtn = Util.text(this, "刷新", 14, Util.COLOR_TEXT, false);
        refreshBtn.setGravity(Gravity.CENTER);
        refreshBtn.setFocusable(true);
        refreshBtn.setPadding(dp(20), dp(8), dp(20), dp(8));
        refreshBtn.setBackground(Util.roundStroke(this, Util.COLOR_BUTTON_BG, 8, Util.COLOR_BUTTON_STROKE, 1));
        refreshBtn.setOnFocusChangeListener((v, focused) -> refreshBtn.setBackground(focused
                ? Util.roundStroke(this, Util.COLOR_PINK, 8, 0xFFFFFFFF, 2)
                : Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2)));
        refreshBtn.setOnClickListener(v -> refreshAll());
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(-2, -2);
        refreshLp.rightMargin = dp(18);
        header.addView(refreshBtn, refreshLp);

        LinearLayout userBox = new LinearLayout(this);
        userBox.setOrientation(LinearLayout.HORIZONTAL);
        userBox.setGravity(Gravity.CENTER_VERTICAL);
        userBox.setFocusable(true);
        userBox.setClickable(true);
        userBox.setPadding(dp(6), dp(4), dp(10), dp(4));
        userBox.setBackground(Util.round(this, 0x00000000, 10));
        userBox.setOnClickListener(v -> startActivity(new Intent(this, MineActivity.class)));
        userBox.setOnFocusChangeListener((v, focused) -> userBox.setBackground(focused
                ? Util.roundStroke(this, 0x22FB7299, 10, Util.COLOR_PINK, 2)
                : Util.round(this, 0x00000000, 10)));
        header.addView(userBox);

        avatar = new CircleImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        avatarLp.rightMargin = dp(10);
        userBox.addView(avatar, avatarLp);

        userText = Util.text(this, "", 14, Util.COLOR_TEXT, false);
        userBox.addView(userText);

        vipBadge = Util.text(this, "大会员", 10, 0xFFFFFFFF, true);
        vipBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
        vipBadge.setBackground(Util.round(this, Util.COLOR_PINK, 5));
        vipBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams vipLp = new LinearLayout.LayoutParams(-2, -2);
        vipLp.leftMargin = dp(8);
        userBox.addView(vipBadge, vipLp);

        page.addView(header, new LinearLayout.LayoutParams(-1, dp(92)));

        View divider = new View(this);
        divider.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Util.COLOR_PINK, Util.COLOR_BLUE}));
        page.addView(divider, new LinearLayout.LayoutParams(-1, dp(2)));

        LinearLayout feedTabs = new LinearLayout(this);
        feedTabs.setOrientation(LinearLayout.HORIZONTAL);
        feedTabs.setGravity(Gravity.CENTER_VERTICAL);
        feedTabs.setPadding(dp(44), 0, dp(44), 0);
        page.addView(feedTabs, new LinearLayout.LayoutParams(-1, dp(54)));

        feedRec = makeFeedTab("推荐");
        feedRec.setOnClickListener(v -> selectFeed(0));
        feedTabs.addView(feedRec);

        feedHot = makeFeedTab("热门");
        feedHot.setOnClickListener(v -> selectFeed(1));
        LinearLayout.LayoutParams hotLp = new LinearLayout.LayoutParams(-2, -2);
        hotLp.leftMargin = dp(12);
        feedTabs.addView(feedHot, hotLp);

        feedRank = makeFeedTab("排行榜");
        feedRank.setOnClickListener(v -> selectFeed(2));
        LinearLayout.LayoutParams rankLp = new LinearLayout.LayoutParams(-2, -2);
        rankLp.leftMargin = dp(12);
        feedTabs.addView(feedRank, rankLp);

        TextView feedShort = makeFeedTab("刷视频");
        feedShort.setOnClickListener(v -> startActivity(new Intent(this, ShortFeedActivity.class)));
        feedShort.setOnFocusChangeListener((v, focused) -> feedShort.setBackground(focused
                ? Util.roundStroke(this, 0x22FB7299, 9, Util.COLOR_PINK, 2)
                : Util.round(this, 0x00000000, 9)));
        LinearLayout.LayoutParams shortLp = new LinearLayout.LayoutParams(-2, -2);
        shortLp.leftMargin = dp(12);
        feedTabs.addView(feedShort, shortLp);
        updateFeedTabs();

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);
        scrollView.setVerticalScrollBarEnabled(false);
        page.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1f));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(44), dp(18), dp(44), dp(48));
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scrollView.addView(content, new ScrollView.LayoutParams(-1, -2));

        // Overlay (loading / errors)
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Util.COLOR_OVERLAY);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setMinimumWidth(dp(320));
        overlaySpinner = new ProgressBar(this);
        overlaySpinner.setIndeterminate(true);
        box.addView(overlaySpinner, new LinearLayout.LayoutParams(dp(42), dp(42)));

        overlayText = Util.text(this, "正在加载推荐…", 16, Util.COLOR_TEXT_DIM, false);
        overlayText.setGravity(Gravity.CENTER);
        overlayText.setPadding(0, dp(18), 0, 0);
        box.addView(overlayText);

        retryButton = Util.text(this, "重试", 16, 0xFFFFFFFF, true);
        retryButton.setGravity(Gravity.CENTER);
        retryButton.setFocusable(true);
        retryButton.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2));
        retryButton.setPadding(dp(34), dp(10), dp(34), dp(10));
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(22);
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> {
            if (items.isEmpty()) loadInitial();
            else loadMore();
        });
        box.addView(retryButton, retryLp);

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        overlay.addView(box, boxLp);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
    }

    private void updateUser() {
        String uname = Prefs.get("uname", "");
        userText.setText(uname.isEmpty() ? "已登录" : uname);
        boolean vip = "1".equals(Prefs.get("vip", "0"));
        vipBadge.setVisibility(vip ? View.VISIBLE : View.GONE);
        String face = Prefs.get("face", "");
        if (!face.isEmpty()) {
            ImageLoader.load(face, avatar, dp(120), dp(120));
        }
    }

    private void loadUser() {
        io.execute(() -> {
            try {
                JSONObject r = Api.nav();
                JSONObject d = r.optJSONObject("data");
                if (d != null && d.optBoolean("isLogin")) {
                    Prefs.put("uname", d.optString("uname"));
                    Prefs.put("face", d.optString("face", ""));
                    Prefs.put("mid", d.optString("mid", ""));
                    Prefs.put("vip", d.optInt("vipStatus") == 1 ? "1" : "0");
                    JSONObject level = d.optJSONObject("level_info");
                    if (level != null) Prefs.put("level", String.valueOf(level.optInt("current_level", 0)));
                    ui.post(this::updateUser);
                }
            } catch (Exception ignored) {
            }
        });
    }

    private TextView makeFeedTab(String text) {
        TextView t = Util.text(this, text, 14, Util.COLOR_TEXT_DIM, false);
        t.setFocusable(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20), dp(7), dp(20), dp(7));
        t.setBackground(Util.round(this, 0x00000000, 9));
        return t;
    }

    private void updateFeedTabs() {
        if (feedHot == null) return;
        styleFeedTab(feedRec, feed == 0);
        styleFeedTab(feedHot, feed == 1);
        styleFeedTab(feedRank, feed == 2);
    }

    private void styleFeedTab(TextView t, boolean selected) {
        t.setTextColor(selected ? 0xFFFFFFFF : Util.COLOR_TEXT_DIM);
        t.setBackground(selected ? Util.round(this, Util.COLOR_PINK, 9) : Util.round(this, 0x00000000, 9));
        t.setOnFocusChangeListener((v, focused) -> t.setBackground(focused
                ? Util.roundStroke(this, selected ? Util.COLOR_PINK : 0x22FB7299, 9, Util.COLOR_PINK, 2)
                : (selected ? Util.round(this, Util.COLOR_PINK, 9) : Util.round(this, 0x00000000, 9))));
    }

    private void selectFeed(int f) {
        if (feed == f) return;
        feed = f;
        updateFeedTabs();
        loading = false;
        loadGen++;
        items.clear();
        content.removeAllViews();
        nextPage = 1;
        hasMore = true;
        loadInitial();
    }

    private void refreshAll() {
        loadUser();
        items.clear();
        content.removeAllViews();
        loading = false;
        loadGen++;
        nextPage = 1;
        hasMore = true;
        if (scrollView != null) scrollView.scrollTo(0, 0);
        loadInitial();
    }

    private void loadInitial() {
        if (loading) return;
        loading = true;
        final int gen = ++loadGen;
        final int which = feed;
        overlay.setVisibility(View.VISIBLE);
        overlaySpinner.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.GONE);
        overlayText.setText(which == 0 ? "正在加载推荐…" : which == 1 ? "正在加载热门视频…" : "正在加载排行榜…");

        io.execute(() -> {
            List<VideoItem> all = new ArrayList<>();
            String error = null;
            int next = 1;
            boolean more = true;
            if (which == 0) {
                // The personalized feed can be slow or unavailable on some TV
                // networks. Race it against the fast popular feed so the home
                // page never hangs on a spinner, and use whichever returns
                // first with content.
                final int idx = 1 + random.nextInt(30);
                ExecutorCompletionService<List<VideoItem>> ecs =
                        new ExecutorCompletionService<>(feedPool);
                ecs.submit(() -> {
                    Log.i("BiliTV", "recommend task start");
                    List<VideoItem> l = new ArrayList<>();
                    try {
                        l.addAll(Api.recommendHome(idx));
                    } catch (Exception e) {
                        Log.w("BiliTV", "recommend feed failed", e);
                    }
                    Log.i("BiliTV", "recommend feed size=" + l.size());
                    return l;
                });
                ecs.submit(() -> {
                    Log.i("BiliTV", "popular task start");
                    List<VideoItem> l = new ArrayList<>();
                    for (int p = 1; p <= 2; p++) {
                        try {
                            for (VideoItem v : Api.popular(p)) {
                                if (Api.safeTitle(v.title)) l.add(v);
                            }
                        } catch (Exception e) {
                            Log.w("BiliTV", "popular feed failed", e);
                        }
                    }
                    Log.i("BiliTV", "popular feed size=" + l.size());
                    return l;
                });
                long deadline = System.currentTimeMillis() + 6000;
                while (all.isEmpty() && System.currentTimeMillis() < deadline) {
                    Future<List<VideoItem>> f;
                    try {
                        f = ecs.poll(Math.max(1, deadline - System.currentTimeMillis()),
                                TimeUnit.MILLISECONDS);
                    } catch (InterruptedException e) {
                        break;
                    }
                    if (f == null) break;
                    try {
                        List<VideoItem> l = f.get();
                        if (l != null) all.addAll(l);
                    } catch (Exception ignored) {
                    }
                }
                next = 3;
                more = true;
            } else if (which == 1) {
                int start;
                do {
                    start = 1 + random.nextInt(10);
                } while (start == lastRecStart);
                lastRecStart = start;
                for (int p = start; p < start + 2; p++) {
                    try {
                        for (VideoItem v : Api.popular(p)) if (Api.safeTitle(v.title)) all.add(v);
                    } catch (Exception e) {
                        error = e.getMessage();
                        break;
                    }
                }
                next = start + 2;
            } else {
                try {
                    for (VideoItem v : Api.ranking()) if (Api.safeTitle(v.title)) all.add(v);
                    Collections.shuffle(all);
                } catch (Exception e) {
                    error = e.getMessage();
                }
                next = -1;
                more = false;
            }
            final List<VideoItem> result = all;
            final String err = error;
            final int nextValue = next;
            final boolean moreValue = more;
            ui.post(() -> {
                if (gen != loadGen) return;
                loading = false;
                if (result.isEmpty()) {
                    overlay.setVisibility(View.VISIBLE);
                    overlaySpinner.setVisibility(View.GONE);
                    overlayText.setText("加载失败：" + (err == null ? "网络异常" : err));
                    retryButton.setVisibility(View.VISIBLE);
                    retryButton.requestFocus();
                    return;
                }
                nextPage = nextValue;
                hasMore = moreValue;
                items.clear();
                content.removeAllViews();
                appendRows(result, true);
                overlay.setVisibility(View.GONE);
            });
        });
    }

    private void loadMore() {
        if (loading || !hasMore || feed == 2) return;
        loading = true;
        final int which = feed;
        final int page = nextPage;
        io.execute(() -> {
            List<VideoItem> list = new ArrayList<>();
            String err = null;
            try {
                for (VideoItem v : Api.popular(page)) {
                    if (Api.safeTitle(v.title)) list.add(v);
                }
            } catch (Exception e) {
                err = e.getMessage();
            }
            final List<VideoItem> result = list;
            final String error = err;
            ui.post(() -> {
                loading = false;
                if (feed != which) return;
                if (error != null) {
                    overlay.setVisibility(View.GONE);
                    toast("加载失败：" + error);
                    rebuildFooter();
                    return;
                }
                if (result.isEmpty()) {
                    hasMore = false;
                    overlay.setVisibility(View.GONE);
                    rebuildFooter();
                    return;
                }
                nextPage = page + 1;
                appendRows(result, false);
            });
        });
    }

    private void appendRows(List<VideoItem> list, boolean initial) {
        int start = items.size();
        items.addAll(list);

        // Remove old footer if present
        View oldFooter = content.findViewWithTag("footer");
        if (oldFooter != null) content.removeView(oldFooter);

        int columns = 5;
        int i = start;
        View firstNew = null;
        View firstNewRow = null;
        while (i < items.size()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(18);
            content.addView(row, rowLp);

            int end = Math.min(i + columns, items.size());
            for (int j = i; j < end; j++) {
                final VideoItem item = items.get(j);
                View card = Cards.make(this, item, () -> {
                    Intent intent = new Intent(this, DetailActivity.class);
                    intent.putExtra("bvid", item.bvid);
                    intent.putExtra("title", item.title);
                    startActivity(intent);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j < end - 1) lp.rightMargin = dp(16);
                row.addView(card, lp);
                if (firstNew == null) {
                    firstNew = card;
                    firstNewRow = row;
                }
            }
            for (int j = end; j < i + columns; j++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            i = end;
        }

        rebuildFooter();

        if (initial) {
            firstCard = firstNew;
            if (firstCard != null) {
                ui.postDelayed(() -> {
                    if (firstCard != null) firstCard.requestFocus();
                }, 120);
            }
        } else if (firstNew != null) {
            final View f = firstNew;
            final View rowView = firstNewRow;
            ui.postDelayed(() -> {
                f.requestFocus();
                scrollView.smoothScrollTo(0, Math.max(0, rowView.getTop() - dp(120)));
            }, 80);
        }
    }

    private void rebuildFooter() {
        View oldFooter = content.findViewWithTag("footer");
        if (oldFooter != null) content.removeView(oldFooter);

        if (!hasMore && items.isEmpty()) return;

        TextView footer = Util.text(this, hasMore ? "加载更多" : "— 已经到底啦 —", 15,
                hasMore ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM, false);
        footer.setGravity(Gravity.CENTER);
        footer.setTag("footer");
        footer.setPadding(0, dp(14), 0, dp(14));
        if (hasMore) {
            footer.setFocusable(true);
            footer.setBackground(Util.round(this, Util.COLOR_CARD, 10));
            footer.setOnFocusChangeListener((v, hasFocus) -> {
                footer.setBackground(hasFocus
                        ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 10, Util.COLOR_PINK, 2)
                        : Util.round(this, Util.COLOR_CARD, 10));
            });
            footer.setOnClickListener(v -> loadMore());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        content.addView(footer, lp);
    }

    private View makeCard(VideoItem v) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setClipToOutline(true);
        card.setBackground(Util.round(this, Util.COLOR_CARD, 12));

        FrameLayout imageBox = new FrameLayout(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(Util.COLOR_BUTTON_BG);
        imageBox.addView(image, new FrameLayout.LayoutParams(-1, -1));
        ImageLoader.load(v.pic, image, dp(420), dp(236));

        TextView dur = Util.text(this, Util.duration(v.duration), 11, 0xFFFFFFFF, false);
        dur.setBackground(Util.round(this, 0xB3000000, 4));
        dur.setPadding(dp(6), dp(2), dp(6), dp(2));
        FrameLayout.LayoutParams durLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        durLp.rightMargin = dp(8);
        durLp.bottomMargin = dp(8);
        imageBox.addView(dur, durLp);
        card.addView(imageBox, new LinearLayout.LayoutParams(-1, dp(126)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(10), dp(8), dp(10), dp(10));

        TextView title = Util.text(this, v.title, 14, Util.COLOR_TEXT, false);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(dp(2), 1f);
        info.addView(title, new LinearLayout.LayoutParams(-1, dp(40)));

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        TextView owner = Util.text(this, v.owner, 11, Util.COLOR_TEXT_DIM, false);
        owner.setSingleLine(true);
        owner.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(owner, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView views = Util.text(this, "▶ " + Util.views(v.views), 11, Util.COLOR_TEXT_DIM, false);
        meta.addView(views);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-1, -2);
        metaLp.topMargin = dp(5);
        info.addView(meta, metaLp);

        card.addView(info, new LinearLayout.LayoutParams(-1, -2));

        card.setOnFocusChangeListener((view, focused) -> {
            view.setBackground(focused
                    ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 12, Util.COLOR_PINK, 3)
                    : Util.round(this, Util.COLOR_CARD, 12));
            Util.focusScale(view, focused);
        });
        card.setOnClickListener(view -> {
            Intent intent = new Intent(this, DetailActivity.class);
            intent.putExtra("bvid", v.bvid);
            intent.putExtra("title", v.title);
            startActivity(intent);
        });
        return card;
    }

    private void toast(String msg) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
    }

    private boolean isInside(View child, View parent) {
        View v = child;
        while (v != null) {
            if (v == parent) return true;
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        return false;
    }

    private View firstFocusable(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.isFocusable()) return child;
            if (child instanceof ViewGroup) {
                View f = firstFocusable((ViewGroup) child);
                if (f != null) return f;
            }
        }
        return null;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            View focus = getCurrentFocus();
            if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP && focus != null && isInside(focus, content)) {
                (feed == 0 ? feedRec : feed == 1 ? feedHot : feedRank).requestFocus();
                return true;
            }
            if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN
                    && (focus == feedRec || focus == feedHot || focus == feedRank)) {
                View first = firstFocusable(content);
                if (first != null) {
                    first.requestFocus();
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            startActivity(new Intent(this, MineActivity.class));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void showAccountDialog() {
        String uname = Prefs.get("uname", "已登录");
        boolean vip = "1".equals(Prefs.get("vip", "0"));
        String msg = uname + (vip ? "（大会员）" : "") + "\n\n登录状态与手机账号同步";
        AlertDialog.Builder b = new AlertDialog.Builder(this, Util.dialogTheme());
        b.setTitle("账号");
        b.setMessage(msg);
        b.setPositiveButton("退出登录", (d, w) -> {
            Api.logout();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
        b.setNeutralButton("刷新推荐", (d, w) -> {
            items.clear();
            content.removeAllViews();
            nextPage = 1;
            hasMore = true;
            loadInitial();
        });
        b.setNegativeButton("关闭", null);
        b.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (avatar != null) updateUser();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
        feedPool.shutdownNow();
    }
}
