package com.bilitv.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import org.json.JSONObject;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LoginActivity extends Activity {
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private ImageView qrImage;
    private TextView statusText;
    private TextView refreshButton;
    private ProgressBar qrSpinner;
    private String qrKey;
    private int generation;
    private int loginRetry;
    private volatile boolean destroyed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Util.applyTheme(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildUi();
        newQr();
    }

    private int dp(float v) {
        return Util.dp(this, v);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Util.pageBg());

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.HORIZONTAL);
        center.setGravity(Gravity.CENTER);
        root.addView(center, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout qrCard = new FrameLayout(this);
        qrCard.setBackground(Util.roundStroke(this, Color.WHITE, 20, Util.COLOR_DIVIDER, 1));
        LinearLayout.LayoutParams qrCardLp = new LinearLayout.LayoutParams(dp(400), dp(400));
        center.addView(qrCard, qrCardLp);

        qrImage = new ImageView(this);
        qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrImage.setPadding(dp(18), dp(18), dp(18), dp(18));
        qrCard.addView(qrImage, new FrameLayout.LayoutParams(-1, -1));

        qrSpinner = new ProgressBar(this);
        qrSpinner.setIndeterminate(true);
        FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER);
        qrCard.addView(qrSpinner, spLp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(dp(460), -2);
        rightLp.leftMargin = dp(64);
        center.addView(right, rightLp);

        TextView title = Util.text(this, "扫码登录", 40, Util.COLOR_TEXT, true);
        right.addView(title);

        TextView desc = Util.text(this, "打开手机「哔哩哔哩」\n点击右上角「扫一扫」\n扫描左侧二维码并在手机上确认", 18, Util.COLOR_TEXT_DIM, false);
        desc.setLineSpacing(dp(8), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-2, -2);
        descLp.topMargin = dp(24);
        right.addView(desc, descLp);

        statusText = Util.text(this, "正在获取二维码…", 16, Util.COLOR_PINK, false);
        statusText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-2, -2);
        statusLp.topMargin = dp(34);
        right.addView(statusText, statusLp);

        refreshButton = Util.text(this, "刷新二维码", 15, 0xFFFFFFFF, true);
        refreshButton.setGravity(Gravity.CENTER);
        refreshButton.setFocusable(true);
        refreshButton.setBackground(Util.roundStroke(this, Util.COLOR_PINK, 9, Util.COLOR_PINK, 2));
        refreshButton.setPadding(dp(32), dp(11), dp(32), dp(11));
        refreshButton.setOnClickListener(v -> newQr());
        refreshButton.setOnFocusChangeListener((v, hasFocus) -> refreshButton.setBackground(hasFocus
                ? Util.roundStroke(this, Util.COLOR_PINK, 9, 0xFFFFFFFF, 2)
                : Util.roundStroke(this, Util.COLOR_PINK, 9, Util.COLOR_PINK, 2)));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-2, -2);
        btnLp.topMargin = dp(20);
        right.addView(refreshButton, btnLp);

        TextView hint = Util.text(this, "登录后可同步手机账号的大会员权益与观看记录", 13, Util.COLOR_TEXT_DIM, false);
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hintLp.bottomMargin = dp(36);
        root.addView(hint, hintLp);

        setContentView(root);
        refreshButton.requestFocus();
    }

    private void newQr() {
        generation++;
        final int gen = generation;
        qrKey = null;
        loginRetry = 0;
        qrImage.setImageDrawable(null);
        qrSpinner.setVisibility(View.VISIBLE);
        statusText.setTextColor(Util.COLOR_TEXT_DIM);
        statusText.setText("正在获取二维码…");
        refreshButton.setEnabled(false);

        io.execute(() -> {
            try {
                JSONObject d = Api.qrGenerate();
                String url = d.optString("url");
                String key = d.optString("qrcode_key");
                Bitmap bm = makeQr(url);
                ui.post(() -> {
                    if (destroyed || gen != generation) return;
                    qrKey = key;
                    qrSpinner.setVisibility(View.GONE);
                    qrImage.setImageBitmap(bm);
                    statusText.setTextColor(Util.COLOR_PINK);
                    statusText.setText("等待扫码…");
                    refreshButton.setEnabled(true);
                    schedulePoll(gen);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (destroyed || gen != generation) return;
                    qrSpinner.setVisibility(View.GONE);
                    statusText.setTextColor(0xFFFF6B6B);
                    statusText.setText("获取二维码失败，请刷新重试");
                    refreshButton.setEnabled(true);
                });
            }
        });
    }

    private Bitmap makeQr(String content) throws Exception {
        int size = 720;
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.MARGIN, 1);
        BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            int offset = y * size;
            for (int x = 0; x < size; x++) {
                pixels[offset + x] = matrix.get(x, y) ? 0xFF17181D : 0xFFFFFFFF;
            }
        }
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bm.setPixels(pixels, 0, size, 0, 0, size, size);
        return bm;
    }

    private void schedulePoll(int gen) {
        ui.postDelayed(() -> poll(gen), 2000);
    }

    private void poll(int gen) {
        if (destroyed || gen != generation || qrKey == null) return;
        final String key = qrKey;
        io.execute(() -> {
            try {
                Api.QrPollResult qr = Api.qrPoll(key);
                JSONObject d = qr.data;
                int code = d.optInt("code", -1);
                String url = d.optString("url", "");
                Log.i("BiliTV", "qr poll code=" + code + " urlLen=" + url.length()
                        + " setCookies=" + qr.cookies.size() + " login=" + Prefs.isLogin());
                ui.post(() -> {
                    if (destroyed || gen != generation) return;
                    if (code == 0) {
                        Api.saveLoginCookies(url, qr.cookies);
                        Log.i("BiliTV", "after save login=" + Prefs.isLogin()
                                + " sessLen=" + Prefs.get("SESSDATA", "").length()
                                + " urlHasSess=" + url.contains("SESSDATA"));
                        if (!Prefs.isLogin()) {
                            loginRetry++;
                            if (loginRetry <= 2) {
                                statusText.setTextColor(Util.COLOR_BLUE);
                                statusText.setText("已确认，正在获取登录状态…");
                                schedulePoll(gen);
                            } else {
                                statusText.setTextColor(0xFFFF6B6B);
                                statusText.setText("登录信息解析失败，请点击「刷新二维码」重试");
                                refreshButton.setEnabled(true);
                                refreshButton.requestFocus();
                            }
                            return;
                        }
                        statusText.setTextColor(Util.COLOR_BLUE);
                        statusText.setText("登录成功，正在进入…");
                        refreshButton.setEnabled(false);
                        finishLogin();
                    } else if (code == 86090) {
                        statusText.setTextColor(Util.COLOR_BLUE);
                        statusText.setText("已扫码，请在手机上确认登录");
                        schedulePoll(gen);
                    } else if (code == 86038) {
                        statusText.setTextColor(0xFFFF6B6B);
                        statusText.setText("二维码已失效，正在刷新…");
                        refreshButton.setEnabled(true);
                        ui.postDelayed(() -> {
                            if (!destroyed && gen == generation) newQr();
                        }, 1500);
                    } else {
                        schedulePoll(gen);
                    }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (!destroyed && gen == generation) schedulePoll(gen);
                });
            }
        });
    }

    private void finishLogin() {
        io.execute(() -> {
            try {
                JSONObject r = Api.nav();
                JSONObject d = r.optJSONObject("data");
                if (d != null && d.optBoolean("isLogin")) {
                    Prefs.put("uname", d.optString("uname"));
                    Prefs.put("vip", d.optInt("vipStatus") == 1 ? "1" : "0");
                }
            } catch (Exception ignored) {
            }
            ui.post(() -> {
                if (destroyed) return;
                startActivity(new Intent(this, MainActivity.class));
                finish();
            });
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        generation++;
        ui.removeCallbacksAndMessages(null);
        io.shutdownNow();
        super.onDestroy();
    }
}
