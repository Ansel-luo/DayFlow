package com.luohaowen.dayflow;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

public class NightPlanActivity extends Activity {
    public static volatile boolean isVisible = false;

    private EventDb db;
    private LocalDate tomorrow;
    private boolean leavingForEdit;
    private LinearLayout interruptedContainer;
    private TextView tvInterruptedHeader;
    private LinearLayout planContainer;
    private TextView tvNightPlanHeader;
    private TextView btnComplete;
    private TextView btnAdd;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = EventDb.get(this);
        tomorrow = LocalDate.now().plusDays(1);
        configureWindow();
        setContentView(R.layout.activity_night_plan);
        interruptedContainer = findViewById(R.id.interruptedContainer);
        tvInterruptedHeader = findViewById(R.id.tvInterruptedHeader);
        planContainer = findViewById(R.id.nightPlanContainer);
        tvNightPlanHeader = findViewById(R.id.tvNightPlanHeader);
        btnComplete = findViewById(R.id.btnNightComplete);
        btnAdd = findViewById(R.id.btnNightAdd);
        ((TextView) findViewById(R.id.tvNightDate)).setText("明天 " + TimeUtils.dateFull(tomorrow));
        btnAdd.setOnClickListener(v -> openEditorForTomorrow());
        btnComplete.setOnClickListener(v -> completePlan());
    }

    private void configureWindow() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
    }

    private void applyImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    protected void onResume() {
        super.onResume();
        isVisible = true;
        leavingForEdit = false;
        applyImmersive();
        reload();
    }

    @Override
    protected void onPause() {
        if (!leavingForEdit) {
            isVisible = false;
        }
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersive();
        }
    }

    private void reload() {
        List<Event> interrupted = db.getUnresolvedInterrupts();
        interruptedContainer.removeAllViews();
        tvInterruptedHeader.setVisibility(interrupted.isEmpty() ? View.GONE : View.VISIBLE);
        tvInterruptedHeader.setText("先处理被打断的任务（" + interrupted.size() + "）");
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Event event : interrupted) {
            View row = inflater.inflate(R.layout.item_night_interrupt, interruptedContainer, false);
            ((TextView) row.findViewById(R.id.tvNightInterruptTitle)).setText(event.title);
            ((TextView) row.findViewById(R.id.tvNightInterruptTime)).setText(
                    TimeUtils.rangeText(event) + " · 打断计时 " + TimeUtils.mmss(
                            (event.interruptAccumulatedMs + Math.max(0L,
                                    event.interruptStartedAt > 0
                                            ? System.currentTimeMillis() - event.interruptStartedAt : 0)) / 1000L));
            row.findViewById(R.id.btnNightSwitch).setOnClickListener(v -> resolveInterrupt(event, "switch"));
            row.findViewById(R.id.btnNightSpecial).setOnClickListener(v -> resolveInterrupt(event, "special"));
            interruptedContainer.addView(row);
        }

        List<Event> tomorrowEvents = db.getByDate(tomorrow.toString());
        planContainer.removeAllViews();
        tvNightPlanHeader.setText("明天的计划（" + tomorrowEvents.size() + "）");
        if (tomorrowEvents.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("明天还没有安排，先新建一件事。");
            empty.setTextColor(getColor(R.color.ink_mute));
            empty.setTextSize(14f);
            empty.setPadding(0, dp(4), 0, dp(8));
            planContainer.addView(empty);
        } else {
            for (Event event : tomorrowEvents) {
                TextView row = new TextView(this);
                row.setText("  " + (Event.KIND_POINT.equals(event.kind)
                        ? "⏰ " + TimeUtils.timeText(event.startAt)
                        : TimeUtils.rangeText(event)) + " · " + event.title);
                row.setTextColor(getColor(R.color.ink));
                row.setTextSize(15f);
                row.setBackgroundResource(R.drawable.bg_row_soft);
                row.setPadding(dp(12), dp(12), dp(12), dp(12));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(8);
                row.setLayoutParams(lp);
                planContainer.addView(row);
            }
        }
        boolean canComplete = interrupted.isEmpty() && !tomorrowEvents.isEmpty();
        btnComplete.setEnabled(canComplete);
        btnComplete.setAlpha(canComplete ? 1f : 0.45f);
        btnComplete.setText(canComplete ? "完成安排"
                : (!interrupted.isEmpty() ? "先处理被打断的任务" : "先安排明天至少一件事"));
    }

    private void resolveInterrupt(Event event, String kind) {
        db.resolveInterrupt(event.id, kind, System.currentTimeMillis());
        openEditorForResolution(kind);
    }

    private void openEditorForResolution(String kind) {
        leavingForEdit = true;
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
        startActivity(intent);
    }

    private void openEditorForTomorrow() {
        leavingForEdit = true;
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_DATE, tomorrow.toString());
        startActivity(intent);
    }

    private void completePlan() {
        List<Event> interrupted = db.getUnresolvedInterrupts();
        List<Event> tomorrowEvents = db.getByDate(tomorrow.toString());
        if (!interrupted.isEmpty()) {
            Toast.makeText(this, "先处理被打断的任务", Toast.LENGTH_SHORT).show();
            return;
        }
        if (tomorrowEvents.isEmpty()) {
            Toast.makeText(this, "先安排明天至少一件事", Toast.LENGTH_SHORT).show();
            return;
        }
        NightPlanService.stop(this);
        isVisible = false;
        finish();
    }

    @Override
    public void onBackPressed() {
        Toast.makeText(this, "先完成明天的计划，闹钟才会停止。", Toast.LENGTH_SHORT).show();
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

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false);
            setTurnScreenOn(false);
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
