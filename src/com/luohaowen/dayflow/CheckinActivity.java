package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

public class CheckinActivity extends Activity {
    public static volatile boolean isVisible = false;
    public static volatile long visibleEventId = -1L;
    public static final String EXTRA_EVENT_ID = "event_id";
    public static final String EXTRA_SLOT = "slot";
    public static final String EXTRA_NOTIF_ID = "notif_id";

    private EventDb db;
    private long eventId = -1L;
    private int notifId;
    private TextView tvCheckTaskTitle;
    private TextView tvCheckTaskTime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showWhenLockedCompat();
        setContentView(R.layout.activity_checkin);
        windowColor();

        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        notifId = getIntent().getIntExtra(EXTRA_NOTIF_ID, 0);
        cancelNotification(notifId);
        Event event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }

        tvCheckTaskTitle = findViewById(R.id.tvCheckTaskTitle);
        tvCheckTaskTime = findViewById(R.id.tvCheckTaskTime);
        bindEventTexts(event);

        findViewById(R.id.btnCheckYes).setOnClickListener(v -> answer(true));
        findViewById(R.id.btnCheckNo).setOnClickListener(v -> answer(false));
    }

    private void bindEventTexts(Event event) {
        tvCheckTaskTitle.setText(event.title);
        tvCheckTaskTime.setText(TimeUtils.rangeText(event));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        long newId = intent.getLongExtra(EXTRA_EVENT_ID, -1L);
        int newNotifId = intent.getIntExtra(EXTRA_NOTIF_ID, 0);
        if (newId < 0) {
            return;
        }
        eventId = newId;
        notifId = newNotifId;
        cancelNotification(newNotifId);
        Event event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        bindEventTexts(event);
    }

    private void cancelNotification(int id) {
        if (id == 0) {
            return;
        }
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(id);
        }
    }

    private void showWhenLockedCompat() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private void windowColor() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void answer(boolean yes) {
        Event event = db.getById(eventId);
        if (event != null) {
            db.incrementCheck(eventId, yes);
        }
        cancelNotification(notifId);
        CheckinService.stop(this);
        Toast.makeText(this, yes ? "已记录：在认真学习" : "已记录：没有认真学习", Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Event current = db.getById(eventId);
        if (current == null || current.completed) {
            isVisible = false;
            visibleEventId = -1L;
            finish();
            return;
        }
        isVisible = true;
        visibleEventId = eventId;
    }

    @Override
    protected void onPause() {
        isVisible = false;
        visibleEventId = -1L;
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        Toast.makeText(this, "先回答「刚才在认真学习吗」才能离开。", Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
