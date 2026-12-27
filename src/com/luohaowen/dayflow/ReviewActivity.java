package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class ReviewActivity extends Activity {
    public static final String EXTRA_EVENT_ID = "event_id";
    public static final String EXTRA_FORCE = "force";
    public static volatile boolean isVisible = false;

    private EventDb db;
    private long eventId = -1L;
    private boolean force;
    private Event event;
    private boolean study;
    private boolean finishingBySave;

    private EditText etMinutes;
    private TextView tvRatioPreview;
    private TextView tvReviewTitle;
    private TextView tvReviewHint;
    private TextView tvBreakInfo;
    private TextView btnInterrupt;
    private TextView tvTaskTime;
    private View minuteAdjustRow;
    private View btnBack;
    private TextView btnSaveReview;
    private View btnEditEvent;
    private AlarmTone localTone;
    private final Handler breakHandler = new Handler(Looper.getMainLooper());
    private final Runnable breakTicker = new Runnable() {
        @Override
        public void run() {
            if (study && !force && event != null && event.breakStartedAt > 0) {
                updateBreakUi();
                updateRatioPreview();
                breakHandler.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        force = getIntent().getBooleanExtra(EXTRA_FORCE, false);
        db.stopExpiredBreaks(System.currentTimeMillis());
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        study = Event.TYPE_STUDY.equals(event.taskType) && !Event.KIND_POINT.equals(event.kind);
        configureWindow();
        setContentView(R.layout.activity_review);
        bindViews();
        bindEventTexts();
        bindActions();
    }

    private void configureWindow() {
        Window window = getWindow();
        if (force) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true);
                setTurnScreenOn(true);
            } else {
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            applyImmersive();
        } else {
            window.setStatusBarColor(getColor(R.color.bg));
            window.setNavigationBarColor(getColor(R.color.bg));
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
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

    private void bindViews() {
        etMinutes = findViewById(R.id.etMinutes);
        // 同一个 Activity 连续处理多个复盘时，不能恢复上一项的输入。
        etMinutes.setSaveEnabled(!requiresReview());
        tvRatioPreview = findViewById(R.id.tvRatioPreview);
        tvReviewTitle = findViewById(R.id.tvReviewTitle);
        tvReviewHint = findViewById(R.id.tvReviewHint);
        tvBreakInfo = findViewById(R.id.tvBreakInfo);
        btnInterrupt = findViewById(R.id.btnInterrupt);
        tvTaskTime = findViewById(R.id.tvTaskTime);
        minuteAdjustRow = findViewById(R.id.minuteAdjustRow);
        btnBack = findViewById(R.id.btnBack);
        btnSaveReview = findViewById(R.id.btnSaveReview);
        btnEditEvent = findViewById(R.id.btnEditEvent);
    }

    private boolean requiresReview() {
        return force || (study && event.completed && !event.reviewed);
    }

    private void bindEventTexts() {
        tvReviewTitle.setText(force ? "结束复盘 · 填完才停闹钟"
                : (study ? "认真学习复盘" : "实际用时"));
        btnBack.setVisibility(requiresReview() ? View.GONE : View.VISIBLE);
        btnEditEvent.setVisibility(requiresReview() ? View.GONE : View.VISIBLE);

        ((TextView) findViewById(R.id.tvTaskTitle)).setText(event.title);
        tvTaskTime.setText(TimeUtils.rangeText(event));
        TextView tvPlan = findViewById(R.id.tvPlanTime);
        TextView tvCheck = findViewById(R.id.tvCheckSummary);
        TextView tvQuestion = findViewById(R.id.tvQuestion);

        if (study) {
            int original = StudyStats.originalMinutes(event);
            tvPlan.setText(original > 0 ? "原计划 " + TimeUtils.timeText(event.planStartAt) + " – "
                    + TimeUtils.timeText(event.planEndAt) + " · " + TimeUtils.minutesText(original)
                    : event.planKind.isEmpty() ? "旧版记录 · 原计划未知" : "无固定时长 · 只统计认真学习占比");
            if (event.checkYes + event.checkNo > 0) {
                tvCheck.setText("随机抽查：在认真学习 " + event.checkYes + " 次 · 没认真 " + event.checkNo + " 次");
            } else {
                tvCheck.setText("随机抽查：本次暂无记录");
            }
            tvCheck.setVisibility(View.VISIBLE);
            tvQuestion.setText("这段任务里，你认真学习了多少分钟？");
            tvReviewHint.setText(force
                    ? "未填写完成前，闹钟会持续响铃并自动调大音量，也不能离开本页面。"
                    : "可以随时回来调整；休息时间会自动从认真学习上限里扣除。");
            boolean neverStarted = event.studyStartedAt <= 0;
            boolean lockedZero = neverStarted && (Event.KIND_RANGE.equals(event.planKind)
                    || (!event.reviewed && (force || event.completed)));
            btnSaveReview.setText(force ? "保存并停止闹钟" : "保存认真学习时间");
            if (lockedZero) {
                etMinutes.setEnabled(false);
                etMinutes.setText("0");
                etMinutes.setTextColor(getColor(R.color.ink_mute));
                minuteAdjustRow.setVisibility(View.GONE);
                tvQuestion.setText(event.completed ? "没有确认开始学习，本次认真学习只能记为 0 分钟"
                        : "确认开始并结束学习后，再填写认真学习时间");
                tvReviewHint.setText(event.completed ? "未开始的学习任务只能记录 0 分钟。"
                        : "尚未开始计时，原计划仍会保留。");
                if (!event.completed && !force) btnSaveReview.setVisibility(View.GONE);
                btnSaveReview.setText(force ? "保存 0 分钟并停止闹钟" : "保存 0 分钟");
            } else {
                etMinutes.setEnabled(true);
                etMinutes.setTextColor(getColor(R.color.ink));
                minuteAdjustRow.setVisibility(View.VISIBLE);
                if (requiresReview()) {
                    etMinutes.setText("");
                    etMinutes.setHint("请填写分钟数");
                    if (!force) {
                        tvReviewHint.setText("计时已结束，请填写实际认真学习的时间后保存。");
                    }
                } else if (event.reviewed) {
                    etMinutes.setText(String.valueOf(event.actualStudyMinutes));
                } else {
                    int prefixed = event.actualStudyMinutes;
                    if (prefixed <= 0) {
                        long elapsed = TimeUtils.timerElapsedMs(event, System.currentTimeMillis());
                        prefixed = elapsed > 0 ? (int) Math.ceil(elapsed / 60_000.0) : 0;
                    }
                    etMinutes.setText(prefixed > 0 ? String.valueOf(prefixed) : "");
                }
            }
        } else {
            tvPlan.setText("计划时长：" + TimeUtils.minutesText(
                    TimeUtils.minutesBetween(event.startAt, event.endAt)));
            tvCheck.setVisibility(View.GONE);
            tvQuestion.setText("这件事实际做了多少分钟？");
            tvReviewHint.setText("这里只记录实际做了多久，不计入学习时长和认真学习占比。");
            btnSaveReview.setText("保存实际用时");
            if (event.actualDoingMinutes > 0) {
                etMinutes.setText(String.valueOf(event.actualDoingMinutes));
            } else {
                etMinutes.setText("");
            }
        }
        updateBreakUi();
        updateRatioPreview();
        updateInterruptButton();
    }

    private void bindActions() {
        btnBack.setOnClickListener(v -> {
            if (!requiresReview()) {
                finish();
            }
        });
        btnSaveReview.setOnClickListener(v -> saveReview());
        btnEditEvent.setOnClickListener(v -> {
            if (requiresReview()) {
                return;
            }
            Intent intent = new Intent(this, EditActivity.class);
            intent.putExtra(EditActivity.EXTRA_EVENT_ID, eventId);
            startActivity(intent);
            finish();
        });
        btnInterrupt.setOnClickListener(v -> {
            Intent intent = new Intent(this, InterruptActivity.class);
            intent.putExtra(InterruptActivity.EXTRA_EVENT_ID, eventId);
            startActivity(intent);
        });
        findViewById(R.id.btnMinus10).setOnClickListener(v -> adjustMinutes(-10));
        findViewById(R.id.btnMinus5).setOnClickListener(v -> adjustMinutes(-5));
        findViewById(R.id.btnPlus5).setOnClickListener(v -> adjustMinutes(5));
        findViewById(R.id.btnPlus10).setOnClickListener(v -> adjustMinutes(10));
        etMinutes.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateRatioPreview();
            }
        });
    }

    private void updateInterruptButton() {
        if (btnInterrupt == null || event == null) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean visible = study && !force && !event.completed
                && event.studyStartedAt > 0
                && now >= event.startAt && now < event.endAt;
        btnInterrupt.setVisibility(visible ? View.VISIBLE : View.GONE);
        btnInterrupt.setText(event.interrupted && !event.interruptResolved
                ? "打断计时中 · 点击查看" : "任务打断");
    }

    private void updateBreakUi() {
        if (!study) {
            tvBreakInfo.setVisibility(View.GONE);
            breakHandler.removeCallbacks(breakTicker);
            return;
        }
        long now = System.currentTimeMillis();
        int breakMin = TimeUtils.breakMinutes(event, now);
        int effective = TimeUtils.reviewLimit(event, now);
        String activeText = "";
        if (event.breakStartedAt > 0) {
            long elapsed = Math.max(0L, Math.min(now, event.endAt) - event.breakStartedAt) / 1000L;
            activeText = " · 休息中 " + TimeUtils.mmss(elapsed);
        }
        tvBreakInfo.setVisibility(View.VISIBLE);
        tvBreakInfo.setText("已休息 " + TimeUtils.minutesText(breakMin)
                + " · 认真学习上限 " + TimeUtils.minutesText(effective) + activeText);
        breakHandler.removeCallbacks(breakTicker);
        if (event.breakStartedAt > 0 && !force) {
            breakHandler.postDelayed(breakTicker, 1000L);
        }
    }

    private int currentMinutes() {
        String text = etMinutes.getText().toString().trim();
        if (text.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Math.min(1440, Integer.parseInt(text)));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void adjustMinutes(int delta) {
        int value = Math.max(0, Math.min(1440, currentMinutes() + delta));
        etMinutes.setText(String.valueOf(value));
        etMinutes.setSelection(etMinutes.getText().length());
    }

    private void updateRatioPreview() {
        String text = etMinutes.getText().toString().trim();
        if (text.isEmpty()) {
            tvRatioPreview.setText(study ? "计划完成率 --   认真学习占比 --" : "实际用时：--");
            return;
        }
        int minutes = currentMinutes();
        if (study) {
            long now = System.currentTimeMillis();
            int effective = TimeUtils.reviewLimit(event, now);
            if (minutes > effective) {
                tvRatioPreview.setText("已超过认真学习上限 " + TimeUtils.minutesText(effective));
                return;
            }
            int original = StudyStats.originalMinutes(event);
            tvRatioPreview.setText("计划完成率 " + TimeUtils.ratioText(Math.min(minutes, original), original)
                    + "   认真学习占比 " + StudyStats.focusRatio(event, minutes, now));
        } else {
            tvRatioPreview.setText("实际用时 " + TimeUtils.minutesText(minutes) + "（不计入学习统计）");
        }
    }

    private void saveReview() {
        String text = etMinutes.getText().toString().trim();
        if (text.isEmpty()) {
            etMinutes.setError("请填写分钟数");
            etMinutes.requestFocus();
            Toast.makeText(this, "先填写分钟数才能保存", Toast.LENGTH_SHORT).show();
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(text);
        } catch (Exception ignored) {
            etMinutes.setError("请填写数字");
            return;
        }
        if (minutes < 0 || minutes > 1440) {
            etMinutes.setError("请填写 0–1440 分钟");
            return;
        }
        boolean lockedZero = study && event != null && event.studyStartedAt <= 0
                && !event.reviewed && (force || event.completed);
        if (lockedZero) {
            minutes = 0;
        }

        long now = System.currentTimeMillis();
        if (study) {
            db.stopBreak(eventId, now);
        }
        Event latest = db.getById(eventId);
        if (latest == null) {
            finish();
            return;
        }
        event = latest;
        if (study) {
            int effective = TimeUtils.reviewLimit(event, now);
            if (minutes > effective) {
                etMinutes.setError("认真学习上限是 " + effective + " 分钟");
                Toast.makeText(this, "已扣除休息时间，认真学习上限是 "
                        + TimeUtils.minutesText(effective), Toast.LENGTH_LONG).show();
                updateBreakUi();
                updateRatioPreview();
                return;
            }
            boolean clearBad = !latest.bad || minutes > 0;
            db.updateStudyReview(eventId, minutes, clearBad);
            if (clearBad) {
                db.consumeSource(latest);
            }
        } else {
            db.updateDoingMinutes(eventId, minutes);
            if (minutes > 0) {
                db.consumeSource(latest);
            }
        }
        finishingBySave = true;

        if (force) {
            AlarmSoundService.stop(this);
            if (localTone != null) {
                localTone.stop();
                localTone = null;
            }
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(AlarmSoundService.FSI_NOTIFICATION_ID);
                manager.cancel(ReminderReceiver.notificationId(eventId, 2));
            }
        }
        Toast.makeText(this, study ? "认真学习时间已保存" : "实际用时已保存", Toast.LENGTH_SHORT).show();
        if (requiresReview()) {
            long pending = db.pendingTimerReview();
            if (pending > 0) {
                setIntent(new Intent(this, ReviewActivity.class).putExtra(EXTRA_EVENT_ID, pending));
                recreate();
                return;
            }
        }
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        isVisible = true;
        if (force) {
            applyImmersive();
            ensureForceAlarmRunning();
            cancelForceBanners();
        } else {
            Event latest = db.getById(eventId);
            if (latest != null) {
                event = latest;
                study = Event.TYPE_STUDY.equals(event.taskType) && !Event.KIND_POINT.equals(event.kind);
                updateBreakUi();
                updateRatioPreview();
                updateInterruptButton();
            }
        }
    }

    private void cancelForceBanners() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(AlarmSoundService.FSI_NOTIFICATION_ID);
            manager.cancel(ReminderReceiver.notificationId(eventId, 2));
        }
    }

    private void ensureForceAlarmRunning() {
        try {
            AlarmSoundService.startForce(this, eventId);
        } catch (Exception ex) {
            if (localTone == null) {
                localTone = new AlarmTone(this);
            }
            localTone.start(event.endSoundUri);
        }
    }

    @Override
    protected void onPause() {
        isVisible = false;
        breakHandler.removeCallbacks(breakTicker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        isVisible = false;
        breakHandler.removeCallbacks(breakTicker);
        if (localTone != null) {
            localTone.stop();
            localTone = null;
        }
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && force) {
            applyImmersive();
        }
    }

    @Override
    public void onBackPressed() {
        if (requiresReview() && !finishingBySave) {
            Toast.makeText(this, "请先填写并保存认真学习时间", Toast.LENGTH_SHORT).show();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (force && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE)) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        long newId = intent.getLongExtra(EXTRA_EVENT_ID, -1L);
        if (newId != -1L && newId != eventId) {
            setIntent(intent);
            recreate();
        } else if (!force && intent.getBooleanExtra(EXTRA_FORCE, false)) {
            setIntent(intent);
            recreate();
        }
    }
}
