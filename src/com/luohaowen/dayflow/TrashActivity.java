package com.luohaowen.dayflow;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

public class TrashActivity extends Activity {
    private static final int MODE_EVENT = 0;
    private static final int MODE_UNPLANNED = 1;
    private static final int MODE_TODO = 2;

    private EventDb db;
    private LinearLayout container;
    private TextView tvCount;
    private TextView tvEmpty;
    private TextView tvTabEvent;
    private TextView tvTabUnplanned;
    private TextView tvTabTodo;
    private int mode = MODE_EVENT;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_trash);
        db = EventDb.get(this);
        container = findViewById(R.id.trashContainer);
        tvCount = findViewById(R.id.tvTrashCount);
        tvEmpty = findViewById(R.id.tvTrashEmpty);
        tvTabEvent = findViewById(R.id.tvTrashTabEvent);
        tvTabUnplanned = findViewById(R.id.tvTrashTabUnplanned);
        tvTabTodo = findViewById(R.id.tvTrashTabTodo);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        tvTabEvent.setOnClickListener(v -> switchMode(MODE_EVENT));
        tvTabUnplanned.setOnClickListener(v -> switchMode(MODE_UNPLANNED));
        tvTabTodo.setOnClickListener(v -> switchMode(MODE_TODO));
        updateTabs();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void switchMode(int newMode) {
        mode = newMode;
        updateTabs();
        load();
    }

    private void updateTabs() {
        styleTab(tvTabEvent, mode == MODE_EVENT);
        styleTab(tvTabUnplanned, mode == MODE_UNPLANNED);
        styleTab(tvTabTodo, mode == MODE_TODO);
    }

    private void styleTab(TextView tab, boolean selected) {
        tab.setBackgroundResource(selected ? R.drawable.bg_tab_selected : R.drawable.bg_tab_unselected);
        tab.setTextColor(getColor(selected ? R.color.white : R.color.ink_soft));
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        container.removeAllViews();
        if (mode == MODE_EVENT) {
            loadEvents();
        } else if (mode == MODE_UNPLANNED) {
            loadUnplanned();
        } else {
            loadTodos();
        }
    }

    private void loadEvents() {
        List<Event> events = db.getDeletedEvents();
        tvCount.setText(events.size() + " 项");
        tvEmpty.setText("回收站是空的");
        tvEmpty.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Event event : events) {
            SwipeableCard row = (SwipeableCard) inflater.inflate(R.layout.item_trash, container, false);
            ((TextView) row.findViewById(R.id.tvTrashRowTitle)).setText(event.title);
            String dateText;
            try {
                dateText = TimeUtils.dateFull(LocalDate.parse(event.date));
            } catch (Exception ex) {
                dateText = event.date;
            }
            ((TextView) row.findViewById(R.id.tvTrashRowTime)).setText(dateText + " · " + TimeUtils.rangeText(event));
            boolean study = Event.TYPE_STUDY.equals(event.taskType);
            String meta = Event.KIND_POINT.equals(event.kind)
                    ? "定时闹钟" : (study ? "学习任务" : "其他任务");
            if (Event.KIND_RANGE.equals(event.kind)) {
                meta += " · 计划 " + TimeUtils.minutesText(
                        TimeUtils.minutesBetween(event.startAt, event.endAt));
            }
            meta += event.bad ? " · 几乎没完成" : (event.completed ? " · 已完成" : " · 未完成");
            ((TextView) row.findViewById(R.id.tvTrashRowMeta)).setText(meta);
            String deletedAt;
            try {
                deletedAt = TimeUtils.dateTitle(TimeUtils.localDate(event.deletedAt))
                        + " " + TimeUtils.timeText(event.deletedAt);
            } catch (Exception ex) {
                deletedAt = "";
            }
            ((TextView) row.findViewById(R.id.tvTrashDeleted)).setText("删除于 " + deletedAt);
            row.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                }

                @Override
                public void onSwipeRight() {
                    restoreEvent(event);
                }
            });
            container.addView(row);
        }
    }

    private void loadUnplanned() {
        List<UnplannedTask> tasks = db.getDeletedUnplannedTasks();
        tvCount.setText(tasks.size() + " 项");
        tvEmpty.setText("未计划任务回收站是空的");
        tvEmpty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final UnplannedTask task : tasks) {
            SwipeableCard row = (SwipeableCard) inflater.inflate(R.layout.item_trash_simple, container, false);
            ((TextView) row.findViewById(R.id.tvSimpleTrashTitle)).setText(task.title);
            String deletedAt = "";
            try {
                deletedAt = "删除于 " + TimeUtils.dateTitle(TimeUtils.localDate(task.deletedAt))
                        + " " + TimeUtils.timeText(task.deletedAt);
            } catch (Exception ignored) {
            }
            ((TextView) row.findViewById(R.id.tvSimpleTrashMeta)).setText(
                    "未计划任务 · 标记为已计划 · " + deletedAt);
            row.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                }

                @Override
                public void onSwipeRight() {
                    db.restoreUnplanned(task.id);
                    Toast.makeText(TrashActivity.this, "已恢复到未计划任务", Toast.LENGTH_SHORT).show();
                    load();
                }
            });
            container.addView(row);
        }
    }

    private void loadTodos() {
        List<Todo> todos = db.getDeletedTodos();
        tvCount.setText(todos.size() + " 项");
        tvEmpty.setText("待办日程回收站是空的");
        tvEmpty.setVisibility(todos.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Todo todo : todos) {
            SwipeableCard row = (SwipeableCard) inflater.inflate(R.layout.item_trash_simple, container, false);
            ((TextView) row.findViewById(R.id.tvSimpleTrashTitle)).setText(todo.title);
            String deletedAt = "";
            try {
                deletedAt = " · 删除于 " + TimeUtils.dateTitle(TimeUtils.localDate(todo.deletedAt))
                        + " " + TimeUtils.timeText(todo.deletedAt);
            } catch (Exception ignored) {
            }
            ((TextView) row.findViewById(R.id.tvSimpleTrashMeta)).setText(
                    "待办日程 · 截止 " + todo.dueDate + deletedAt);
            row.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                }

                @Override
                public void onSwipeRight() {
                    db.restoreTodo(todo.id);
                    Todo restored = db.getTodo(todo.id);
                    if (restored != null) {
                        TodoScheduler.scheduleTodo(TrashActivity.this, restored);
                    }
                    Toast.makeText(TrashActivity.this, "已恢复到待办日程", Toast.LENGTH_SHORT).show();
                    load();
                }
            });
            container.addView(row);
        }
    }

    private void restoreEvent(Event event) {
        db.restore(event.id);
        Event restored = db.getById(event.id);
        if (restored != null) {
            ReminderScheduler.scheduleEvent(this, restored);
            if (restored.timerActive) {
                StudyTimerActivity.showTimerNotification(this, restored);
            }
        }
        Toast.makeText(this, "已恢复到原日期", Toast.LENGTH_SHORT).show();
        load();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.stay, R.anim.slide_out_top);
    }
}
