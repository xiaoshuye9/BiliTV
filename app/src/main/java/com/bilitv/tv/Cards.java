package com.bilitv.tv;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public final class Cards {
    private Cards() {
    }

    private static int d(Activity a, float v) {
        return Util.dp(a, v);
    }

    public static View make(Activity a, VideoItem v, Runnable onClick) {
        return make(a, v, -1, onClick);
    }

    public static View make(Activity a, VideoItem v, int progressSec, Runnable onClick) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setClipToOutline(true);
        int tint = Util.cardTint(v.bvid.hashCode());
        card.setBackground(Util.round(a, tint, 12));

        FrameLayout imageBox = new FrameLayout(a);
        ImageView image = new ImageView(a);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(Util.COLOR_BUTTON_BG);
        imageBox.addView(image, new FrameLayout.LayoutParams(-1, -1));
        ImageLoader.load(v.pic, image, d(a, 420), d(a, 236));

        TextView dur = Util.text(a, Util.duration(v.duration), 11, 0xFFFFFFFF, false);
        dur.setBackground(Util.round(a, 0xE6FB7299, 4));
        dur.setPadding(d(a, 6), d(a, 2), d(a, 6), d(a, 2));
        FrameLayout.LayoutParams durLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        durLp.rightMargin = d(a, 8);
        durLp.bottomMargin = d(a, 8);
        imageBox.addView(dur, durLp);

        if (progressSec > 0 && v.duration > 0) {
            ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(1000);
            pb.setProgress(Math.min(1000, progressSec * 1000 / v.duration));
            pb.setProgressTintList(ColorStateList.valueOf(Util.COLOR_PINK));
            pb.setProgressBackgroundTintList(ColorStateList.valueOf(0x66FFFFFF));
            pb.setMinimumHeight(d(a, 3));
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, d(a, 3), Gravity.BOTTOM);
            imageBox.addView(pb, plp);
        }

        card.addView(imageBox, new LinearLayout.LayoutParams(-1, d(a, 126)));

        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(d(a, 10), d(a, 8), d(a, 10), d(a, 10));

        TextView title = Util.text(a, v.title, 14, Util.COLOR_TEXT, false);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(d(a, 2), 1f);
        info.addView(title, new LinearLayout.LayoutParams(-1, d(a, 40)));

        LinearLayout meta = new LinearLayout(a);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        TextView owner = Util.text(a, v.owner, 11, Util.COLOR_TEXT_DIM, false);
        owner.setSingleLine(true);
        owner.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(owner, new LinearLayout.LayoutParams(0, -2, 1f));
        if (v.views > 0) {
            TextView views = Util.text(a, "▶ " + Util.views(v.views), 11, Util.COLOR_BLUE, false);
            meta.addView(views);
        }
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-1, -2);
        metaLp.topMargin = d(a, 5);
        info.addView(meta, metaLp);

        card.addView(info, new LinearLayout.LayoutParams(-1, -2));

        card.setOnFocusChangeListener((view, focused) -> {
            view.setBackground(focused
                    ? Util.roundStroke(a, Util.COLOR_CARD_FOCUS, 12, Util.COLOR_PINK, 3)
                    : Util.round(a, tint, 12));
            Util.focusScale(view, focused);
        });
        card.setOnClickListener(view -> onClick.run());
        return card;
    }
}
