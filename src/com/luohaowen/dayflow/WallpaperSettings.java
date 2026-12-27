package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;

final class WallpaperSettings implements Application.ActivityLifecycleCallbacks {
    private static final String PREFS = "dayflow_prefs";
    static final String KEY_URI = "wallpaper_uri";
    static final String KEY_ALPHA = "wallpaper_alpha";
    private static final String KEY_DARK = "dark_theme";
    static final int DEFAULT_ALPHA = 60;

    private static final WeakHashMap<ImageView, Boolean> layers = new WeakHashMap<>();
    private static final Executor decoder = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static String requestedUri = "";
    private static Bitmap bitmap;

    @Override
    public void onActivityResumed(Activity activity) {
        // 四个主页共享分页容器外的壁纸，裁切范围仍为底部导航上方的可见区域。
        FrameLayout content = activity.findViewById(activity instanceof PagerHostActivity
                ? R.id.homePagerViewport : android.R.id.content);
        if (content == null || content.getChildCount() == 0) {
            return;
        }
        if (activity instanceof PageActivity && ((PageActivity) activity).isHostedPage()) {
            // 子窗口主题和布局根节点都有底色。独立打开的任务选择页仍使用自己的壁纸。
            activity.getWindow().setBackgroundDrawableResource(R.color.transparent);
            preparePage(content.getChildAt(0));
            return;
        }
        // Android 8.0 尚不支持主题里的 windowLightNavigationBar，重建时也会保留旧状态栏图标。
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) {
            View decor = activity.getWindow().getDecorView();
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags = decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(isDark(activity) ? flags & ~light : flags | light);
        }
        if (!(content.getChildAt(0) instanceof ImageView)
                || !layers.containsKey(content.getChildAt(0))) {
            content.setBackgroundColor(activity.getColor(R.color.bg));
            preparePage(content.getChildAt(0));
            ImageView layer = new ImageView(activity);
            layer.setScaleType(ImageView.ScaleType.CENTER_CROP);
            layer.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
            content.addView(layer, 0, new FrameLayout.LayoutParams(-1, -1));
            bind(layer);
        }
    }

    private static void preparePage(View root) {
        if (root.getBackground() == null) return;
        root.setBackground(null);
        // 仅在首次移除页面底色时处理直接覆在壁纸上的文字，跳过卡片和按钮。
        protectText(root, root.getResources().getDisplayMetrics().density * 1.5f,
                root.getContext().getColor(R.color.bg));
    }

    private static void protectText(View view, float radius, int color) {
        if (view.getBackground() != null && view.getBackground().getOpacity() != PixelFormat.TRANSPARENT) {
            return;
        }
        if (view instanceof TextView) {
            ((TextView) view).setShadowLayer(radius, 0, 0, color);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                protectText(group.getChildAt(i), radius, color);
            }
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

    static boolean isDark(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DARK, false);
    }

    static void setDark(Context context, boolean dark) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DARK, dark).apply();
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
