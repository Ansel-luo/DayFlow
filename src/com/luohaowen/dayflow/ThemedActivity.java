package com.luohaowen.dayflow;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/** 在加载布局和对话框之前选择日序自己的配色，不改变手机的系统主题。 */
abstract class ThemedActivity extends Activity {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        applyOverrideConfiguration(themeOverride(base));
    }

    // 分页宿主继承 ActivityGroup，也使用同一份配置。只覆盖夜间模式位。
    static Configuration themeOverride(Context base) {
        Configuration config = new Configuration();
        config.uiMode = WallpaperSettings.isDark(base)
                ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        return config;
    }
}
