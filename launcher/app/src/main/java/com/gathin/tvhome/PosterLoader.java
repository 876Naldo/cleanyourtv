package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shelf posters, decoded small and kept in a memory cache: https from the app's CDN, or the app's own content URI. */
final class PosterLoader {
    private static final int TARGET_WIDTH = 360;

    private final Context context;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    PosterLoader(Context context) {
        this.context = context.getApplicationContext();
    }

    void load(String uri, ImageView into) {
        into.setTag(uri);
        into.setImageDrawable(null);
        if (uri == null) return;
        Bitmap cached = cache.get(uri);
        if (cached != null) {
            into.setImageBitmap(cached);
            return;
        }
        pool.execute(() -> {
            Bitmap bmp = decode(uri);
            if (bmp == null) return;
            cache.put(uri, bmp);
            main.post(() -> {
                if (uri.equals(into.getTag())) into.setImageBitmap(bmp);
            });
        });
    }

    void shutdown() {
        pool.shutdownNow();
    }

    private Bitmap decode(String uri) {
        byte[] bytes;
        try {
            bytes = read(uri);
        } catch (IOException | RuntimeException e) {
            return null;
        }
        if (bytes == null) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 1;
        while (bounds.outWidth / (opts.inSampleSize * 2) >= TARGET_WIDTH) opts.inSampleSize *= 2;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    private byte[] read(String uri) throws IOException {
        if (uri.startsWith("http://") || uri.startsWith("https://")) {
            HttpURLConnection conn = (HttpURLConnection) new URL(uri).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            try (InputStream in = conn.getInputStream()) {
                return drain(in);
            } finally {
                conn.disconnect();
            }
        }
        try (InputStream in = context.getContentResolver().openInputStream(Uri.parse(uri))) {
            return in == null ? null : drain(in);
        }
    }

    private static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > 4 * 1024 * 1024) return null;
        }
        return out.toByteArray();
    }
}
