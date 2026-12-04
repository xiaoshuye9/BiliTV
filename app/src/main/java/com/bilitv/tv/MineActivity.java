package com.bilitv.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MineActivity extends Activity {
    private static final int TAB_HISTORY = 0;
    private static final int TAB_FAV = 1;
    private static final int TAB_LATER = 2;

    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Account account;
    private final List<FolderItem> folders = new ArrayList<>();
    private int tab = TAB_HISTORY;
    private boolean inFolder;
    private long folderId;
    private String folderTitle = "";
    private int favPage = 1;
    private boolean favoriteHasMore;
    private boolean loading;

    private CircleImageView avatar;
    private TextView avatarFallback;
    private TextView nameText;
    private TextView levelBadge;
    private TextView vipBadge;
    private TextView uidText;
    private TextView signText;
    private TextView dueText;
    private TextView coinsText;
    private TextView followingText;
    private TextView fansText;

    private final TextView[] tabs = new TextView[3];
    private LinearLayout breadcrumb;
    private TextView breadcrumbTitle;
    private ScrollView scroll;
    private LinearLayout grid;
    private FrameLayout overlay;
    private ProgressBar spinner;
    private TextView overlayText;
    private TextView retryButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        if (!Prefs.isLogin()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        buildUi();
        loadAccount();
        selectTab(TAB_HISTORY, true);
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
        page.addView(header, new LinearLayout.LayoutParams(-1, dp(82)));

        TextView back = Util.text(this, "返回", 14, Util.COLOR_TEXT_DIM, false);
        back.setFocusable(true);
        back.setPadding(dp(10), dp(10), dp(20), dp(10));
        back.setOnClickListener(v -> finish());
        back.setOnFocusChangeListener((v, f) -> back.setTextColor(f ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM));
        header.addView(back);

        TextView title = Util.text(this, "我的", 22, Util.COLOR_TEXT, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.leftMargin = dp(14);
        header.addView(title, titleLp);
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView settings = headerButton("设置");
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(-2, -2);
        settingsLp.rightMargin = dp(10);
        header.addView(settings, settingsLp);

        TextView refresh = headerButton("刷新");
        refresh.setOnClickListener(v -> {
            loadAccount();
            loadContent(false);
        });
        header.addView(refresh);

        TextView logout = headerButton("退出登录");
        LinearLayout.LayoutParams logoutLp = new LinearLayout.LayoutParams(-2, -2);
        logoutLp.leftMargin = dp(10);
        logout.setOnClickListener(v -> confirmLogout());
        header.addView(logout, logoutLp);

        // Profile card
        LinearLayout profile = new LinearLayout(this);
        profile.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable pg = Util.profileBg();
        pg.setCornerRadius(dp(16));
        profile.setBackground(pg);
        profile.setPadding(dp(26), dp(20), dp(26), dp(20));
        LinearLayout.LayoutParams profileLp = new LinearLayout.LayoutParams(-1, -2);
        profileLp.leftMargin = dp(40);
        profileLp.rightMargin = dp(40);
        page.addView(profile, profileLp);

        FrameLayout avatarBox = new FrameLayout(this);
        profile.addView(avatarBox, new LinearLayout.LayoutParams(dp(116), dp(116)));

        avatarFallback = Util.text(this, "", 40, 0xFFFFFFFF, true);
        avatarFallback.setGravity(Gravity.CENTER);
        avatarFallback.setBackground(Util.round(this, Util.COLOR_PINK, 60));
        avatarBox.addView(avatarFallback, new FrameLayout.LayoutParams(-1, -1));

        avatar = new CircleImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarBox.addView(avatar, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, -2, 1f);
        infoLp.leftMargin = dp(28);
        profile.addView(info, infoLp);

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        info.addView(nameRow);

        nameText = Util.text(this, "—", 27, Util.COLOR_TEXT, true);
        nameRow.addView(nameText);

        levelBadge = Util.text(this, "LV5", 11, 0xFFFFFFFF, true);
        levelBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        levelBadge.setBackground(Util.round(this, 0xFFFF6A00, 5));
        LinearLayout.LayoutParams levelLp = new LinearLayout.LayoutParams(-2, -2);
        levelLp.leftMargin = dp(12);
        nameRow.addView(levelBadge, levelLp);

        vipBadge = Util.text(this, "大会员", 10, 0xFFFFFFFF, true);
        vipBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
        vipBadge.setBackground(Util.round(this, Util.COLOR_PINK, 5));
        LinearLayout.LayoutParams vipLp = new LinearLayout.LayoutParams(-2, -2);
        vipLp.leftMargin = dp(8);
        nameRow.addView(vipBadge, vipLp);

        uidText = Util.text(this, "UID: —", 12, Util.COLOR_TEXT_DIM, false);
        LinearLayout.LayoutParams uidLp = new LinearLayout.LayoutParams(-2, -2);
        uidLp.topMargin = dp(4);
        info.addView(uidText, uidLp);

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(-2, -2);
        statsLp.topMargin = dp(14);
        info.addView(stats, statsLp);

        coinsText = addStat(stats, "硬币", Util.COLOR_PINK);
        followingText = addStat(stats, "关注", Util.COLOR_BLUE);
        fansText = addStat(stats, "粉丝", 0xFF9C4DFF);

        signText = Util.text(this, "", 12, Util.COLOR_TEXT_DIM, false);
        signText.setSingleLine(true);
        signText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams signLp = new LinearLayout.LayoutParams(-1, -2);
        signLp.topMargin = dp(10);
        info.addView(signText, signLp);

        dueText = Util.text(this, "", 12, Util.COLOR_PINK, false);
        LinearLayout.LayoutParams dueLp = new LinearLayout.LayoutParams(-1, -2);
        dueLp.topMargin = dp(6);
        info.addView(dueText, dueLp);

        // Tabs
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setPadding(dp(40), dp(4), dp(40), dp(2));
        page.addView(tabRow, new LinearLayout.LayoutParams(-1, dp(56)));

        tabs[TAB_HISTORY] = makeTab("历史记录");
        tabs[TAB_FAV] = makeTab("收藏夹");
        tabs[TAB_LATER] = makeTab("稍后再看");
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            tabs[i].setOnClickListener(v -> selectTab(index, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.leftMargin = dp(12);
            tabRow.addView(tabs[i], lp);
        }

        // Breadcrumb
        breadcrumb = new LinearLayout(this);
        breadcrumb.setOrientation(LinearLayout.HORIZONTAL);
        breadcrumb.setGravity(Gravity.CENTER_VERTICAL);
        breadcrumb.setPadding(dp(40), 0, dp(40), 0);
        breadcrumb.setVisibility(View.GONE);
        page.addView(breadcrumb, new LinearLayout.LayoutParams(-1, dp(44)));

        TextView crumbBack = Util.text(this, "‹ 收藏夹", 14, Util.COLOR_PINK, true);
        crumbBack.setFocusable(true);
        crumbBack.setPadding(dp(12), dp(8), dp(16), dp(8));
        crumbBack.setBackground(Util.roundStroke(this, Util.COLOR_BUTTON_BG, 8, Util.COLOR_BUTTON_STROKE, 1));
        crumbBack.setOnFocusChangeListener((v, f) -> crumbBack.setBackground(f
                ? Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2)
                : Util.roundStroke(this, Util.COLOR_BUTTON_BG, 8, Util.COLOR_BUTTON_STROKE, 1)));
        crumbBack.setOnClickListener(v -> backToFolders());
        breadcrumb.addView(crumbBack);

        breadcrumbTitle = Util.text(this, "", 14, Util.COLOR_TEXT_DIM, false);
        LinearLayout.LayoutParams crumbTitleLp = new LinearLayout.LayoutParams(-2, -2);
        crumbTitleLp.leftMargin = dp(14);
        breadcrumb.addView(breadcrumbTitle, crumbTitleLp);

        // Content
        FrameLayout content = new FrameLayout(this);
        page.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(40), dp(6), dp(40), dp(40));
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        scroll.addView(grid, new ScrollView.LayoutParams(-1, -2));

        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Util.COLOR_OVERLAY);
        overlay.setVisibility(View.GONE);
        content.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setMinimumWidth(dp(320));
        spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        box.addView(spinner, new LinearLayout.LayoutParams(dp(42), dp(42)));
        overlayText = Util.text(this, "正在加载…", 15, Util.COLOR_TEXT_DIM, false);
        overlayText.setGravity(Gravity.CENTER);
        overlayText.setPadding(0, dp(16), 0, 0);
        box.addView(overlayText);

        retryButton = Util.text(this, "刷新", 15, Color.WHITE, true);
        retryButton.setFocusable(true);
        retryButton.setGravity(Gravity.CENTER);
        retryButton.setPadding(dp(30), dp(9), dp(30), dp(9));
        retryButton.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2));
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> loadContent(false));
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(18);
        box.addView(retryButton, retryLp);
        overlay.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        setContentView(root);
        tabs[TAB_HISTORY].requestFocus();
    }

    private TextView headerButton(String text) {
        TextView b = Util.text(this, text, 13, Util.COLOR_TEXT, false);
        b.setFocusable(true);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        b.setBackground(Util.roundStroke(this, Util.COLOR_BUTTON_BG, 8, Util.COLOR_BUTTON_STROKE, 1));
        b.setOnFocusChangeListener((v, f) -> b.setBackground(f
                ? Util.roundStroke(this, Util.COLOR_PINK, 8, Util.COLOR_PINK, 2)
                : Util.roundStroke(this, Util.COLOR_BUTTON_BG, 8, Util.COLOR_BUTTON_STROKE, 1)));
        return b;
    }

    private TextView addStat(LinearLayout parent, String label, int color) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(118), -2);
        lp.rightMargin = dp(22);
        parent.addView(col, lp);
        TextView value = Util.text(this, "—", 19, color, true);
        col.addView(value, new LinearLayout.LayoutParams(-1, -2));
        TextView name = Util.text(this, label, 11, Util.COLOR_TEXT_DIM, false);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-2, -2);
        nameLp.topMargin = dp(2);
        col.addView(name, nameLp);
        return value;
    }

    private TextView makeTab(String text) {
        TextView t = Util.text(this, text, 14, Util.COLOR_TEXT_DIM, false);
        t.setFocusable(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), dp(8), dp(22), dp(8));
        t.setBackground(Util.round(this, Util.COLOR_CARD, 9));
        return t;
    }

    private void updateTabs() {
        for (int i = 0; i < tabs.length; i++) {
            final TextView t = tabs[i];
            boolean selected = i == tab;
            t.setTextColor(selected ? 0xFFFFFFFF : Util.COLOR_TEXT_DIM);
            t.setBackground(Util.round(this, selected ? Util.COLOR_PINK : Util.COLOR_CARD, 9));
            t.setOnFocusChangeListener((v, f) -> {
                t.setBackground(f
                        ? Util.roundStroke(this, selected ? Util.COLOR_PINK : Util.COLOR_CARD_FOCUS, 9, Util.COLOR_PINK, 2)
                        : Util.round(this, selected ? Util.COLOR_PINK : Util.COLOR_CARD, 9));
            });
        }
    }

    private void selectTab(int index, boolean force) {
        if (!force && tab == index && !inFolder) return;
        tab = index;
        inFolder = false;
        updateTabs();
        breadcrumb.setVisibility(View.GONE);
        scroll.scrollTo(0, 0);
        loadContent(false);
    }

    private void loadAccount() {
        io.execute(() -> {
            Account a = null;
            try {
                a = Api.account();
            } catch (Exception ignored) {
            }
            final Account result = a;
            ui.post(() -> {
                if (result == null) return;
                account = result;
                applyAccount();
            });
        });
    }

    private void applyAccount() {
        if (account == null) return;
        nameText.setText(account.name);
        uidText.setText("UID: " + account.mid);
        levelBadge.setText("LV" + account.level);
        levelBadge.setBackground(Util.round(this, levelColor(account.level), 5));
        vipBadge.setVisibility(account.vip ? View.VISIBLE : View.GONE);
        coinsText.setText(formatNum(account.coins));
        followingText.setText(String.valueOf(account.following));
        fansText.setText(String.valueOf(account.followers));
        signText.setText(account.sign == null || account.sign.isEmpty()
                ? "这个人很懒，什么都没有写~" : account.sign);
        if (account.vip) {
            dueText.setText(account.vipDue > 0
                    ? "大会员有效期至 " + new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date(account.vipDue))
                    : "大会员");
            dueText.setVisibility(View.VISIBLE);
        } else {
            dueText.setText("未开通大会员");
            dueText.setTextColor(Util.COLOR_TEXT_DIM);
        }
        avatarFallback.setText(account.name.isEmpty() ? "B" : account.name.substring(0, 1));
        if (!account.face.isEmpty()) {
            ImageLoader.load(account.face, avatar, dp(220), dp(220));
        }
        Prefs.put("uname", account.name);
        Prefs.put("face", account.face);
        Prefs.put("mid", String.valueOf(account.mid));
        Prefs.put("level", String.valueOf(account.level));
        Prefs.put("vip", account.vip ? "1" : "0");
        Prefs.put("vip_due", String.valueOf(account.vipDue));
        Prefs.put("coins", formatNum(account.coins));
        Prefs.put("following", String.valueOf(account.following));
        Prefs.put("followers", String.valueOf(account.followers));
    }

    private int levelColor(int level) {
        if (level >= 6) return 0xFFFE0302;
        if (level == 5) return 0xFFFF6A00;
        if (level == 4) return 0xFF9C4DFF;
        if (level == 3) return 0xFF00A1D6;
        if (level == 2) return 0xFF4CAF50;
        return 0xFF9E9E9E;
    }

    private String formatNum(double n) {
        if (n >= 10000) return String.format(Locale.CHINA, "%.1f万", n / 10000);
        return String.format(Locale.CHINA, "%.0f", n);
    }

    private void loadContent(boolean append) {
        if (loading) return;
        loading = true;
        if (!append) {
            grid.removeAllViews();
            showStatus("正在加载…", true, false);
        }
        final int which = tab;
        final boolean folderMode = inFolder;
        final long fid = folderId;
        final int page = favPage;
        io.execute(() -> {
            List<HistoryItem> videos = null;
            List<FolderItem> folderList = null;
            String error = null;
            try {
                if (which == TAB_HISTORY) {
                    videos = Api.history();
                } else if (which == TAB_LATER) {
                    videos = Api.watchLater();
                } else if (folderMode) {
                    videos = Api.favMedias(fid, page);
                } else {
                    folderList = Api.favFolders();
                }
            } catch (Exception e) {
                error = e.getMessage();
            }
            final List<HistoryItem> vFinal = videos;
            final List<FolderItem> fFinal = folderList;
            final String err = error;
            ui.post(() -> {
                loading = false;
                if (err != null) {
                    showStatus("加载失败：" + err, false, true);
                    return;
                }
                if (which == TAB_FAV && !folderMode) {
                    folders.clear();
                    if (fFinal != null) folders.addAll(fFinal);
                    renderFolders();
                } else {
                    List<HistoryItem> list = vFinal == null ? new ArrayList<>() : vFinal;
                    favoriteHasMore = which == TAB_FAV && list.size() >= 20;
                    renderVideos(list, append);
                }
            });
        });
    }

    private void showStatus(String msg, boolean spin, boolean retry) {
        overlay.setVisibility(View.VISIBLE);
        spinner.setVisibility(spin ? View.VISIBLE : View.GONE);
        overlayText.setText(msg);
        retryButton.setVisibility(retry ? View.VISIBLE : View.GONE);
        if (retry) retryButton.requestFocus();
    }

    private void hideStatus() {
        overlay.setVisibility(View.GONE);
    }

    private void renderVideos(List<HistoryItem> list, boolean append) {
        hideStatus();
        if (!append) grid.removeAllViews();
        View oldFooter = grid.findViewWithTag("footer");
        if (oldFooter != null) grid.removeView(oldFooter);

        if (list.isEmpty() && !append) {
            TextView empty = Util.text(this, "这里还没有内容", 15, Util.COLOR_TEXT_DIM, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(80), 0, 0);
            grid.addView(empty);
            tabs[tab].requestFocus();
            return;
        }

        int i = 0;
        View first = null;
        while (i < list.size()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(18);
            grid.addView(row, rowLp);

            int end = Math.min(i + 5, list.size());
            for (int j = i; j < end; j++) {
                final HistoryItem item = list.get(j);
                View card = Cards.make(this, item, item.progress, () -> openVideo(item));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j < end - 1) lp.rightMargin = dp(16);
                row.addView(card, lp);
                if (first == null) first = card;
            }
            for (int j = end; j < i + 5; j++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            i = end;
        }

        if (tab == TAB_FAV && inFolder && favoriteHasMore) {
            TextView footer = Util.text(this, "加载更多", 14, Util.COLOR_TEXT, false);
            footer.setGravity(Gravity.CENTER);
            footer.setTag("footer");
            footer.setFocusable(true);
            footer.setPadding(0, dp(12), 0, dp(12));
            footer.setBackground(Util.round(this, Util.COLOR_CARD, 9));
            footer.setOnFocusChangeListener((v, f) -> footer.setBackground(f
                    ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 9, Util.COLOR_PINK, 2)
                    : Util.round(this, Util.COLOR_CARD, 9)));
            footer.setOnClickListener(v -> {
                favPage++;
                loadContent(true);
            });
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
            flp.topMargin = dp(4);
            grid.addView(footer, flp);
        }

        if (!append && first != null) {
            final View f = first;
            ui.postDelayed(f::requestFocus, 100);
        }
    }

    private void renderFolders() {
        hideStatus();
        grid.removeAllViews();
        if (folders.isEmpty()) {
            TextView empty = Util.text(this, "还没有收藏夹", 15, Util.COLOR_TEXT_DIM, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(80), 0, 0);
            grid.addView(empty);
            tabs[tab].requestFocus();
            return;
        }
        View first = null;
        int i = 0;
        while (i < folders.size()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(18);
            grid.addView(row, rowLp);

            int end = Math.min(i + 5, folders.size());
            for (int j = i; j < end; j++) {
                final FolderItem folder = folders.get(j);
                View card = makeFolderCard(folder);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j < end - 1) lp.rightMargin = dp(16);
                row.addView(card, lp);
                if (first == null) first = card;
            }
            for (int j = end; j < i + 5; j++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            i = end;
        }
        final View f = first;
        if (f != null) ui.postDelayed(f::requestFocus, 100);
    }

    private View makeFolderCard(FolderItem folder) {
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
        if (!folder.cover.isEmpty()) {
            ImageLoader.load(folder.cover, image, dp(420), dp(236));
        } else {
            TextView glyph = Util.text(this, "★", 34, Util.COLOR_PINK, true);
            glyph.setGravity(Gravity.CENTER);
            imageBox.addView(glyph, new FrameLayout.LayoutParams(-1, -1));
        }
        TextView count = Util.text(this, folder.count + " 个视频", 11, 0xFFFFFFFF, false);
        count.setBackground(Util.round(this, 0xB3000000, 4));
        count.setPadding(dp(6), dp(2), dp(6), dp(2));
        FrameLayout.LayoutParams countLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        countLp.rightMargin = dp(8);
        countLp.bottomMargin = dp(8);
        imageBox.addView(count, countLp);
        card.addView(imageBox, new LinearLayout.LayoutParams(-1, dp(126)));

        TextView title = Util.text(this, folder.title, 14, Util.COLOR_TEXT, false);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(dp(10), dp(8), dp(10), dp(10));
        title.setLineSpacing(dp(2), 1f);
        card.addView(title, new LinearLayout.LayoutParams(-1, dp(48)));

        card.setOnFocusChangeListener((v, f) -> {
            v.setBackground(f
                    ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 12, Util.COLOR_PINK, 3)
                    : Util.round(this, Util.COLOR_CARD, 12));
            Util.focusScale(v, f);
        });
        card.setOnClickListener(v -> openFolder(folder));
        return card;
    }

    private void openFolder(FolderItem folder) {
        inFolder = true;
        folderId = folder.id;
        folderTitle = folder.title;
        favPage = 1;
        breadcrumb.setVisibility(View.VISIBLE);
        breadcrumbTitle.setText(folder.title);
        scroll.scrollTo(0, 0);
        loadContent(false);
    }

    private void backToFolders() {
        inFolder = false;
        breadcrumb.setVisibility(View.GONE);
        loadContent(false);
    }

    private void openVideo(HistoryItem item) {
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("bvid", item.bvid);
        i.putExtra("title", item.title);
        if (!item.cid.isEmpty()) i.putExtra("cid", item.cid);
        if (item.page > 0) i.putExtra("page", item.page);
        if (item.progress > 0) i.putExtra("start_ms", item.progress * 1000L);
        startActivity(i);
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this, Util.dialogTheme())
                .setTitle("退出登录")
                .setMessage("确定要退出当前账号吗？")
                .setPositiveButton("退出", (d, w) -> {
                    Api.logout();
                    startActivity(new Intent(this, LoginActivity.class));
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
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
            if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP && focus != null && isInside(focus, grid)) {
                tabs[tab].requestFocus();
                return true;
            }
            if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN && focus != null) {
                for (TextView t : tabs) {
                    if (focus == t) {
                        View first = firstFocusable(grid);
                        if (first != null) {
                            first.requestFocus();
                            return true;
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (inFolder) {
            backToFolders();
            return;
        }
        super.onBackPressed();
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
