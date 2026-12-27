package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.IOException;
import java.io.InputStream;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;

final class WallpaperSettings implements Application.ActivityLifecycleCallbacks {
    private static final String PREFS = "dayflow_prefs";
    static final String KEY_URI = "wallpaper_uri";
    static final String KEY_ALPHA = "wallpaper_alpha";
    static final int DEFAULT_ALPHA = 60;

    private static final WeakHashMap<ImageView, Boolean> layers = new WeakHashMap<>();
    private static final Executor decoder = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static String requestedUri = "";
    private static Bitmap bitmap;

    @Override
    public void onActivityResumed(Activity activity) {
        if (activity instanceof PagerHostActivity) {
            return; // 宿主内四个子页面各有自己的背景
        }
        FrameLayout content = activity.findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) {
            return;
        }
        if (!(content.getChildAt(0) instanceof ImageView)
                || !layers.containsKey(content.getChildAt(0))) {
            content.setBackgroundColor(activity.getColor(R.color.bg));
            content.getChildAt(0).setBackground(null);
            ImageView layer = new ImageView(activity);
            layer.setScaleType(ImageView.ScaleType.CENTER_CROP);
            layer.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
            content.addView(layer, 0, new FrameLayout.LayoutParams(-1, -1));
            bind(layer);
        }
    }

    static void bind(ImageView layer) {
        layers.put(layer, true);
        Context app = layer.getContext().getApplicationContext();
        layer.setAlpha(getAlpha(app) / 100f);
        layer.setImageBitmap(bitmap);
        load(app, getUri(app));
    }

    static void previewAlpha(int alpha) {
        for (ImageView layer : layers.keySet()) {
            layer.setAlpha(alpha / 100f);
        }
    }

    private static void load(Context context, String uri) {
        if (uri.equals(requestedUri)) {
            return;
        }
        requestedUri = uri;
        if (uri.isEmpty()) {
            display(null);
            return;
        }
        Context app = context.getApplicationContext();
        decoder.execute(() -> {
            Bitmap result = decode(app, Uri.parse(uri));
            main.post(() -> {
                if (uri.equals(requestedUri)) {
                    display(result);
                }
            });
        });
    }

    private static void display(Bitmap result) {
        bitmap = result;
        for (ImageView layer : layers.keySet()) {
            layer.setImageBitmap(result);
        }
    }

    private static Bitmap decode(Context context, Uri uri) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        try {
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, opts);
            }
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 2560) {
                opts.inSampleSize *= 2;
            }
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (IOException | RuntimeException ex) {
            return null; // 图片被移除或授权失效，使用默认背景
        }
    }

    @Override public void onActivityCreated(Activity a, Bundle state) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
    @Override public void onActivityDestroyed(Activity a) {}

    static String getUri(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_URI, "");
    }

    static int getAlpha(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ALPHA, DEFAULT_ALPHA);
    }

    static void setUri(Context context, String uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_URI, uri).apply();
        load(context, uri);
    }

    static void setAlpha(Context context, int alpha) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_ALPHA, Math.max(0, Math.min(100, alpha))).apply();
    }
}
