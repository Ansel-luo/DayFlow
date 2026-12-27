package com.luohaowen.dayflow;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;

public class InterruptActivity extends Activity {
    public static final String EXTRA_EVENT_ID = "event_id";

    private EventDb db;
    private long eventId = -1L;
    private Event event;
    private TextView tvTimer;
    private TextView tvState;
    private TextView btnPause;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateTimer();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_interrupt);
        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        if (!event.interrupted || event.interruptResolved) {
            db.startInterrupt(eventId, System.currentTimeMillis());
            event = db.getById(eventId);
        }
        TextView tvTask = findViewById(R.id.tvInterruptTask);
        tvTimer = findViewById(R.id.tvInterruptTimer);
        tvState = findViewById(R.id.tvInterruptState);
        btnPause = findViewById(R.id.btnPauseInterrupt);
        if (event != null) {
            tvTask.setText(event.title);
        }
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        btnPause.setOnClickListener(v -> togglePause());
        findViewById(R.id.btnEndInterrupt).setOnClickListener(v -> endTimer());
        findViewById(R.id.btnSwitchTask).setOnClickListener(v -> resolveAndEdit("switch"));
        findViewById(R.id.btnSpecialEvent).setOnClickListener(v -> resolveAndEdit("special"));
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private long elapsedMs(Event e, long now) {
        long total = Math.max(0L, e.interruptAccumulatedMs);
        if (e.interruptStartedAt > 0) {
            total += Math.max(0L, now - e.interruptStartedAt);
        }
        return total;
    }

    private void updateTimer() {
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        long seconds = elapsedMs(event, System.currentTimeMillis()) / 1000L;
        tvTimer.setText(TimeUtils.mmss(seconds));
        boolean running = event.interruptStartedAt > 0;
        tvState.setText(running ? "打断计时中" : "打断计时已暂停");
        btnPause.setText(running ? "暂停计时" : "继续计时");
    }

    private void togglePause() {
        long now = System.currentTimeMillis();
        event = db.getById(eventId);
        if (event == null) {
            return;
        }
        if (event.interruptStartedAt > 0) {
            db.pauseInterrupt(eventId, now);
        } else {
            db.resumeInterrupt(eventId, now);
        }
        updateTimer();
    }

    private void endTimer() {
        db.finishInterruptTimer(eventId, System.currentTimeMillis());
        Toast.makeText(this, "已结束打断计时", Toast.LENGTH_SHORT).show();
        updateTimer();
    }

    private void resolveAndEdit(String kind) {
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_DATE, LocalDate.now().toString());
        intent.putExtra(EditActivity.EXTRA_DEFAULT_KIND, Event.KIND_RANGE);
        if ("special".equals(kind)) {
            intent.putExtra(EditActivity.EXTRA_PREFILL_TITLE, "特殊事件");
            intent.putExtra(EditActivity.EXTRA_DEFAULT_TASK_TYPE, Event.TYPE_OTHER);
        } else {
            intent.putExtra(EditActivity.EXTRA_PREFILL_TITLE, "换任务");
            intent.putExtra(EditActivity.EXTRA_DEFAULT_TASK_TYPE, Event.TYPE_STUDY);
        }
        startActivityForResult(intent, "special".equals(kind) ? 1 : 2);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == 1 || requestCode == 2) && resultCode == RESULT_OK) {
            db.resolveInterrupt(eventId, requestCode == 1 ? "special" : "switch",
                    System.currentTimeMillis());
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        event = db.getById(eventId);
        updateTimer();
        handler.postDelayed(ticker, 1000L);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }
}
