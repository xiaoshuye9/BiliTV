package com.bilitv.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Request;
import okhttp3.Response;

public final class ImageLoader {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(18 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ImageLoader() {
    }

    public static void load(String url, ImageView view, int targetW, int targetH) {
        if (url == null || url.isEmpty()) return;
        final String u = url.startsWith("//") ? "https:" + url : url;
        view.setTag(u);
        Bitmap cached = CACHE.get(u);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageDrawable(null);
        POOL.execute(() -> {
            Bitmap bm = fetch(u, targetW, targetH);
            if (bm != null) CACHE.put(u, bm);
            MAIN.post(() -> {
                if (u.equals(view.getTag()) && bm != null) {
                    view.setImageBitmap(bm);
                }
            });
        });
    }

    private static Bitmap fetch(String url, int tw, int th) {
        try {
            Request request = new Request.Builder()
                    .url(url)
                    .header("User-Agent", Api.UA)
                    .header("Referer", Api.REFERER)
                    .header("Accept", "image/*")
                    .build();
            byte[] data;
            try (Response response = Net.client().newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) return null;
                data = response.body().bytes();
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            int sample = 1;
            while (opts.outWidth / (sample * 2) >= tw && opts.outHeight / (sample * 2) >= th) {
                sample *= 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            o2.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o2);
        } catch (Exception e) {
            return null;
        }
    }
}
