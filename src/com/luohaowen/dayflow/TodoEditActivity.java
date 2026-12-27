package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;

public class TodoEditActivity extends Activity {
    public static final String EXTRA_TODO_ID = "todo_id";
    private EventDb db;
    private long todoId = -1L;
    private Todo todo;
    private LocalDate dueDate = LocalDate.now().plusDays(1);
    private EditText etTitle;
    private TextView tvDue;
    private View btnDelete;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_todo_edit);
        db = EventDb.get(this);
        todoId = getIntent().getLongExtra(EXTRA_TODO_ID, -1L);
        etTitle = findViewById(R.id.etTodoTitle);
        tvDue = findViewById(R.id.tvTodoDue);
        btnDelete = findViewById(R.id.btnDeleteTodo);
        if (todoId > 0) {
            todo = db.getTodo(todoId);
            if (todo == null) {
                finish();
                return;
            }
            etTitle.setText(todo.title);
            try {
                dueDate = LocalDate.parse(todo.dueDate);
            } catch (Exception ignored) {
            }
            ((TextView) findViewById(R.id.tvTodoEditTitle)).setText("编辑待办日程");
            btnDelete.setVisibility(View.VISIBLE);
            btnDelete.setOnClickListener(v -> confirmDelete());
        }
        updateDue();
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSaveTodo).setOnClickListener(v -> save());
        findViewById(R.id.rowTodoDue).setOnClickListener(v -> pickDate());
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void pickDate() {
        new DatePickerDialog(this, (view, year, month, day) -> {
            dueDate = LocalDate.of(year, month + 1, day);
            updateDue();
        }, dueDate.getYear(), dueDate.getMonthValue() - 1, dueDate.getDayOfMonth()).show();
    }

    private void updateDue() {
        tvDue.setText(TimeUtils.dateFull(dueDate));
    }

    private void save() {
        String title = etTitle.getText().toString().trim();
        if (title.isEmpty()) {
            etTitle.setError("写下待办内容");
            etTitle.requestFocus();
            return;
        }
        if (dueDate.isBefore(LocalDate.now())) {
            Toast.makeText(this, "截止日期请选今天或之后", Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        if (todo == null) {
            todo = new Todo();
            todo.title = title;
            todo.dueDate = dueDate.toString();
            todo.createdAt = now;
            todo.remindDates = TodoScheduler.buildRemindDates(todo.dueDate, now);
            db.insertTodo(todo);
        } else {
            String oldDue = todo.dueDate;
            todo.title = title;
            todo.dueDate = dueDate.toString();
            if (!dueDate.toString().equals(oldDue)) {
                todo.remindDates = TodoScheduler.buildRemindDates(todo.dueDate, now);
            }
            db.updateTodo(todo);
        }
        TodoScheduler.cancelTodo(this, todo.id);
        TodoScheduler.scheduleTodo(this, todo);
        Toast.makeText(this, "待办日程已保存", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void confirmDelete() {
        if (todo == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("删除待办日程？")
                .setMessage("删除后会移入回收站，可在回收站右滑恢复。")
                .setPositiveButton("移入回收站", (dialog, which) -> {
                    long now = System.currentTimeMillis();
                    db.softDeleteTodo(todo.id, now);
                    TodoScheduler.cancelTodo(this, todo.id);
                    Toast.makeText(this, "已移入回收站", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
