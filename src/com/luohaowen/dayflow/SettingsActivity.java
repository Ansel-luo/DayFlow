package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class SettingsActivity extends PageActivity {
    @Override
    public int pageIndex() {
        return PageNav.PAGE_SETTINGS;
    }
    private static final int REQ_PICK_IMAGE = 501;

    private ImageView ivPreview;
    private TextView tvEmpty;
    private TextView tvAlphaLabel;
    private SeekBar seekAlpha;
    private View btnRemoveWallpaper;

    private Switch switchAutoDnd;
    private TextView tvDndPermission;
    private TextView tvDndStart;
    private TextView tvDndEnd;
    private boolean updatingDndUi;
    private Switch switchNightPlan;
    private TextView tvNightPlanTime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_settings);
        ivPreview = findViewById(R.id.ivWallpaperPreview);
        tvEmpty = findViewById(R.id.tvWallpaperEmpty);
        tvAlphaLabel = findViewById(R.id.tvAlphaLabel);
        seekAlpha = findViewById(R.id.seekAlpha);
        btnRemoveWallpaper = findViewById(R.id.btnRemoveWallpaper);

        switchAutoDnd = findViewById(R.id.switchAutoDnd);
        tvDndPermission = findViewById(R.id.tvDndPermission);
        tvDndStart = findViewById(R.id.tvDndStart);
        tvDndEnd = findViewById(R.id.tvDndEnd);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnPickWallpaper).setOnClickListener(v -> pickWallpaper());
        btnRemoveWallpaper.setOnClickListener(v -> {
            WallpaperSettings.setUri(this, "");
            updatePreview();
            Toast.makeText(this, "已移除壁纸", Toast.LENGTH_SHORT).show();
        });

        int alpha = WallpaperSettings.getAlpha(this);
        seekAlpha.setProgress(alpha);
        updateAlphaLabel(alpha);
        seekAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateAlphaLabel(progress);
                WallpaperSettings.setAlpha(SettingsActivity.this, progress);
                ivPreview.setAlpha(progress / 100f);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        updatePreview();

        tvDndPermission.setOnClickListener(v -> openDndAccessSettings());
        switchAutoDnd.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingDndUi) {
                return;
            }
            if (isChecked && !DndScheduler.hasAccess(this)) {
                updatingDndUi = true;
                switchAutoDnd.setChecked(false);
                updatingDndUi = false;
                Toast.makeText(this, "请先授予免打扰权限", Toast.LENGTH_SHORT).show();
                openDndAccessSettings();
                return;
            }
            DndScheduler.setEnabled(this, isChecked);
            DndScheduler.sync(this);
            updateDndUi();
        });
        findViewById(R.id.rowDndStart).setOnClickListener(v -> pickDndStart());
        findViewById(R.id.rowDndEnd).setOnClickListener(v -> pickDndEnd());
        updateDndUi();

        switchNightPlan = findViewById(R.id.switchNightPlan);
        tvNightPlanTime = findViewById(R.id.tvNightPlanTime);
        switchNightPlan.setChecked(NightPlanScheduler.isEnabled(this));
        switchNightPlan.setOnCheckedChangeListener((buttonView, isChecked) -> {
            NightPlanScheduler.setEnabled(this, isChecked);
            updateNightPlanUi();
        });
        findViewById(R.id.rowNightPlanTime).setOnClickListener(v -> pickNightPlanTime());
        updateNightPlanUi();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateDndUi();
        if (DndScheduler.isEnabled(this)) {
            DndScheduler.sync(this);
        }
        updateNightPlanUi();
        NightPlanScheduler.sync(this);
    }

    private void updateNightPlanUi() {
        switchNightPlan.setChecked(NightPlanScheduler.isEnabled(this));
        tvNightPlanTime.setText(timeText(NightPlanScheduler.getMinutes(this)));
    }

    private void pickNightPlanTime() {
        int current = NightPlanScheduler.getMinutes(this);
        new TimePickerDialog(this, (view, hour, minute) -> {
            NightPlanScheduler.setMinutes(this, hour * 60 + minute);
            updateNightPlanUi();
        }, current / 60, current % 60, true).show();
    }

    private void updateAlphaLabel(int alpha) {
        tvAlphaLabel.setText("壁纸透明度：" + alpha + "%");
    }

    private void pickWallpaper() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_IMAGE);
        } catch (Exception ex) {
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.setType("image/*");
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(fallback, REQ_PICK_IMAGE);
            } catch (Exception also) {
                Toast.makeText(this, "没有可用的图片选择器", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_IMAGE || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        WallpaperSettings.setUri(this, uri.toString());
        updatePreview();
        Toast.makeText(this, "壁纸已更新", Toast.LENGTH_SHORT).show();
    }

    private void updatePreview() {
        String uriString = WallpaperSettings.getUri(this);
        boolean hasWallpaper = uriString != null && !uriString.trim().isEmpty();
        if (hasWallpaper) {
            try {
                ivPreview.setImageURI(Uri.parse(uriString));
                ivPreview.setVisibility(View.VISIBLE);
                ivPreview.setAlpha(WallpaperSettings.getAlpha(this) / 100f);
                tvEmpty.setVisibility(View.GONE);
                btnRemoveWallpaper.setVisibility(View.VISIBLE);
                return;
            } catch (Exception ignored) {
            }
        }
        ivPreview.setImageDrawable(null);
        ivPreview.setVisibility(View.GONE);
        tvEmpty.setVisibility(View.VISIBLE);
        btnRemoveWallpaper.setVisibility(View.GONE);
    }

    private void updateDndUi() {
        updatingDndUi = true;
        switchAutoDnd.setChecked(DndScheduler.isEnabled(this));
        updatingDndUi = false;
        boolean hasAccess = DndScheduler.hasAccess(this);
        tvDndPermission.setText(hasAccess ? "免打扰权限：已授权" : "免打扰权限：未授予，点此授权");
        tvDndPermission.setTextColor(getColor(hasAccess ? R.color.green : R.color.primary));
        tvDndStart.setText(timeText(DndScheduler.getStartMinutes(this)));
        tvDndEnd.setText(timeText(DndScheduler.getEndMinutes(this)));
    }

    private String timeText(int minutes) {
        return String.format(Locale.CHINA, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private void pickDndStart() {
        int current = DndScheduler.getStartMinutes(this);
        new TimePickerDialog(this, (view, hour, minute) -> {
            DndScheduler.setTimes(this, hour * 60 + minute, DndScheduler.getEndMinutes(this));
            if (DndScheduler.isEnabled(this)) {
                DndScheduler.sync(this);
            }
            updateDndUi();
        }, current / 60, current % 60, true).show();
    }

    private void pickDndEnd() {
        int current = DndScheduler.getEndMinutes(this);
        new TimePickerDialog(this, (view, hour, minute) -> {
            DndScheduler.setTimes(this, DndScheduler.getStartMinutes(this), hour * 60 + minute);
            if (DndScheduler.isEnabled(this)) {
                DndScheduler.sync(this);
            }
            updateDndUi();
        }, current / 60, current % 60, true).show();
    }

    private void openDndAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        } catch (Exception ex) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
                Toast.makeText(this, "请在系统设置中授予免打扰权限", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
