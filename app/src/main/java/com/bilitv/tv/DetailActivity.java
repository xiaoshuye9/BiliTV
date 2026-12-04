package com.bilitv.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DetailActivity extends Activity {
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private String bvid = "";
    private String title = "";
    private long aid;
    private long mid;
    private JSONObject viewData;
    private final List<PageItem> pages = new ArrayList<>();
    private int pageIndex;
    private String currentCid = "";
    private int likeState;
    private int coinState;
    private int followState;

    private FrameLayout root;
    private LinearLayout content;
    private FrameLayout overlay;
    private ProgressBar spinner;
    private TextView overlayText;
    private TextView retryButton;

    private TextView titleView;
    private TextView statsView;
    private TextView descView;
    private TextView upName;
    private CircleImageView upAvatar;
    private ImageView coverImage;
    private TextView followBtn;
    private TextView likeBtn;
    private TextView coinBtn;
    private TextView favBtn;
    private TextView playBtn;
    private TextView episodeTitle;
    private LinearLayout episodeRow;
    private LinearLayout relatedGrid;
    private LinearLayout relatedBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        bvid = getIntent().getStringExtra("bvid");
        if (bvid == null) bvid = "";
        buildUi();
        load();
    }

    private int dp(float v) {
        return Util.dp(this, v);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackground(Util.pageBg());

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(44), dp(10), dp(44), dp(40));
        content.setClipChildren(false);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(topRow, new LinearLayout.LayoutParams(-1, dp(56)));

        TextView back = Util.text(this, "返回", 14, Util.COLOR_TEXT_DIM, false);
        back.setFocusable(true);
        back.setPadding(dp(10), dp(8), dp(18), dp(8));
        back.setOnClickListener(v -> finish());
        back.setOnFocusChangeListener((v, f) -> back.setTextColor(f ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM));
        topRow.addView(back);

        TextView topTitle = Util.text(this, "视频详情", 16, Util.COLOR_TEXT, true);
        LinearLayout.LayoutParams topTitleLp = new LinearLayout.LayoutParams(-2, -2);
        topTitleLp.leftMargin = dp(8);
        topRow.addView(topTitle, topTitleLp);

        // Hero
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.topMargin = dp(8);
        content.addView(hero, heroLp);

        FrameLayout coverBox = new FrameLayout(this);
        coverBox.setBackground(Util.round(this, Util.COLOR_CARD, 14));
        coverBox.setClipToOutline(true);
        hero.addView(coverBox, new LinearLayout.LayoutParams(dp(544), dp(306)));

        coverImage = new ImageView(this);
        coverImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverImage.setBackgroundColor(Util.COLOR_BUTTON_BG);
        coverBox.addView(coverImage, new FrameLayout.LayoutParams(-1, -1));

        TextView playGlyph = Util.text(this, "▶", 48, 0xFFFFFFFF, true);
        playGlyph.setGravity(Gravity.CENTER);
        playGlyph.setShadowLayer(8, 0, 2, 0xCC000000);
        coverBox.addView(playGlyph, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, -2, 1f);
        infoLp.leftMargin = dp(30);
        hero.addView(info, infoLp);

        titleView = Util.text(this, "", 24, Util.COLOR_TEXT, true);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setLineSpacing(dp(3), 1f);
        info.addView(titleView);

        statsView = Util.text(this, "", 12, Util.COLOR_TEXT_DIM, false);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(-1, -2);
        statsLp.topMargin = dp(10);
        info.addView(statsView, statsLp);

        LinearLayout upRow = new LinearLayout(this);
        upRow.setOrientation(LinearLayout.HORIZONTAL);
        upRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(-1, -2);
        upLp.topMargin = dp(16);
        info.addView(upRow, upLp);

        upAvatar = new CircleImageView(this);
        upAvatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        upRow.addView(upAvatar, new LinearLayout.LayoutParams(dp(42), dp(42)));

        upName = Util.text(this, "", 15, Util.COLOR_TEXT, false);
        LinearLayout.LayoutParams upNameLp = new LinearLayout.LayoutParams(-2, -2);
        upNameLp.leftMargin = dp(10);
        upRow.addView(upName, upNameLp);

        followBtn = smallButton("+ 关注");
        followBtn.setOnClickListener(v -> toggleFollow());
        LinearLayout.LayoutParams followLp = new LinearLayout.LayoutParams(-2, -2);
        followLp.leftMargin = dp(14);
        upRow.addView(followBtn, followLp);

        descView = Util.text(this, "", 12, Util.COLOR_TEXT_DIM, false);
        descView.setMaxLines(3);
        descView.setEllipsize(TextUtils.TruncateAt.END);
        descView.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
        descLp.topMargin = dp(14);
        info.addView(descView, descLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(18);
        info.addView(actions, actionsLp);

        playBtn = Util.text(this, "▶  立即播放", 16, 0xFFFFFFFF, true);
        playBtn.setFocusable(true);
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setBackground(Util.round(this, Util.COLOR_PINK, 9));
        playBtn.setPadding(dp(20), dp(10), dp(20), dp(10));
        playBtn.setOnClickListener(v -> play());
        playBtn.setOnFocusChangeListener((v, f) -> playBtn.setBackground(f
                ? Util.roundStroke(this, Util.COLOR_PINK, 9, 0xFFFFFFFF, 2)
                : Util.round(this, Util.COLOR_PINK, 9)));
        actions.addView(playBtn);

        likeBtn = actionButton("点赞", Util.softPink(), Util.COLOR_PINK);
        likeBtn.setOnClickListener(v -> toggleLike());
        actions.addView(likeBtn);

        coinBtn = actionButton("投币", Util.softOrange(), 0xFFFF9F43);
        coinBtn.setOnClickListener(v -> showCoinDialog());
        actions.addView(coinBtn);

        favBtn = actionButton("收藏", Util.softBlue(), Util.COLOR_BLUE);
        favBtn.setOnClickListener(v -> showFavDialog());
        actions.addView(favBtn);

        // Episodes
        episodeTitle = Util.text(this, "", 16, Util.COLOR_TEXT, true);
        LinearLayout.LayoutParams epTitleLp = new LinearLayout.LayoutParams(-1, -2);
        epTitleLp.topMargin = dp(26);
        content.addView(episodeTitle, epTitleLp);

        HorizontalScrollView epScroll = new HorizontalScrollView(this);
        epScroll.setHorizontalScrollBarEnabled(false);
        epScroll.setClipToPadding(false);
        LinearLayout.LayoutParams epScrollLp = new LinearLayout.LayoutParams(-1, dp(64));
        epScrollLp.topMargin = dp(10);
        content.addView(epScroll, epScrollLp);

        episodeRow = new LinearLayout(this);
        episodeRow.setOrientation(LinearLayout.HORIZONTAL);
        epScroll.addView(episodeRow, new HorizontalScrollView.LayoutParams(-2, -1));

        // Related
        relatedBox = new LinearLayout(this);
        relatedBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams relBoxLp = new LinearLayout.LayoutParams(-1, -2);
        relBoxLp.topMargin = dp(26);
        content.addView(relatedBox, relBoxLp);

        TextView relTitle = Util.text(this, "相关推荐", 16, Util.COLOR_TEXT, true);
        relatedBox.addView(relTitle);

        relatedGrid = new LinearLayout(this);
        relatedGrid.setOrientation(LinearLayout.VERTICAL);
        relatedGrid.setClipChildren(false);
        LinearLayout.LayoutParams relGridLp = new LinearLayout.LayoutParams(-1, -2);
        relGridLp.topMargin = dp(14);
        relatedBox.addView(relatedGrid, relGridLp);

        // Overlay
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Util.COLOR_OVERLAY);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setMinimumWidth(dp(320));
        spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        box.addView(spinner, new LinearLayout.LayoutParams(dp(44), dp(44)));
        overlayText = Util.text(this, "正在加载视频详情…", 15, Util.COLOR_TEXT_DIM, false);
        overlayText.setGravity(Gravity.CENTER);
        overlayText.setPadding(0, dp(16), 0, 0);
        box.addView(overlayText);
        retryButton = Util.text(this, "重试", 15, Color.WHITE, true);
        retryButton.setFocusable(true);
        retryButton.setGravity(Gravity.CENTER);
        retryButton.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2));
        retryButton.setPadding(dp(30), dp(9), dp(30), dp(9));
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> load());
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(18);
        box.addView(retryButton, retryLp);
        overlay.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        setContentView(root);
    }

    private TextView actionButton(String text, int bg, int color) {
        TextView b = Util.text(this, text, 14, color, false);
        b.setFocusable(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        b.setBackground(Util.round(this, bg, 9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(10);
        b.setLayoutParams(lp);
        b.setOnFocusChangeListener((v, f) -> b.setBackground(f
                ? Util.roundStroke(this, bg, 9, Util.COLOR_PINK, 2)
                : Util.round(this, bg, 9)));
        return b;
    }

    private TextView smallButton(String text) {
        TextView b = Util.text(this, text, 12, Util.COLOR_PINK, true);
        b.setFocusable(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setBackground(Util.roundStroke(this, 0x33FB7299, 7, 0x55FB7299, 1));
        b.setOnFocusChangeListener((v, f) -> b.setBackground(f
                ? Util.roundStroke(this, 0x33FB7299, 7, Util.COLOR_PINK, 2)
                : Util.roundStroke(this, 0x33FB7299, 7, 0x55FB7299, 1)));
        return b;
    }

    private void load() {
        overlay.setVisibility(View.VISIBLE);
        spinner.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.GONE);
        overlayText.setText("正在加载视频详情…");

        io.execute(() -> {
            JSONObject v = null;
            String error = null;
            try {
                v = Api.view(bvid);
            } catch (Exception e) {
                error = e.getMessage();
            }
            final JSONObject view = v;
            final String err = error;
            ui.post(() -> {
                if (view == null) {
                    overlayText.setText("加载失败：" + (err == null ? "网络异常" : err));
                    spinner.setVisibility(View.GONE);
                    retryButton.setVisibility(View.VISIBLE);
                    retryButton.requestFocus();
                    return;
                }
                render(view);
                overlay.setVisibility(View.GONE);
                loadRelated();
                loadStates();
            });
        });
    }

    private void render(JSONObject view) {
        viewData = view;
        title = view.optString("title");
        aid = view.optLong("aid");
        bvid = view.optString("bvid", bvid);

        JSONObject owner = view.optJSONObject("owner");
        if (owner != null) {
            mid = owner.optLong("mid");
            upName.setText(owner.optString("name"));
            String face = owner.optString("face");
            if (!face.isEmpty()) ImageLoader.load(face, upAvatar, dp(120), dp(120));
        }

        titleView.setText(title);
        String pic = view.optString("pic", "");
        if (!pic.isEmpty()) ImageLoader.load(pic, coverImage, dp(1088), dp(612));

        JSONObject stat = view.optJSONObject("stat");
        if (stat != null) {
            statsView.setText(Util.views(stat.optLong("view")) + "播放  ·  "
                    + Util.views(stat.optLong("danmaku")) + "弹幕  ·  "
                    + Util.views(stat.optLong("like")) + "点赞  ·  "
                    + Util.views(stat.optLong("coin")) + "投币  ·  "
                    + Util.views(stat.optLong("favorite")) + "收藏");
        } else {
            statsView.setText("");
        }

        String desc = view.optString("desc", "");
        if (desc.isEmpty()) {
            descView.setVisibility(View.GONE);
        } else {
            descView.setVisibility(View.VISIBLE);
            descView.setText(desc);
        }

        pages.clear();
        JSONArray arr = view.optJSONArray("pages");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                PageItem p = new PageItem();
                p.page = o.optInt("page", i + 1);
                p.cid = o.optString("cid");
                p.part = o.optString("part");
                p.duration = o.optInt("duration");
                pages.add(p);
            }
        }
        if (pages.isEmpty()) {
            PageItem p = new PageItem();
            p.page = 1;
            p.cid = view.optString("cid");
            p.part = title;
            p.duration = view.optInt("duration");
            pages.add(p);
        }
        pageIndex = 0;
        currentCid = pages.get(0).cid;
        renderEpisodes();
        updateActionTexts();
        playBtn.requestFocus();
    }

    private void renderEpisodes() {
        episodeRow.removeAllViews();
        if (pages.size() <= 1) {
            episodeTitle.setVisibility(View.GONE);
            episodeRow.setVisibility(View.GONE);
            return;
        }
        episodeTitle.setVisibility(View.VISIBLE);
        episodeRow.setVisibility(View.VISIBLE);
        episodeTitle.setText("选集  ·  共 " + pages.size() + " P");
        for (int i = 0; i < pages.size(); i++) {
            final int index = i;
            PageItem p = pages.get(i);
            String label = "P" + p.page + "  " + p.part;
            TextView chip = Util.text(this, label, 13, i == pageIndex ? Util.COLOR_PINK : Util.COLOR_TEXT, i == pageIndex);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setGravity(Gravity.CENTER);
            chip.setFocusable(true);
            chip.setPadding(dp(14), dp(10), dp(14), dp(10));
            chip.setBackground(i == pageIndex ? Util.round(this, 0x33FB7299, 8) : Util.round(this, Util.COLOR_CARD, 8));
            chip.setOnFocusChangeListener((v, f) -> chip.setBackground(f
                    ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 8, Util.COLOR_PINK, 2)
                    : (index == pageIndex ? Util.round(this, 0x33FB7299, 8) : Util.round(this, Util.COLOR_CARD, 8))));
            chip.setOnClickListener(v -> {
                pageIndex = index;
                currentCid = pages.get(index).cid;
                renderEpisodes();
                play();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(46));
            if (i > 0) lp.leftMargin = dp(10);
            episodeRow.addView(chip, lp);
        }
    }

    private void loadStates() {
        io.execute(() -> {
            int like = 0;
            int coin = 0;
            int follow = 0;
            try {
                like = Api.likeStatus(aid);
            } catch (Exception ignored) {
            }
            try {
                coin = Api.coinCount(aid);
            } catch (Exception ignored) {
            }
            try {
                follow = Api.relation(mid);
            } catch (Exception ignored) {
            }
            final int l = like, c = coin, f = follow;
            ui.post(() -> {
                likeState = l;
                coinState = c;
                followState = f;
                updateActionTexts();
            });
        });
    }

    private void updateActionTexts() {
        JSONObject stat = viewData == null ? null : viewData.optJSONObject("stat");
        long likeCount = stat == null ? 0 : stat.optLong("like");
        long favCount = stat == null ? 0 : stat.optLong("favorite");
        likeBtn.setText(likeState > 0 ? "已点赞" : "点赞 " + Util.views(likeCount));
        coinBtn.setText(coinState > 0 ? "已投币" : "投币");
        favBtn.setText("收藏 " + Util.views(favCount));
        followBtn.setText(followState > 0 ? "已关注" : "+ 关注");
    }

    private void loadRelated() {
        io.execute(() -> {
            List<VideoItem> list;
            try {
                list = Api.related(bvid);
            } catch (Exception e) {
                return;
            }
            ui.post(() -> renderRelated(list));
        });
    }

    private void renderRelated(List<VideoItem> list) {
        relatedGrid.removeAllViews();
        if (list.isEmpty()) {
            relatedBox.setVisibility(View.GONE);
            return;
        }
        relatedBox.setVisibility(View.VISIBLE);
        int i = 0;
        while (i < Math.min(list.size(), 20)) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(16);
            relatedGrid.addView(row, rowLp);
            int end = Math.min(i + 5, Math.min(list.size(), 20));
            for (int j = i; j < end; j++) {
                final VideoItem item = list.get(j);
                View card = Cards.make(this, item, () -> {
                    Intent i2 = new Intent(this, DetailActivity.class);
                    i2.putExtra("bvid", item.bvid);
                    startActivity(i2);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j < end - 1) lp.rightMargin = dp(14);
                row.addView(card, lp);
            }
            for (int j = end; j < i + 5; j++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            i = end;
        }
    }

    private void play() {
        if (currentCid.isEmpty()) return;
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("bvid", bvid);
        i.putExtra("cid", currentCid);
        i.putExtra("title", title);
        startActivity(i);
    }

    private void toggleLike() {
        final boolean target = likeState == 0;
        io.execute(() -> {
            try {
                Api.like(aid, target);
                ui.post(() -> {
                    likeState = target ? 1 : 0;
                    updateActionTexts();
                    toast(target ? "已点赞" : "已取消点赞");
                });
            } catch (Exception e) {
                ui.post(() -> toast("操作失败：" + e.getMessage()));
            }
        });
    }

    private void showCoinDialog() {
        new AlertDialog.Builder(this, Util.dialogTheme())
                .setTitle("给 UP 主投币")
                .setItems(new String[]{"投 1 枚硬币", "投 2 枚硬币"}, (d, which) -> {
                    final int n = which + 1;
                    io.execute(() -> {
                        try {
                            Api.coin(aid, n);
                            ui.post(() -> {
                                coinState += n;
                                updateActionTexts();
                                toast("已投 " + n + " 枚硬币");
                            });
                        } catch (Exception e) {
                            ui.post(() -> toast("投币失败：" + e.getMessage()));
                        }
                    });
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showFavDialog() {
        io.execute(() -> {
            List<FolderItem> folders;
            try {
                folders = Api.favFolders();
            } catch (Exception e) {
                ui.post(() -> toast("获取收藏夹失败"));
                return;
            }
            ui.post(() -> {
                if (folders.isEmpty()) {
                    toast("还没有收藏夹");
                    return;
                }
                String[] names = new String[folders.size()];
                for (int i = 0; i < folders.size(); i++) {
                    names[i] = folders.get(i).title + "（" + folders.get(i).count + "）";
                }
                new AlertDialog.Builder(this, Util.dialogTheme())
                        .setTitle("收藏到")
                        .setItems(names, (d, which) -> {
                            FolderItem f = folders.get(which);
                            io.execute(() -> {
                                try {
                                    Api.favorite(aid, f.id);
                                    ui.post(() -> {
                                        toast("已收藏到「" + f.title + "」");
                                        updateActionTexts();
                                    });
                                } catch (Exception e) {
                                    ui.post(() -> toast("收藏失败：" + e.getMessage()));
                                }
                            });
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        });
    }

    private void toggleFollow() {
        final boolean target = followState == 0;
        io.execute(() -> {
            try {
                Api.follow(mid, target);
                ui.post(() -> {
                    followState = target ? 2 : 0;
                    updateActionTexts();
                    toast(target ? "已关注" : "已取消关注");
                });
            } catch (Exception e) {
                ui.post(() -> toast("操作失败：" + e.getMessage()));
            }
        });
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        io.shutdownNow();
    }
}
