package com.bilitv.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class DanmakuView extends View {
    private static final int SCROLL_MS = 8000;
    private static final int STATIC_MS = 4000;
    private static final int MAX_ACTIVE = 80;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<DanmakuItem> items = new ArrayList<>();
    private final List<Active> active = new ArrayList<>();
    private final int[] laneFree = new int[24];
    private int index;
    private long baseMs;
    private long baseUptime;
    private boolean playing;
    private boolean enabled = true;
    private float alpha = 0.95f;
    private float scale = 1f;
    private float area = 0.5f;
    private boolean attached;

    private static class Active {
        DanmakuItem item;
        float width;
        float x;
        int lane;
        boolean top;
        long startUptime;
        int textSize;
    }

    public DanmakuView(Context context) {
        super(context);
        init();
    }

    public DanmakuView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        setWillNotDraw(false);
    }

    public void setDanmaku(List<DanmakuItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        reset();
    }

    public void setEnabledDanmaku(boolean on) {
        enabled = on;
        setVisibility(on ? VISIBLE : GONE);
        if (on) {
            reset();
            postInvalidateOnAnimation();
        }
    }

    public boolean isEnabledDanmaku() {
        return enabled;
    }

    public void setAlphaFactor(float a) {
        alpha = a;
    }

    public void setTextScale(float s) {
        scale = s;
    }

    public void setArea(float a) {
        area = a;
    }

    public void setPosition(long ms, boolean isPlaying) {
        long predicted = baseMs + (playing ? SystemClock.uptimeMillis() - baseUptime : 0);
        if (Math.abs(ms - predicted) > 1500) {
            baseMs = ms;
            baseUptime = SystemClock.uptimeMillis();
            playing = isPlaying;
            reset();
            return;
        }
        baseMs = ms;
        baseUptime = SystemClock.uptimeMillis();
        playing = isPlaying;
        if (enabled) postInvalidateOnAnimation();
    }

    private void reset() {
        active.clear();
        for (int i = 0; i < laneFree.length; i++) laneFree[i] = 0;
        index = 0;
        invalidate();
    }

    private long nowMs() {
        return baseMs + (playing ? SystemClock.uptimeMillis() - baseUptime : 0);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!enabled || items.isEmpty() || getWidth() == 0) {
            return;
        }
        long now = nowMs();
        long uptime = SystemClock.uptimeMillis();

        while (index < items.size() && items.get(index).timeMs <= now) {
            spawn(items.get(index), uptime, now);
            index++;
        }

        for (int i = active.size() - 1; i >= 0; i--) {
            Active a = active.get(i);
            float x;
            if (a.item.mode == 1 || a.item.mode == 2 || a.item.mode == 3) {
                float elapsed = Math.max(0, now - a.item.timeMs);
                float total = getWidth() + a.width;
                x = getWidth() - (elapsed / SCROLL_MS) * total;
                if (x + a.width < 0) {
                    active.remove(i);
                    continue;
                }
                a.x = x;
            } else {
                if (now - a.item.timeMs > STATIC_MS) {
                    active.remove(i);
                    continue;
                }
                x = (getWidth() - a.width) / 2f;
            }

            float y = a.lane * laneHeight() + laneHeight() - 4;
            paint.setTextSize(a.textSize);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3.2f);
            paint.setColor(0xCC000000);
            paint.setAlpha(255);
            canvas.drawText(a.item.text, x, y, paint);

            paint.setStyle(Paint.Style.FILL);
            int c = a.item.color;
            paint.setColor(c == 0 ? Color.WHITE : c);
            paint.setAlpha((int) (alpha * 255));
            canvas.drawText(a.item.text, x, y, paint);
        }

        if (attached && (index < items.size() || !active.isEmpty())) {
            postInvalidateOnAnimation();
        }
    }

    private int laneHeight() {
        return (int) (getHeight() * area / 8f);
    }

    private void spawn(DanmakuItem item, long uptime, long now) {
        if (active.size() >= MAX_ACTIVE) return;
        if (item.text == null || item.text.isEmpty()) return;
        int base = 24;
        if (item.size == 25) base = 30;
        else if (item.size == 36) base = 36;
        int textSize = (int) (base * getResources().getDisplayMetrics().scaledDensity * scale);
        if (textSize < 16) textSize = 16;
        paint.setTextSize(textSize);
        float width = paint.measureText(item.text);
        if (width > getWidth() * 0.9f) return;

        boolean scroll = item.mode == 1 || item.mode == 2 || item.mode == 3;
        int lanes = Math.max(1, (int) (getHeight() * area / laneHeight()));
        int lane = -1;
        if (scroll) {
            for (int i = 0; i < lanes && i < laneFree.length; i++) {
                if (now >= laneFree[i]) {
                    lane = i;
                    break;
                }
            }
            if (lane < 0) return;
            laneFree[lane] = (int) (now + 900 + width * 8);
        } else {
            for (int i = 0; i < lanes && i < laneFree.length; i++) {
                if (now >= laneFree[i]) {
                    lane = i;
                    break;
                }
            }
            if (lane < 0) return;
            laneFree[lane] = (int) (now + STATIC_MS + 400);
            if (item.mode == 5) lane = 0;
            else lane = Math.min(lanes - 1, lane);
        }

        Active a = new Active();
        a.item = item;
        a.width = width;
        a.lane = lane;
        a.top = item.mode == 5;
        a.startUptime = uptime;
        a.textSize = textSize;
        a.x = getWidth();
        active.add(a);
    }
}
