package com.luohaowen.dayflow;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Random;

public class StartGateActivity extends ThemedActivity {
    public static final String EXTRA_EVENT_ID = "event_id";
    private static final String EXTRA_MANUAL = "manual";
    static long visibleId = -1L;
    private boolean manual;

    static Intent manual(Context context, long id) {
        return new Intent(context, StartGateActivity.class).putExtra(EXTRA_EVENT_ID, id)
                .putExtra(EXTRA_MANUAL, true);
    }

    static Intent alarm(Context context, long id) {
        return new Intent(context, StartGateActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_EVENT_ID, id);
    }

    static boolean canConfirm(Event event, long now, boolean manual) {
        return event != null && StudyStats.isStudy(event) && !event.completed && !event.bad
                && event.studyStartedAt <= 0 && event.endAt > now
                && (manual || (!event.startDeferred && event.startAt <= now));
    }

    private EventDb db;
    private long eventId = -1L;
    private Event event;
    private EditText etAnswer;
    private TextView tvQuestion;
    private TextView tvFeedback;
    private TextView btnCheck;
    private TextView btnConfirm;
    private Switch switchAlarm;
    private int answer;
    private boolean solved;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        event = db.getById(eventId);
        manual = getIntent().getBooleanExtra(EXTRA_MANUAL, false);
        if (!canConfirm(event, System.currentTimeMillis(), manual)) {
            finish();
            return;
        }
        if (!manual) configureWindow();
        setContentView(R.layout.activity_start_gate);
        ((TextView) findViewById(R.id.tvGateTaskTitle)).setText(event.title);
        ((TextView) findViewById(R.id.tvGateTaskTime)).setText(TimeUtils.rangeText(event));
        etAnswer = findViewById(R.id.etGateAnswer);
        tvQuestion = findViewById(R.id.tvGateQuestion);
        tvFeedback = findViewById(R.id.tvGateFeedback);
        btnCheck = findViewById(R.id.btnGateCheck);
        btnConfirm = findViewById(R.id.btnGateConfirm);
        switchAlarm = findViewById(R.id.switchGateAlarm);
        switchAlarm.setChecked(event.remind);
        ((View) switchAlarm.getParent()).setVisibility(manual ? View.GONE : View.VISIBLE);
        findViewById(R.id.btnGateBack).setOnClickListener(v -> defer());
        findViewById(R.id.btnGateLater).setOnClickListener(v -> defer());
        if (manual) {
            findViewById(R.id.btnGateLater).setVisibility(View.GONE);
            ((TextView) findViewById(R.id.tvGateHint)).setText(event.startAt > System.currentTimeMillis()
                    ? "提前开始会从确认时计时，原计划与结束时间不变。返回可取消。"
                    : "确认后才会开始计时。返回后可再点日程卡片进入。");
        }
        switchAlarm.setOnCheckedChangeListener((buttonView, isChecked) -> {
            StartGateService.setSoundEnabled(eventId, isChecked);
            db.setStartRemind(eventId, isChecked);
            event.remind = isChecked;
            if (!isChecked) {
                Toast.makeText(this, "已关闭开始时闹钟声音", Toast.LENGTH_SHORT).show();
            }
        });
        btnCheck.setOnClickListener(v -> checkAnswer());
        btnConfirm.setOnClickListener(v -> confirmStart());
        newQuestion();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (intent.getLongExtra(EXTRA_EVENT_ID, -1L) != eventId
                || intent.getBooleanExtra(EXTRA_MANUAL, false) != manual) {
            setIntent(intent);
            recreate();
        }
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
        applyImmersive();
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

    private void newQuestion() {
        Random random = new Random();
        int op = random.nextInt(4);
        int a;
        int b;
        String symbol;
        if (op == 0) {
            a = 18 + random.nextInt(72);
            b = 16 + random.nextInt(64);
            answer = a + b;
            symbol = "+";
        } else if (op == 1) {
            a = 42 + random.nextInt(58);
            b = 13 + random.nextInt(a - 22);
            answer = a - b;
            symbol = "−";
        } else if (op == 2) {
            a = 12 + random.nextInt(18);
            b = 3 + random.nextInt(7);
            answer = a * b;
            symbol = "×";
        } else {
            b = 3 + random.nextInt(7);
            int quotient = 4 + random.nextInt(9);
            a = b * quotient;
            answer = quotient;
            symbol = "÷";
        }
        tvQuestion.setText(a + " " + symbol + " " + b + " = ?");
        solved = false;
        btnConfirm.setEnabled(false);
        btnConfirm.setAlpha(0.4f);
        tvFeedback.setText("");
        etAnswer.setEnabled(true);
        btnCheck.setEnabled(true);
        etAnswer.setText("");
    }

    private void checkAnswer() {
        if (solved) {
            return;
        }
        String text = etAnswer.getText().toString().trim();
        if (text.isEmpty()) {
            tvFeedback.setText("先填上答案");
            return;
        }
        int value;
        try {
            value = Integer.parseInt(text);
        } catch (Exception ex) {
            tvFeedback.setText("请填写整数");
            return;
        }
        if (value == answer) {
            solved = true;
            tvFeedback.setText("答案正确，请点「确认开始」");
            btnConfirm.setEnabled(true);
            btnConfirm.setAlpha(1f);
            etAnswer.setEnabled(false);
            btnCheck.setEnabled(false);
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(etAnswer.getWindowToken(), 0);
            }
        } else {
            tvFeedback.setText("答案不对，换一题再试");
            newQuestion();
            tvFeedback.setText("答案不对，换一题再试");
            etAnswer.requestFocus();
        }
    }

    private void defer() {
        // 提前进入后返回，不取消原定开始提醒；到点后只停止开始提醒，保留结束闹钟。
        if (db.deferStudyStart(eventId, System.currentTimeMillis())) {
            StartGateService.stop(this, eventId);
        }
        finish();
    }

    private void confirmStart() {
        if (!solved) {
            tvFeedback.setText("先答对题目，再点确认开始");
            return;
        }
        long now = System.currentTimeMillis();
        Event started = db.confirmStudyStart(eventId, now);
        StartGateService.stop(this, eventId);
        if (started != null) {
            // 学习真正从确认开始；日程的显示开始时间同步到此刻。
            ReminderScheduler.prepareCheckTimes(started);
            db.update(started);
            ReminderScheduler.scheduleEvent(this, started);
            StudyTimerActivity.showTimerNotification(this, started);
            setResult(RESULT_OK);
            Toast.makeText(this, "学习已开始，正在后台计时", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        event = db.getById(eventId);
        if (!canConfirm(event, System.currentTimeMillis(), manual)) {
            finish();
            return;
        }
        visibleId = eventId;
        StartGateService.gateVisible(event);
        if (!manual) applyImmersive();
    }

    @Override
    protected void onPause() {
        if (visibleId == eventId) visibleId = -1L;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !manual) {
            applyImmersive();
        }
    }

    @Override
    public void onBackPressed() {
        defer();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!manual && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE)) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
