package com.bilitv.tv;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

public final class Dim {
    private Dim() {
    }

    public static void apply(Activity activity) {
        ViewGroup root = activity.findViewById(android.R.id.content);
        if (root == null) return;
        View overlay = root.findViewWithTag("dim-overlay");
        if (overlay == null) {
            overlay = new View(activity);
            overlay.setTag("dim-overlay");
            overlay.setClickable(false);
            overlay.setFocusable(false);
            root.addView(overlay, new ViewGroup.LayoutParams(-1, -1));
        }
        int level = Prefs.getInt("ui_dim", 0);
        if (level == 0) {
            overlay.setVisibility(View.GONE);
        } else {
            overlay.setVisibility(View.VISIBLE);
            overlay.setBackgroundColor(level >= 2 ? 0x66000000 : 0x33000000);
        }
    }
}
