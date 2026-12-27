package com.luohaowen.dayflow;

import android.app.Activity;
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

public class StartGateActivity extends Activity {
    public static final String EXTRA_EVENT_ID = "event_id";
    public static volatile boolean isVisible = false;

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
    private boolean confirmed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        configureWindow();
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
        StartGateService.setSoundEnabled(event.remind);
        switchAlarm.setOnCheckedChangeListener((buttonView, isChecked) -> {
            StartGateService.setSoundEnabled(isChecked);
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
        if (intent.getLongExtra(EXTRA_EVENT_ID, -1L) != eventId) {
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

    private void confirmStart() {
        if (!solved) {
            tvFeedback.setText("先答对题目，再点确认开始");
            return;
        }
        confirmed = true;
        isVisible = false;
        long now = System.currentTimeMillis();
        Event started = db.confirmStudyStart(eventId, now);
        getSystemService(android.app.NotificationManager.class)
                .cancel(ReminderReceiver.notificationId(eventId, 1));
        StartGateService.stop(this);
        if (started != null) {
            // 学习真正从确认开始；日程的显示开始时间同步到此刻。
            ReminderScheduler.prepareCheckTimes(started);
            db.update(started);
            ReminderScheduler.scheduleEvent(this, started);
            StudyTimerActivity.showTimerNotification(this, started);
            Toast.makeText(this, "学习已开始，正在后台计时", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        event = db.getById(eventId);
        if (event == null || event.completed || event.studyStartedAt > 0) {
            // 结束时间已经让强制复盘接管，或者学习已经确认开始；不要把旧的开始页留在后面。
            isVisible = false;
            finish();
            return;
        }
        isVisible = true;
        applyImmersive();
    }

    @Override
    protected void onPause() {
        if (!confirmed) {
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

    @Override
    public void onBackPressed() {
        Toast.makeText(this, "先答对题目并确认开始。", Toast.LENGTH_SHORT).show();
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
