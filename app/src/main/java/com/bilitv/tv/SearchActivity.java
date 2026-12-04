package com.bilitv.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SearchActivity extends Activity {
    private static final String TAG = "BiliTV";
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private EditText input;
    private LinearLayout hotPanel;
    private LinearLayout hotGrid;
    private ScrollView resultScroll;
    private LinearLayout resultContent;
    private LinearLayout resultGrid;
    private TextView resultTitle;
    private FrameLayout statusLayer;
    private ProgressBar spinner;
    private TextView statusText;
    private boolean loading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i(TAG, "SearchActivity onCreate");
        Prefs.init(this);
        Util.applyTheme(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        buildUi();
        loadHot();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.i(TAG, "SearchActivity onResume");
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.i(TAG, "SearchActivity onPause");
    }

    @Override
    public void onBackPressed() {
        Log.i(TAG, "SearchActivity back");
        super.onBackPressed();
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
        page.addView(header, new LinearLayout.LayoutParams(-1, dp(96)));

        TextView back = Util.text(this, "返回", 14, Util.COLOR_TEXT_DIM, false);
        back.setFocusable(false);
        back.setPadding(dp(12), dp(10), dp(20), dp(10));
        back.setOnClickListener(v -> {
            Log.i(TAG, "back button clicked");
            finish();
        });
        back.setOnFocusChangeListener((v, f) -> back.setTextColor(f ? Util.COLOR_TEXT : Util.COLOR_TEXT_DIM));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(-2, -2);
        backLp.rightMargin = dp(10);
        header.addView(back, backLp);

        input = new EditText(this);
        input.setSingleLine(true);
        input.setTextSize(17);
        input.setTextColor(Util.COLOR_TEXT);
        input.setHintTextColor(0xFF8A8C96);
        input.setHint("搜索视频、UP主");
        input.setBackground(Util.roundStroke(this, Util.COLOR_CARD, 10, Util.COLOR_BUTTON_STROKE, 1));
        input.setPadding(dp(18), 0, dp(18), 0);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v, actionId, event) -> {
            doSearch(input.getText().toString());
            return true;
        });
        input.setOnClickListener(v -> showKeyboard());
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, dp(54), 1f);
        header.addView(input, inputLp);

        TextView searchBtn = Util.text(this, "搜索", 15, 0xFFFFFFFF, true);
        searchBtn.setGravity(Gravity.CENTER);
        searchBtn.setFocusable(true);
        searchBtn.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 10, Util.COLOR_PINK, 2));
        searchBtn.setPadding(dp(28), 0, dp(28), 0);
        searchBtn.setOnClickListener(v -> doSearch(input.getText().toString()));
        searchBtn.setOnFocusChangeListener((v, f) -> searchBtn.setBackground(f
                ? Util.roundStroke(this, Util.COLOR_PINK, 10, 0xFFFFFFFF, 2)
                : Util.roundStroke(this, Util.COLOR_PINK, 10, Util.COLOR_PINK, 2)));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-2, dp(54));
        searchLp.leftMargin = dp(14);
        header.addView(searchBtn, searchLp);

        FrameLayout content = new FrameLayout(this);
        page.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        resultScroll = new ScrollView(this);
        resultScroll.setClipToPadding(false);
        resultScroll.setVerticalScrollBarEnabled(false);
        resultScroll.setVisibility(View.GONE);
        content.addView(resultScroll, new FrameLayout.LayoutParams(-1, -1));

        resultContent = new LinearLayout(this);
        resultContent.setOrientation(LinearLayout.VERTICAL);
        resultContent.setPadding(dp(44), dp(8), dp(44), dp(40));
        resultScroll.addView(resultContent, new ScrollView.LayoutParams(-1, -2));

        resultTitle = Util.text(this, "", 17, Util.COLOR_TEXT, true);
        resultTitle.setPadding(0, dp(4), 0, dp(16));
        resultContent.addView(resultTitle);

        resultGrid = new LinearLayout(this);
        resultGrid.setOrientation(LinearLayout.VERTICAL);
        resultGrid.setClipChildren(false);
        resultGrid.setClipToPadding(false);
        resultContent.addView(resultGrid, new LinearLayout.LayoutParams(-1, -2));

        hotPanel = new LinearLayout(this);
        hotPanel.setOrientation(LinearLayout.VERTICAL);
        hotPanel.setPadding(dp(44), dp(18), dp(44), dp(20));
        content.addView(hotPanel, new FrameLayout.LayoutParams(-1, -1));

        TextView hotTitle = Util.text(this, "大家都在搜", 17, Util.COLOR_TEXT, true);
        hotPanel.addView(hotTitle);

        hotGrid = new LinearLayout(this);
        hotGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hotGridLp = new LinearLayout.LayoutParams(-1, -2);
        hotGridLp.topMargin = dp(18);
        hotPanel.addView(hotGrid, hotGridLp);

        statusLayer = new FrameLayout(this);
        statusLayer.setBackgroundColor(Util.COLOR_OVERLAY);
        statusLayer.setVisibility(View.GONE);
        statusLayer.setClickable(true);
        content.addView(statusLayer, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setMinimumWidth(dp(320));
        spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        box.addView(spinner, new LinearLayout.LayoutParams(dp(42), dp(42)));
        statusText = Util.text(this, "", 15, Util.COLOR_TEXT_DIM, false);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(16), 0, 0);
        box.addView(statusText);
        statusLayer.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        setContentView(root);
    }

    private void loadHot() {
        io.execute(() -> {
            List<String> list = new ArrayList<>();
            try {
                list = Api.hotSearch();
            } catch (Exception ignored) {
            }
            final List<String> hot = list;
            ui.post(() -> {
                if (hot.isEmpty()) {
                    TextView tip = Util.text(this, "热门搜索加载失败，点击输入框直接搜索", 14, Util.COLOR_TEXT_DIM, false);
                    hotGrid.addView(tip);
                    input.requestFocus();
                } else {
                    buildHot(hot);
                }
            });
        });
    }

    private void buildHot(List<String> words) {
        hotGrid.removeAllViews();
        int perRow = 3;
        int i = 0;
        TextView first = null;
        while (i < words.size()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(12);
            hotGrid.addView(row, rowLp);

            int end = Math.min(i + perRow, words.size());
            for (int j = i; j < end; j++) {
                final String kw = words.get(j);
                TextView chip = Util.text(this, kw, 14, Util.COLOR_TEXT, false);
                chip.setSingleLine(true);
                chip.setEllipsize(TextUtils.TruncateAt.END);
                chip.setGravity(Gravity.CENTER);
                chip.setFocusable(true);
                chip.setClickable(true);
                chip.setPadding(dp(14), dp(13), dp(14), dp(13));
                chip.setBackground(Util.round(this, Util.COLOR_CARD, 9));
                chip.setOnFocusChangeListener((v, f) -> chip.setBackground(f
                        ? Util.roundStroke(this, Util.COLOR_CARD_FOCUS, 9, Util.COLOR_PINK, 2)
                        : Util.round(this, Util.COLOR_CARD, 9)));
                chip.setOnClickListener(v -> {
                    input.setText(kw);
                    input.setSelection(kw.length());
                    doSearch(kw);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j < end - 1) lp.rightMargin = dp(12);
                row.addView(chip, lp);
                if (first == null) first = chip;
            }
            for (int j = end; j < i + perRow; j++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            i = end;
        }
        final TextView f = first;
        if (f != null) ui.postDelayed(f::requestFocus, 100);
    }

    private void doSearch(String raw) {
        final String kw = raw == null ? "" : raw.trim();
        if (kw.isEmpty()) {
            Toast.makeText(this, "请输入搜索关键词", Toast.LENGTH_SHORT).show();
            input.requestFocus();
            showKeyboard();
            return;
        }
        if (loading) return;
        loading = true;
        hideKeyboard();
        showStatus("正在搜索「" + kw + "」…", true);

        io.execute(() -> {
            try {
                final List<VideoItem> list = Api.search(kw, 1);
                ui.post(() -> renderResults(kw, list));
            } catch (Exception e) {
                final String msg = e.getMessage() == null ? "网络异常" : e.getMessage();
                ui.post(() -> {
                    loading = false;
                    showStatus("搜索失败：" + msg, false);
                    input.requestFocus();
                });
            }
        });
    }

    private void renderResults(String kw, List<VideoItem> list) {
        loading = false;
        statusLayer.setVisibility(View.GONE);
        hotPanel.setVisibility(View.GONE);
        resultScroll.setVisibility(View.VISIBLE);
        resultTitle.setVisibility(View.VISIBLE);
        resultTitle.setText("「" + kw + "」的搜索结果");
        resultGrid.removeAllViews();

        if (list.isEmpty()) {
            resultTitle.setText("没有找到与「" + kw + "」相关的视频，按返回键重新搜索");
            input.requestFocus();
            return;
        }

        int columns = 5;
        int i = 0;
        View first = null;
        while (i < list.size()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(18);
            resultGrid.addView(row, rowLp);

            int end = Math.min(i + columns, list.size());
            for (int j = i; j < end; j++) {
                final VideoItem item = list.get(j);
                View card = Cards.make(this, item, () -> {
                    Intent intent = new Intent(this, DetailActivity.class);
                    intent.putExtra("bvid", item.bvid);
                    intent.putExtra("title", item.title);
                    startActivity(intent);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j < end - 1) lp.rightMargin = dp(16);
                row.addView(card, lp);
                if (first == null) first = card;
            }
            for (int j = end; j < i + columns; j++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            i = end;
        }
        resultScroll.scrollTo(0, 0);
        final View f = first;
        if (f != null) ui.postDelayed(f::requestFocus, 120);
    }

    private void showStatus(String msg, boolean spin) {
        statusLayer.setVisibility(View.VISIBLE);
        spinner.setVisibility(spin ? View.VISIBLE : View.GONE);
        statusText.setText(msg);
    }

    private void showKeyboard() {
        input.requestFocus();
        input.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        }, 120);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        io.shutdownNow();
    }
}
