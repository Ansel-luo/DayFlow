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
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

public class NightPlanActivity extends Activity {
    public static volatile boolean isVisible = false;

    private EventDb db;
    private static final int RESOLVE_INTERRUPT = 4;
    private LocalDate today;
    private boolean planning;
    private long interruptId;
    private String interruptKind;
    private EditText reflection;
    private EditText adjustment;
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
        today = savedInstanceState == null ? LocalDate.now()
                : LocalDate.parse(savedInstanceState.getString("day"));
        tomorrow = today.plusDays(1);
        String[] notes = db.dayReview(today.toString());
        planning = notes != null && (savedInstanceState == null || savedInstanceState.getBoolean("planning"));
        if (savedInstanceState != null) {
            interruptId = savedInstanceState.getLong("interruptId");
            interruptKind = savedInstanceState.getString("interruptKind");
        }
        configureWindow();
        setContentView(R.layout.activity_night_plan);
        interruptedContainer = findViewById(R.id.interruptedContainer);
        tvInterruptedHeader = findViewById(R.id.tvInterruptedHeader);
        planContainer = findViewById(R.id.nightPlanContainer);
        tvNightPlanHeader = findViewById(R.id.tvNightPlanHeader);
        btnComplete = findViewById(R.id.btnNightComplete);
        btnAdd = findViewById(R.id.btnNightAdd);
        reflection = findViewById(R.id.etReflection);
        adjustment = findViewById(R.id.etAdjustment);
        if (notes != null) {
            reflection.setText(notes[0]);
            adjustment.setText(notes[1]);
        }
        findViewById(R.id.dayNotes).setVisibility(View.VISIBLE);
        findViewById(R.id.btnReturnReview).setOnClickListener(v -> changeStep(false));
        btnAdd.setOnClickListener(v -> openEditorForTomorrow());
        btnComplete.setOnClickListener(v -> {
            if (planning) completePlan();
            else confirmReview();
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("day", today.toString());
        outState.putBoolean("planning", planning);
        outState.putLong("interruptId", interruptId);
        outState.putString("interruptKind", interruptKind);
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
        long now = System.currentTimeMillis();
        db.stopExpiredBreaks(now);
        db.autoCompletePast(now);
        db.finishExpiredQuick(now);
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

    private void changeStep(boolean next) {
        planning = next;
        reload();
        ScrollView scroll = findViewById(R.id.nightScroll);
        scroll.scrollTo(0, 0);
        scroll.setAlpha(0f);
        scroll.animate().alpha(1f).setDuration(160).start();
    }

    private void confirmReview() {
        if (!db.getUnresolvedInterrupts().isEmpty()) {
            Toast.makeText(this, "先处理被打断的任务", Toast.LENGTH_SHORT).show();
            return;
        }
        for (Event event : dayRecords()) {
            if (StudyStats.needsReview(event)) {
                leavingForEdit = true;
                startActivity(new Intent(this, ReviewActivity.class)
                        .putExtra(ReviewActivity.EXTRA_EVENT_ID, event.id));
                return;
            }
        }
        db.saveDayReview(today.toString(), reflection.getText().toString().trim(),
                adjustment.getText().toString().trim());
        changeStep(true);
    }

    private List<Event> dayRecords() {
        return db.getRecords(today.toString(), today.toString());
    }

    private void reload() {
        List<Event> interrupted = db.getUnresolvedInterrupts();
        List<Event> records = dayRecords();
        boolean pending = records.stream().anyMatch(StudyStats::needsReview);
        if (pending || !interrupted.isEmpty()) planning = false;
        ((TextView) findViewById(R.id.tvNightTitle)).setText(planning ? "安排明天" : "复盘今天");
        ((TextView) findViewById(R.id.tvNightDate)).setText((planning ? "2 / 2    " : "1 / 2    ")
                + TimeUtils.dateFull(planning ? tomorrow : today));
        findViewById(R.id.dayReview).setVisibility(planning ? View.GONE : View.VISIBLE);
        findViewById(R.id.tomorrowStep).setVisibility(planning ? View.VISIBLE : View.GONE);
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

        if (!planning) {
            DayReviewActivity.bindDay(this, records, null);
            btnComplete.setEnabled(interrupted.isEmpty());
            btnComplete.setAlpha(interrupted.isEmpty() ? 1f : 0.45f);
            btnComplete.setText(!interrupted.isEmpty() ? "先处理被打断的任务"
                    : pending ? "先补填认真学习时间" : "确认复盘，安排明天");
            return;
        }
        LinearLayout carry = findViewById(R.id.carryContainer);
        carry.removeAllViews();
        for (Event event : records) {
            if (!StudyStats.failed(event) || event.movedTo != 0 || event.timerActive) continue;
            View row = inflater.inflate(R.layout.item_day_record, carry, false);
            ((TextView) row.findViewById(R.id.tvRecordTitle)).setText(event.title);
            ((TextView) row.findViewById(R.id.tvRecordDetail)).setText("今天未完成 · 点此重新安排到明天");
            row.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                    this, R.animator.action_press));
            row.setOnClickListener(v -> {
                leavingForEdit = true;
                startActivity(new Intent(this, EditActivity.class)
                        .putExtra(EditActivity.EXTRA_EVENT_ID, event.id)
                        .putExtra(EditActivity.EXTRA_MOVE_TO, tomorrow.toString()));
            });
            carry.addView(row);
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
                        ? "定时 " + TimeUtils.timeText(event.startAt)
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
        btnComplete.setEnabled(!tomorrowEvents.isEmpty());
        btnComplete.setAlpha(tomorrowEvents.isEmpty() ? 0.45f : 1f);
        btnComplete.setText(tomorrowEvents.isEmpty() ? "先安排明天至少一件事" : "完成安排");
    }

    private void resolveInterrupt(Event event, String kind) {
        interruptId = event.id;
        interruptKind = kind;
        leavingForEdit = true;
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_DATE, today.toString());
        intent.putExtra(EditActivity.EXTRA_DEFAULT_KIND, Event.KIND_RANGE);
        if ("special".equals(kind)) {
            intent.putExtra(EditActivity.EXTRA_PREFILL_TITLE, "特殊事件");
            intent.putExtra(EditActivity.EXTRA_DEFAULT_TASK_TYPE, Event.TYPE_OTHER);
        } else {
            intent.putExtra(EditActivity.EXTRA_PREFILL_TITLE, "换任务");
            intent.putExtra(EditActivity.EXTRA_DEFAULT_TASK_TYPE, Event.TYPE_STUDY);
        }
        startActivityForResult(intent, RESOLVE_INTERRUPT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == RESOLVE_INTERRUPT && resultCode == RESULT_OK && interruptId > 0) {
            db.resolveInterrupt(interruptId, interruptKind, System.currentTimeMillis());
            interruptId = 0;
        }
    }

    private void openEditorForTomorrow() {
        leavingForEdit = true;
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_DATE, tomorrow.toString());
        startActivity(intent);
    }

    private void completePlan() {
        if (db.dayReview(today.toString()) == null || !db.getUnresolvedInterrupts().isEmpty()
                || dayRecords().stream().anyMatch(StudyStats::needsReview)) {
            changeStep(false);
            return;
        }
        List<Event> tomorrowEvents = db.getByDate(tomorrow.toString());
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
        if (planning) changeStep(false);
        else Toast.makeText(this, "先复盘今天，再完成明天的安排", Toast.LENGTH_SHORT).show();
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
