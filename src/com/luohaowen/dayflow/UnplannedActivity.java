package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

public class UnplannedActivity extends PageActivity {
    static final String EXTRA_PICK = "pick_task";

    @Override
    public int pageIndex() {
        return PageNav.PAGE_LEFT;
    }
    private EventDb db;
    private EditText etNew;
    private LinearLayout container;
    private LinearLayout todoContainer;
    private TextView tvCount;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_unplanned);
        db = EventDb.get(this);
        etNew = findViewById(R.id.etUnplannedNew);
        container = findViewById(R.id.unplannedContainer);
        todoContainer = findViewById(R.id.todoContainer);
        tvCount = findViewById(R.id.tvUnplannedCount);
        tvEmpty = findViewById(R.id.tvUnplannedEmpty);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAddUnplanned).setOnClickListener(v -> addTask());
        findViewById(R.id.btnNewTodo).setOnClickListener(v -> startActivity(new Intent(this, TodoEditActivity.class)));
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void addTask() {
        String title = etNew.getText().toString().trim();
        if (title.isEmpty()) {
            etNew.setError("先写下一件想做的事");
            etNew.requestFocus();
            return;
        }
        db.insertUnplannedTask(title);
        etNew.setText("");
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etNew.getWindowToken(), 0);
        }
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    void load() {
        List<UnplannedTask> tasks = db.getUnplannedTasks();
        List<Todo> todos = db.getTodos();
        tvCount.setText("未计划 " + tasks.size() + " · 待办 " + todos.size());
        LayoutInflater inflater = LayoutInflater.from(this);
        loadTodos(inflater, todos);
        loadUnplanned(inflater, tasks);
    }

    private void loadTodos(LayoutInflater inflater, List<Todo> todos) {
        todoContainer.removeAllViews();
        if (todos.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有待办日程");
            empty.setTextColor(getColor(R.color.ink_mute));
            empty.setTextSize(14f);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(0, dp(12), 0, dp(12));
            todoContainer.addView(empty);
            return;
        }
        for (final Todo todo : todos) {
            SwipeableCard row = (SwipeableCard) inflater.inflate(R.layout.item_todo, todoContainer, false);
            ((TextView) row.findViewById(R.id.tvTodoRowTitle)).setText(todo.title);
            String dueText = "截止 " + todo.dueDate;
            try {
                LocalDate due = LocalDate.parse(todo.dueDate);
                long days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), due);
                dueText += days > 0 ? " · 还有 " + days + " 天" : (days == 0 ? " · 今天截止" : " · 已过期 " + (-days) + " 天");
            } catch (Exception ignored) {
            }
            ((TextView) row.findViewById(R.id.tvTodoRowDue)).setText(dueText);
            row.setOnClickListener(v -> {
                if (isTaskPicker()) {
                    openScheduleTodo(todo);
                } else {
                    openTodoEditor(todo);
                }
            });
            row.findViewById(R.id.btnScheduleTodo).setOnClickListener(v -> openScheduleTodo(todo));
            row.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                }

                @Override
                public void onSwipeRight() {
                    long now = System.currentTimeMillis();
                    db.softDeleteTodo(todo.id, now);
                    TodoScheduler.cancelTodo(UnplannedActivity.this, todo.id);
                    Toast.makeText(UnplannedActivity.this, "已移入回收站（标记为已计划）", Toast.LENGTH_SHORT).show();
                    load();
                }
            });
            todoContainer.addView(row);
        }
    }

    private void loadUnplanned(LayoutInflater inflater, List<UnplannedTask> tasks) {
        container.removeAllViews();
        tvEmpty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
        for (final UnplannedTask task : tasks) {
            SwipeableCard row = (SwipeableCard) inflater.inflate(R.layout.item_unplanned, container, false);
            ((TextView) row.findViewById(R.id.tvUnplannedRowTitle)).setText(task.title);
            String created;
            try {
                created = "记于 " + TimeUtils.dateFull(TimeUtils.localDate(task.createdAt))
                        + " " + TimeUtils.timeText(task.createdAt);
            } catch (Exception ex) {
                created = "";
            }
            ((TextView) row.findViewById(R.id.tvUnplannedRowDate)).setText(created);
            row.setOnClickListener(v -> openSchedule(task));
            row.findViewById(R.id.btnScheduleUnplanned).setOnClickListener(v -> openSchedule(task));
            row.findViewById(R.id.btnDeleteUnplanned).setOnClickListener(v -> confirmDelete(task));
            row.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                }

                @Override
                public void onSwipeRight() {
                    db.softDeleteUnplanned(task.id, System.currentTimeMillis());
                    Toast.makeText(UnplannedActivity.this, "已移入回收站（标记为已计划）", Toast.LENGTH_SHORT).show();
                    load();
                }
            });
            container.addView(row);
        }
    }

    private void openTodoEditor(Todo todo) {
        Intent intent = new Intent(this, TodoEditActivity.class);
        intent.putExtra(TodoEditActivity.EXTRA_TODO_ID, todo.id);
        startActivity(intent);
    }

    private void openSchedule(UnplannedTask task) {
        if (isTaskPicker()) {
            setResult(RESULT_OK, new Intent()
                    .putExtra(EditActivity.EXTRA_UNPLANNED_ID, task.id)
                    .putExtra(EditActivity.EXTRA_PREFILL_TITLE, task.title));
            finish();
            return;
        }
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_DATE, LocalDate.now().toString());
        intent.putExtra(EditActivity.EXTRA_UNPLANNED_ID, task.id);
        intent.putExtra(EditActivity.EXTRA_PREFILL_TITLE, task.title);
        startActivity(intent);
    }

    private void openScheduleTodo(Todo todo) {
        if (isTaskPicker()) {
            setResult(RESULT_OK, new Intent()
                    .putExtra(EditActivity.EXTRA_TODO_ID, todo.id)
                    .putExtra(EditActivity.EXTRA_PREFILL_TITLE, todo.title));
            finish();
            return;
        }
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_DATE, LocalDate.now().toString());
        intent.putExtra(EditActivity.EXTRA_TODO_ID, todo.id);
        intent.putExtra(EditActivity.EXTRA_PREFILL_TITLE, todo.title);
        startActivity(intent);
    }

    private void confirmDelete(final UnplannedTask task) {
        new AlertDialog.Builder(this)
                .setTitle("删除未计划任务？")
                .setMessage("删除后会移入回收站，可在回收站右滑恢复。")
                .setPositiveButton("移入回收站", (dialog, which) -> {
                    db.softDeleteUnplanned(task.id, System.currentTimeMillis());
                    confirmToast();
                    load();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmToast() {
        Toast.makeText(this, "已移入回收站", Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
