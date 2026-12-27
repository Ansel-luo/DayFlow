package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

public class GoalActivity extends Activity {
    private EventDb db;
    private LinearLayout goalsContainer;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_goal);
        db = EventDb.get(this);
        goalsContainer = findViewById(R.id.goalsContainer);
        tvEmpty = findViewById(R.id.tvGoalsEmpty);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAddGoal).setOnClickListener(v -> {
            Intent intent = new Intent(this, GoalEditActivity.class);
            startActivity(intent);
        });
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
        loadGoals();
    }

    private void loadGoals() {
        List<Goal> goals = db.getGoals();
        goalsContainer.removeAllViews();
        tvEmpty.setVisibility(goals.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Goal goal : goals) {
            View row = inflater.inflate(R.layout.item_goal, goalsContainer, false);
            TextView tvTitle = row.findViewById(R.id.tvGoalRowTitle);
            TextView tvDeadline = row.findViewById(R.id.tvGoalRowDeadline);
            tvTitle.setText(goal.title);
            tvDeadline.setText("总目标");
            tvDeadline.setVisibility(View.GONE);
            View edit = row.findViewById(R.id.btnGoalEdit);
            View delete = row.findViewById(R.id.btnGoalDelete);
            edit.setOnClickListener(v -> openEditor(goal.id));
            delete.setOnClickListener(v -> confirmDelete(goal));
            row.setOnClickListener(v -> openEditor(goal.id));
            goalsContainer.addView(row);
        }
    }

    private String deadlineText(Goal goal) {
        if (goal.targetDate == null || goal.targetDate.trim().isEmpty()) {
            return "无期限 · 最近计划做的事";
        }
        try {
            LocalDate target = LocalDate.parse(goal.targetDate);
            long days = ChronoUnit.DAYS.between(LocalDate.now(), target);
            String tail = days > 0 ? "还有 " + days + " 天" : (days == 0 ? "今天截止" : "已过期 " + (-days) + " 天");
            return "目标日期 " + target.getYear() + "年" + target.getMonthValue() + "月"
                    + target.getDayOfMonth() + "日 · " + tail;
        } catch (Exception ignored) {
            return "目标日期 " + goal.targetDate;
        }
    }

    private void openEditor(long goalId) {
        Intent intent = new Intent(this, GoalEditActivity.class);
        intent.putExtra(GoalEditActivity.EXTRA_GOAL_ID, goalId);
        startActivity(intent);
    }

    private void confirmDelete(final Goal goal) {
        new AlertDialog.Builder(this)
                .setTitle("删除这个目标？")
                .setMessage(goal.title)
                .setPositiveButton("删除", (dialog, which) -> {
                    db.deleteGoal(goal.id);
                    GoalScheduler.cancelGoal(this, goal.id);
                    loadGoals();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
