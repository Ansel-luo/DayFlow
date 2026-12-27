package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class GoalEditActivity extends Activity {
    public static final String EXTRA_GOAL_ID = "goal_id";

    private EventDb db;
    private long goalId = -1L;
    private Goal goal;
    private EditText etGoalTitle;
    private View btnDeleteGoal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_goal_edit);
        db = EventDb.get(this);
        goalId = getIntent().getLongExtra(EXTRA_GOAL_ID, -1L);
        etGoalTitle = findViewById(R.id.etGoalTitle);
        btnDeleteGoal = findViewById(R.id.btnDeleteGoal);
        if (goalId > 0) {
            goal = db.getGoal(goalId);
            if (goal == null) {
                finish();
                return;
            }
            etGoalTitle.setText(goal.title);
            ((TextView) findViewById(R.id.tvGoalEditTitle)).setText("编辑目标");
            btnDeleteGoal.setVisibility(View.VISIBLE);
        }
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSaveGoal).setOnClickListener(v -> saveGoal());
        btnDeleteGoal.setOnClickListener(v -> confirmDelete());
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void saveGoal() {
        String title = etGoalTitle.getText().toString().trim();
        if (title.isEmpty()) {
            etGoalTitle.setError("写下你的目标");
            etGoalTitle.requestFocus();
            return;
        }
        if (goal == null) {
            Goal g = new Goal();
            g.title = title;
            g.targetDate = "";
            db.insertGoal(g);
        } else {
            goal.title = title;
            goal.targetDate = "";
            db.updateGoal(goal);
        }
        Toast.makeText(this, "目标已保存", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void confirmDelete() {
        if (goal == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("删除这个目标？")
                .setMessage(goal.title)
                .setPositiveButton("删除", (dialog, which) -> {
                    db.deleteGoal(goal.id);
                    GoalScheduler.cancelGoal(this, goal.id);
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
