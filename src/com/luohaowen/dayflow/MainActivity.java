package com.luohaowen.dayflow;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends PageActivity {
    @Override
    public int pageIndex() {
        return PageNav.PAGE_MAIN;
    }

    public static final String EXTRA_DATE = "open_date";
    private static final String STATE_DATE = "selected_date";
    private static final String PREFS = "dayflow_prefs";
    private static final int REQ_NOTIFICATIONS = 101;

    private EventDb db;
    private SharedPreferences prefs;
    private LocalDate selectedDate;
    private boolean rescheduledThisProcess;
    private int bannerAction;

    private LinearLayout weekStrip;
    private LinearLayout eventContainer;
    private LinearLayout emptyState;
    private ScrollView scrollView;
    private TextView btnToday;
    private TextView tvStatCount;
    private TextView tvStatDone;
    private TextView tvStatDuration;
    private TextView tvListCount;
    private TextView tvPermissionBanner;
    private TextView tvQuickTimer;
    private LinearLayout goalsPreviewContainer;
    private View goalCard;
    private View btnAdd;
    private View btnQuickStart;
    private float swipeDownX;
    private float swipeDownY;
    private float pullStartX;
    private float pullStartY;
    private boolean pullArmed;
    private boolean pullTriggered;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = EventDb.get(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        selectedDate = LocalDate.now();
        if (savedInstanceState != null) {
            String saved = savedInstanceState.getString(STATE_DATE);
            if (saved != null) {
                try {
                    selectedDate = LocalDate.parse(saved);
                } catch (Exception ignored) {
                    selectedDate = LocalDate.now();
                }
            }
        } else {
            consumeLaunchDate(getIntent());
        }

        bindViews();
        bindActions();

        if (savedInstanceState == null) {
            maybeRequestNotificationPermission();
        }
    }

    private boolean consumeLaunchDate(Intent intent) {
        if (intent == null || !intent.hasExtra(EXTRA_DATE)) {
            return false;
        }
        String date = intent.getStringExtra(EXTRA_DATE);
        intent.removeExtra(EXTRA_DATE);
        if (date == null) {
            return false;
        }
        try {
            selectedDate = LocalDate.parse(date);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void bindViews() {
        weekStrip = findViewById(R.id.weekStrip);
        eventContainer = findViewById(R.id.eventContainer);
        emptyState = findViewById(R.id.emptyState);
        scrollView = findViewById(R.id.scrollView);
        btnToday = findViewById(R.id.btnToday);
        tvStatCount = findViewById(R.id.tvStatCount);
        tvStatDone = findViewById(R.id.tvStatDone);
        tvStatDuration = findViewById(R.id.tvStatDuration);
        tvListCount = findViewById(R.id.tvListCount);
        tvPermissionBanner = findViewById(R.id.tvPermissionBanner);
        tvQuickTimer = findViewById(R.id.tvQuickTimer);
        goalsPreviewContainer = findViewById(R.id.goalsPreviewContainer);
        goalCard = findViewById(R.id.goalCard);
        btnAdd = findViewById(R.id.btnAdd);
        btnQuickStart = findViewById(R.id.btnQuickStart);
    }

    private void bindActions() {
        btnToday.setOnClickListener(v -> selectDate(LocalDate.now()));
        goalCard.setOnClickListener(v -> startActivity(new Intent(this, GoalActivity.class)));
        btnAdd.setOnClickListener(v -> {
            Intent intent = new Intent(this, EditActivity.class);
            intent.putExtra(EditActivity.EXTRA_DATE, selectedDate.toString());
            startActivity(intent);
        });
        btnQuickStart.setOnClickListener(v -> {
            Event activeQuick = db.getActiveQuick();
            if (activeQuick != null) {
                Intent intent = new Intent(this, StudyTimerActivity.class);
                intent.putExtra(StudyTimerActivity.EXTRA_EVENT_ID, activeQuick.id);
                startActivity(intent);
                return;
            }
            showQuickStartDialog();
        });
        tvPermissionBanner.setOnClickListener(v -> openPermissionSettings());
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (scrollView != null) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pullTriggered = false;
                pullStartX = ev.getRawX();
                pullStartY = ev.getRawY();
                int[] location = new int[2];
                scrollView.getLocationOnScreen(location);
                boolean startedAboveList = pullStartY < location[1];
                pullArmed = startedAboveList || !scrollView.canScrollVertically(-1);
            } else if (action == MotionEvent.ACTION_MOVE && pullArmed && !pullTriggered) {
                float dx = ev.getRawX() - pullStartX;
                float dy = ev.getRawY() - pullStartY;
                if (dy > dp(96f) && dy > Math.abs(dx) * 1.6f) {
                    pullTriggered = true;
                    pullArmed = false;
                    startActivity(new Intent(this, TrashActivity.class));
                    overridePendingTransition(R.anim.slide_in_top, R.anim.stay);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                pullArmed = false;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    public void openDate(String date) {
        if (date == null || date.isEmpty()) {
            return;
        }
        try {
            selectDate(LocalDate.parse(date));
        } catch (Exception ignored) {
        }
    }

    private void selectDate(LocalDate date) {
        selectedDate = date;
        refresh();
        scrollView.scrollTo(0, 0);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (consumeLaunchDate(intent)) {
            refresh();
            scrollView.scrollTo(0, 0);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (db == null) {
            return;
        }
        boolean exactNow = isExactAllowed();
        boolean exactSeen = prefs.getBoolean("exact_granted_seen", false);
        if (!rescheduledThisProcess || (exactNow && !exactSeen)) {
            ReminderScheduler.rescheduleAll(this);
            TodoScheduler.rescheduleAll(this);
            DndScheduler.sync(this);
            NightPlanScheduler.sync(this);
            rescheduledThisProcess = true;
        }
        prefs.edit().putBoolean("exact_granted_seen", exactNow).apply();
        refresh();
    }

    @Override
    protected void onPause() {
        weekStrip.removeCallbacks(weekTick);
        super.onPause();
    }

    private final Runnable weekTick = this::renderWeek;

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_DATE, selectedDate.toString());
    }

    void refresh() {
        long now = System.currentTimeMillis();
        db.stopExpiredBreaks(now);
        db.autoCompletePast(now);
        LocalDate today = LocalDate.now();
        btnToday.setVisibility(selectedDate.equals(today) ? View.GONE : View.VISIBLE);

        List<Event> events = db.getByDate(selectedDate.toString());
        renderWeek();
        renderEvents(events);
        refreshGoals();
        refreshQuickTimerBanner();

        int done = 0;
        int planned = 0;
        boolean unknownPlan = false;
        for (Event event : events) {
            if (StudyStats.done(event)) {
                done++;
            }
            if (Event.KIND_RANGE.equals(event.kind)) {
                planned += StudyStats.originalMinutes(event);
                unknownPlan |= event.planKind.isEmpty();
            }
        }
        tvStatCount.setText(String.valueOf(events.size()));
        tvStatDone.setText(String.valueOf(done));
        tvStatDuration.setText(unknownPlan && planned == 0 ? "未知" : TimeUtils.minutesText(planned));
        tvListCount.setText(events.isEmpty() ? "暂无安排" : events.size() + " 项");

        updatePermissionBanner();
    }

    private String goalDeadlineLine(Goal goal) {
        if (goal.targetDate == null || goal.targetDate.trim().isEmpty()) {
            return "无期限";
        }
        try {
            LocalDate target = LocalDate.parse(goal.targetDate);
            long days = ChronoUnit.DAYS.between(LocalDate.now(), target);
            String tail = days > 0 ? "还有 " + days + " 天" : (days == 0 ? "今天截止" : "已过期 " + (-days) + " 天");
            String date;
            if (target.getYear() == LocalDate.now().getYear()) {
                date = target.getMonthValue() + "月" + target.getDayOfMonth() + "日";
            } else {
                date = target.getYear() + "年" + target.getMonthValue() + "月" + target.getDayOfMonth() + "日";
            }
            return date + " · " + tail;
        } catch (Exception ignored) {
            return goal.targetDate;
        }
    }

    private void refreshGoals() {
        goalsPreviewContainer.removeAllViews();
        List<Goal> goals = db.getGoals();
        if (goals.isEmpty()) {
            TextView title = new TextView(this);
            title.setText("还没有总目标，点这里设置");
            title.setTextColor(getColor(R.color.goal_text));
            title.setTextSize(17f);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            goalsPreviewContainer.addView(title);
            TextView hint = new TextView(this);
            hint.setText("可以设多个目标，也可以不设期限");
            hint.setTextColor(getColor(R.color.goal_soft));
            hint.setTextSize(12f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dpInt(4f);
            hint.setLayoutParams(lp);
            goalsPreviewContainer.addView(hint);
            return;
        }
        for (int i = 0; i < goals.size(); i++) {
            Goal goal = goals.get(i);
            TextView title = new TextView(this);
            title.setText(goal.title);
            title.setTextColor(getColor(R.color.goal_text));
            title.setTextSize(15f);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setMaxLines(1);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dpInt(i == 0 ? 0f : 6f);
            title.setLayoutParams(lp);
            goalsPreviewContainer.addView(title);
        }
    }

    private void refreshQuickTimerBanner() {
        if (tvQuickTimer == null) {
            return;
        }
        Event quick = db.getActiveQuick();
        if (quick == null) {
            tvQuickTimer.setVisibility(View.GONE);
            tvQuickTimer.setOnClickListener(null);
            return;
        }
        tvQuickTimer.setVisibility(View.VISIBLE);
        tvQuickTimer.setText("正在计时  " + quick.title + " · 点击继续（结束后才加入日程）");
        tvQuickTimer.setOnClickListener(v -> {
            Intent intent = new Intent(this, StudyTimerActivity.class);
            intent.putExtra(StudyTimerActivity.EXTRA_EVENT_ID, quick.id);
            startActivity(intent);
        });
    }

    private void renderWeek() {
        LocalDate monday = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        long now = System.currentTimeMillis();
        weekStrip.removeCallbacks(weekTick);
        weekStrip.postDelayed(weekTick, 60_000L - now % 60_000L);
        Map<String, StudyStats.DayProgress> stats = new HashMap<>();
        Set<String> dates = new HashSet<>();
        for (Event event : db.getRecords(monday.toString(), sunday.toString())) {
            if (event.movedTo == 0) dates.add(event.date);
            stats.computeIfAbsent(event.date, k -> new StudyStats.DayProgress()).add(event, now);
        }

        weekStrip.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        for (int i = 0; i < 7; i++) {
            final LocalDate date = monday.plusDays(i);
            View item = inflater.inflate(R.layout.item_day, weekStrip, false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            item.setLayoutParams(params);

            TextView weekday = item.findViewById(R.id.tvWeekday);
            TextView day = item.findViewById(R.id.tvDay);
            View dot = item.findViewById(R.id.dot);
            TextView tvPlan = item.findViewById(R.id.tvDayPlan);
            TextView tvRate = item.findViewById(R.id.tvDayRate);

            LocalDate today = LocalDate.now();
            if (date.equals(today)) {
                weekday.setText("今天");
            } else if (date.equals(today.plusDays(1))) {
                weekday.setText("明天");
            } else if (date.equals(today.minusDays(1))) {
                weekday.setText("昨天");
            } else {
                weekday.setText(TimeUtils.weekShort(date));
            }
            day.setText(String.valueOf(date.getDayOfMonth()));
            StudyStats.DayProgress stat = stats.getOrDefault(date.toString(), new StudyStats.DayProgress());
            tvPlan.setText(stat.unknown && stat.elapsed == 0
                    ? "计划未知" : "计划" + TimeUtils.compactMinutes(stat.elapsed));
            tvRate.setText("已完" + stat.rate());

            if (date.equals(selectedDate)) {
                item.setBackgroundResource(R.drawable.bg_day_selected);
                weekday.setTextColor(getColor(R.color.white_70));
                day.setTextColor(getColor(R.color.white));
                dot.setBackgroundResource(R.drawable.dot_selected);
                tvPlan.setTextColor(getColor(R.color.white_70));
                tvRate.setTextColor(getColor(R.color.white));
            } else {
                item.setBackgroundColor(Color.TRANSPARENT);
                weekday.setTextColor(getColor(R.color.ink_mute));
                day.setTextColor(getColor(R.color.ink));
                dot.setBackgroundResource(R.drawable.dot_amber);
                tvPlan.setTextColor(getColor(R.color.ink_soft));
                tvRate.setTextColor(getColor(R.color.ink_soft));
            }
            dot.setVisibility(dates.contains(date.toString()) ? View.VISIBLE : View.INVISIBLE);
            item.setContentDescription(TimeUtils.dateFull(date) + "，已过计划 " + stat.elapsed
                    + " 分钟，实际完成 " + stat.credited + " 分钟，占比 " + stat.rate());
            item.setOnClickListener(v -> selectDate(date));
            weekStrip.addView(item);
        }
    }

    private void renderEvents(List<Event> events) {
        eventContainer.removeAllViews();
        boolean empty = events.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        eventContainer.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            return;
        }

        long now = System.currentTimeMillis();
        LayoutInflater inflater = getLayoutInflater();
        for (final Event event : events) {
            SwipeableCard card = (SwipeableCard) inflater.inflate(R.layout.item_event, eventContainer, false);
            View accent = card.findViewById(R.id.accentBar);
            TextView tvStart = card.findViewById(R.id.tvStartTime);
            TextView tvEnd = card.findViewById(R.id.tvEndTime);
            TextView tvTitle = card.findViewById(R.id.tvTitle);
            TextView tvNote = card.findViewById(R.id.tvNote);
            TextView tvReminderTag = card.findViewById(R.id.tvReminderTag);
            TextView tvMetaTag = card.findViewById(R.id.tvMetaTag);
            TextView tvStartNow = card.findViewById(R.id.tvStartNow);
            View tagsRow = card.findViewById(R.id.tagsRow);
            View ratioWrap = card.findViewById(R.id.ratioWrap);
            TextView tvRatio = card.findViewById(R.id.tvRatio);
            TextView tvRatioLabel = card.findViewById(R.id.tvRatioLabel);

            boolean point = Event.KIND_POINT.equals(event.kind);
            boolean study = !point && Event.TYPE_STUDY.equals(event.taskType);
            boolean otherRange = !point && !study;
            boolean done = event.completed;

            if (point) {
                tvStart.setText(TimeUtils.timeText(event.startAt));
                tvEnd.setVisibility(View.GONE);
            } else {
                tvStart.setText(TimeUtils.timeText(event.startAt));
                tvEnd.setVisibility(View.VISIBLE);
                tvEnd.setText(TimeUtils.timeText(event.endAt));
            }
            tvTitle.setText(event.title);

            String note = event.note == null ? "" : event.note.trim();
            if (note.isEmpty()) {
                tvNote.setVisibility(View.GONE);
            } else {
                tvNote.setVisibility(View.VISIBLE);
                tvNote.setText(note);
            }

            int barColor;
            if (event.bad) {
                barColor = getColor(R.color.red);
            } else if (done) {
                barColor = Color.parseColor("#B6BCCF");
            } else {
                barColor = accentColor(event);
            }
            GradientDrawable bar = new GradientDrawable();
            bar.setShape(GradientDrawable.RECTANGLE);
            bar.setCornerRadius(dp(2f));
            bar.setColor(barColor);
            accent.setBackground(bar);

            if (event.bad) {
                card.setBackgroundResource(R.drawable.bg_card_bad);
                tvTitle.setTextColor(getColor(R.color.red_dark));
            } else if (done) {
                card.setBackgroundResource(R.drawable.bg_card_done);
                int muted = getColor(R.color.ink_mute);
                tvTitle.setTextColor(muted);
                tvStart.setTextColor(muted);
                tvEnd.setTextColor(muted);
                tvNote.setTextColor(muted);
            } else {
                card.setBackgroundResource(R.drawable.bg_card);
                tvTitle.setTextColor(getColor(R.color.ink));
            }

            if (study && event.completed) {
                ratioWrap.setVisibility(View.VISIBLE);
                if (event.bad && !event.reviewed) {
                    tvRatio.setText("--");
                    tvRatio.setTextColor(getColor(R.color.red_dark));
                    tvRatioLabel.setText("认真占比 ›");
                } else if (event.reviewed) {
                    tvRatio.setText(StudyStats.focusRatio(event, event.actualStudyMinutes, now));
                    tvRatio.setTextColor(getColor(event.completed ? R.color.ink_soft : R.color.primary_dark));
                    tvRatioLabel.setText("认真占比 ›");
                } else {
                    tvRatio.setText("--");
                    tvRatio.setTextColor(getColor(R.color.ink_mute));
                    tvRatioLabel.setText("去复盘 ›");
                }
                ratioWrap.setClickable(true);
                ratioWrap.setFocusable(true);
                ratioWrap.setOnClickListener(v -> {
                    Intent reviewIntent = new Intent(MainActivity.this, ReviewActivity.class);
                    reviewIntent.putExtra(ReviewActivity.EXTRA_EVENT_ID, event.id);
                    reviewIntent.putExtra(ReviewActivity.EXTRA_FORCE, false);
                    startActivity(reviewIntent);
                });
            } else {
                ratioWrap.setVisibility(View.GONE);
                ratioWrap.setOnClickListener(null);
            }

            boolean showReminder = !point && event.remind && !event.completed && !event.bad && now < event.startAt;
            if (showReminder) {
                tvReminderTag.setVisibility(View.VISIBLE);
                if (event.leadMinutes <= 0) {
                    tvReminderTag.setText(R.string.event_reminder_on_time);
                } else {
                    tvReminderTag.setText(getString(R.string.event_reminder_tag, event.leadMinutes));
                }
            } else {
                tvReminderTag.setVisibility(View.GONE);
            }

            String meta = null;
            int metaBg = R.drawable.bg_chip_unselected;
            int metaColor = getColor(R.color.ink_soft);
            if (event.bad) {
                meta = "几乎没完成 · 左滑恢复";
                metaBg = R.drawable.bg_tag_red;
                metaColor = getColor(R.color.red_dark);
            } else if (point) {
                if (!event.completed && event.timerActive) {
                    meta = event.timerStartedAt > 0 ? "计时中 · 点击继续" : "已暂停 · 点击继续";
                    metaBg = R.drawable.bg_reminder_tag;
                    metaColor = getColor(R.color.primary_dark);
                } else {
                    meta = event.timerMode ? "计时闹钟" : "定时闹钟";
                }
            } else if (!event.completed && study && event.studyStartedAt > 0 && event.timerActive) {
                meta = event.studyStartedAt < event.planStartAt ? "提前开始 · 计时中" : "计时中 · 点击管理";
                metaBg = R.drawable.bg_reminder_tag;
                metaColor = getColor(R.color.primary_dark);
            } else if (study && !event.completed && event.startAt <= now && now < event.endAt) {
                meta = "未开始 · 点击确认开始";
                metaBg = R.drawable.bg_reminder_tag;
                metaColor = getColor(R.color.primary_dark);
            } else if (otherRange && !event.completed && event.startAt < event.planStartAt) {
                meta = "提前开始 · 进行中";
            } else if (event.completed && otherRange && event.actualDoingMinutes > 0) {
                meta = "实际做了 " + TimeUtils.minutesText(event.actualDoingMinutes);
            } else if (StudyStats.needsReview(event)) {
                meta = "待复盘";
            } else if (StudyStats.failed(event)) {
                meta = "未完成 · 认真学习 0 分钟";
                metaBg = R.drawable.bg_tag_red;
                metaColor = getColor(R.color.red_dark);
            } else if (event.completed && study && event.reviewed) {
                String breakText = TimeUtils.totalBreakSeconds(event, now) > 0
                        ? " · 休息" + TimeUtils.minutesText(TimeUtils.breakMinutes(event, now)) : "";
                meta = (event.endAt < event.planEndAt ? "提前结束 · " : "")
                        + "认真学习 " + TimeUtils.minutesText(event.actualStudyMinutes) + breakText;
            } else if (event.completed && otherRange) {
                meta = "已自动完成";
            }
            if (meta != null) {
                tvMetaTag.setVisibility(View.VISIBLE);
                tvMetaTag.setText(meta);
                tvMetaTag.setBackgroundResource(metaBg);
                tvMetaTag.setTextColor(metaColor);
            } else {
                tvMetaTag.setVisibility(View.GONE);
            }
            boolean canStart = point && event.timerMode && Event.TYPE_STUDY.equals(event.taskType)
                    && !event.completed && !event.timerActive && !event.bad;
            tvStartNow.setVisibility(canStart ? View.VISIBLE : View.GONE);
            tvStartNow.setOnClickListener(canStart ? v -> startPointNow(event) : null);
            tagsRow.setVisibility(showReminder || meta != null ? View.VISIBLE : View.GONE);

            card.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                    Event latest = db.getById(event.id);
                    if (latest != null && latest.timerActive) {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("结束计时并退回任务？")
                                .setMessage("本次会保留为未完成记录，仍需填写认真学习时间。")
                                .setNegativeButton("继续计时", null)
                                .setPositiveButton("结束并退回", (dialog, which) -> {
                                    long now = System.currentTimeMillis();
                                    db.stopBreak(event.id, now);
                                    db.finishTimedEarly(event.id, now);
                                    toggleUnfinished(event.id);
                                }).show();
                    } else {
                        toggleUnfinished(event.id);
                    }
                }

                @Override
                public void onSwipeRight() {
                    long now = System.currentTimeMillis();
                    db.stopBreak(event.id, now);
                    ReminderScheduler.cancelAll(MainActivity.this, event.id);
                    getSystemService(NotificationManager.class)
                            .cancel(ReminderReceiver.notificationId(event.id, 8));
                    db.softDelete(event.id, now);
                    Toast.makeText(MainActivity.this, "已移入回收站，首页顶部下拉可恢复", Toast.LENGTH_SHORT).show();
                    refresh();
                }
            });
            card.setOnClickListener(v -> openEvent(event));
            eventContainer.addView(card);
        }
    }

    private void toggleUnfinished(long id) {
        Event updated = db.toggleUnfinished(id);
        if (updated != null) {
            ReminderScheduler.scheduleEvent(this, updated);
            TodoScheduler.rescheduleAll(this);
            if (updated.bad) {
                StartGateService.stop(this, id);
                NotificationManager manager = getSystemService(NotificationManager.class);
                manager.cancel(ReminderReceiver.notificationId(id, 2));
                manager.cancel(ReminderReceiver.notificationId(id, 8));
            }
            String message = !updated.bad ? "已恢复任务"
                    : "todo".equals(updated.sourceType) ? "已退回待办" : "已退回未计划任务";
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            if (StudyStats.needsReview(updated)) {
                startActivity(new Intent(this, ReviewActivity.class).putExtra(ReviewActivity.EXTRA_EVENT_ID, id));
            }
        }
        refresh();
    }

    private void openEvent(Event event) {
        Intent intent;
        boolean range = Event.KIND_RANGE.equals(event.kind);
        boolean point = Event.KIND_POINT.equals(event.kind);
        boolean study = Event.TYPE_STUDY.equals(event.taskType);
        long now = System.currentTimeMillis();
        if (range && study && !event.completed && !event.bad && event.studyStartedAt <= 0
                && now >= event.startAt && now < event.endAt) {
            intent = StartGateActivity.manual(this, event.id);
        } else if (range && study && !event.completed && event.studyStartedAt > 0) {
            intent = new Intent(this, StudyControlActivity.class);
            intent.putExtra(StudyControlActivity.EXTRA_EVENT_ID, event.id);
        } else if (range && !event.completed && event.timerMode && event.timerActive) {
            intent = new Intent(this, StudyTimerActivity.class);
            intent.putExtra(StudyTimerActivity.EXTRA_EVENT_ID, event.id);
        } else if (point && !event.completed && event.timerActive) {
            intent = new Intent(this, StudyTimerActivity.class);
            intent.putExtra(StudyTimerActivity.EXTRA_EVENT_ID, event.id);
        } else if (range && event.completed) {
            intent = new Intent(this, ReviewActivity.class);
            intent.putExtra(ReviewActivity.EXTRA_EVENT_ID, event.id);
            intent.putExtra(ReviewActivity.EXTRA_FORCE, false);
        } else {
            intent = new Intent(this, EditActivity.class);
            intent.putExtra(EditActivity.EXTRA_EVENT_ID, event.id);
        }
        startActivity(intent);
    }

    private void showQuickStartDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dpInt(18f);
        box.setPadding(pad, dpInt(8f), pad, 0);

        EditText etTitle = new EditText(this);
        etTitle.setHint("输入任务或从下方选择");
        etTitle.setSingleLine(true);
        etTitle.setTextSize(16f);
        etTitle.setBackgroundResource(R.drawable.bg_input);
        etTitle.setPadding(dpInt(14f), dpInt(12f), dpInt(14f), dpInt(12f));
        box.addView(etTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Switch swStudy = new Switch(this);
        swStudy.setText("学习任务 · 统计并抽查");
        swStudy.setMinHeight(dpInt(44));
        swStudy.setChecked(true);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.topMargin = dpInt(12f);
        box.addView(swStudy, switchLp);

        Event draft = new Event();
        LinearLayout sources = new LinearLayout(this);
        box.addView(sources);
        android.widget.Button unplanned = new android.widget.Button(this);
        unplanned.setText("未计划任务");
        unplanned.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                this, R.animator.action_press));
        sources.addView(unplanned, new LinearLayout.LayoutParams(0, dpInt(48), 1f));
        android.widget.Button common = new android.widget.Button(this);
        common.setText("常用任务");
        common.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                this, R.animator.action_press));
        sources.addView(common, new LinearLayout.LayoutParams(0, dpInt(48), 1f));
        unplanned.setOnClickListener(v -> {
            List<UnplannedTask> tasks = db.getUnplannedTasks();
            if (tasks.isEmpty()) {
                Toast.makeText(this, "还没有未计划任务", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] names = new String[tasks.size()];
            for (int i = 0; i < tasks.size(); i++) {
                names[i] = tasks.get(i).title;
            }
            new AlertDialog.Builder(this).setTitle("选择未计划任务")
                    .setItems(names, (d, i) -> {
                        draft.title = tasks.get(i).title;
                        etTitle.setText(draft.title);
                        draft.sourceType = "unplanned";
                        draft.sourceId = tasks.get(i).id;
                        draft.templateId = -1L;
                    }).show();
        });
        common.setOnClickListener(v -> TemplatePicker.show(this, etTitle.getText().toString().trim(),
                swStudy.isChecked() ? Event.TYPE_STUDY : Event.TYPE_OTHER, 0, t -> {
                    draft.title = t.title;
                    etTitle.setText(t.title);
                    swStudy.setChecked(Event.TYPE_STUDY.equals(t.taskType));
                    draft.templateId = t.id;
                    draft.sourceType = "";
                    draft.sourceId = -1L;
                }, id -> {
                    if (draft.templateId == id) draft.templateId = -1L;
                }));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("随时开始一个任务")
                .setMessage("结束后加入日程，学习任务需要填写认真学习时间。")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("立即开始", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String title = etTitle.getText().toString().trim();
                    if (title.isEmpty()) {
                        etTitle.setError("先写一个任务标题");
                        return;
                    }
                    dialog.dismiss();
                    // 手动改写标题后，原候选任务仍留在列表中。
                    startQuickEvent(title.equals(draft.title) ? draft : new Event(), title, swStudy.isChecked());
                }));
        dialog.show();
    }

    private void startQuickEvent(Event event, String title, boolean study) {
        long now = System.currentTimeMillis();
        event.title = title;
        event.note = "";
        event.date = LocalDate.now().toString();
        event.startAt = now;
        event.endAt = now;
        event.kind = Event.KIND_QUICK;
        event.taskType = study ? Event.TYPE_STUDY : Event.TYPE_OTHER;
        event.plannedStudyMinutes = 0;
        event.remind = false;
        event.reviewed = !study;
        event.completed = false;
        event.timerMode = true;
        event.timerActive = true;
        event.timerStartedAt = now;
        event.timerAccumulatedMs = 0;
        event.studyStartedAt = study ? now : 0;
        ReminderScheduler.prepareCheckTimes(event);
        db.insert(event);
        db.consumeSource(event);
        ReminderScheduler.scheduleEvent(this, event);
        selectedDate = LocalDate.now();
        refresh();
        Intent timer = new Intent(this, StudyTimerActivity.class)
                .putExtra(StudyTimerActivity.EXTRA_EVENT_ID, event.id);
        startActivity(timer);
    }

    private void startPointNow(Event point) {
        Event started = db.startPointTimer(point.id, System.currentTimeMillis());
        if (started == null) {
            refresh();
            return;
        }
        ReminderScheduler.cancelAll(this, started.id);
        selectedDate = LocalDate.now();
        refresh();
        startActivity(new Intent(this, StudyTimerActivity.class)
                .putExtra(StudyTimerActivity.EXTRA_EVENT_ID, started.id));
    }

    private int accentColor(Event event) {
        int hour = TimeUtils.localTime(event.startAt).getHour();
        if (hour < 12) {
            return getColor(R.color.amber);
        }
        if (hour < 18) {
            return getColor(R.color.primary);
        }
        return Color.parseColor("#B07B4F");
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private int dpInt(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean isExactAllowed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
        return alarmManager != null && alarmManager.canScheduleExactAlarms();
    }

    private boolean isNotificationAllowed() {
        return getSystemService(NotificationManager.class).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED);
    }

    private boolean isOverlayAllowed() {
        return Settings.canDrawOverlays(this);
    }

    private boolean isFullScreenIntentAllowed() {
        if (Build.VERSION.SDK_INT < 34) {
            return true;
        }
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        return manager == null || manager.canUseFullScreenIntent();
    }

    private void maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || isNotificationAllowed()) {
            return;
        }
        if (!prefs.getBoolean("notif_asked", false)) {
            prefs.edit().putBoolean("notif_asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATIONS) {
            updatePermissionBanner();
        }
    }

    private void updatePermissionBanner() {
        if (!isNotificationAllowed()) {
            bannerAction = 1;
            tvPermissionBanner.setText(R.string.permission_notification);
            tvPermissionBanner.setVisibility(View.VISIBLE);
        } else if (!isExactAllowed()) {
            bannerAction = 2;
            tvPermissionBanner.setText(R.string.permission_exact);
            tvPermissionBanner.setVisibility(View.VISIBLE);
        } else if (!isFullScreenIntentAllowed()) {
            bannerAction = 4;
            tvPermissionBanner.setText("允许全屏通知，锁屏时可显示闹钟 ›");
            tvPermissionBanner.setVisibility(View.VISIBLE);
        } else if (!isOverlayAllowed()) {
            bannerAction = 3;
            tvPermissionBanner.setText("允许显示在其他应用上层，解锁时可弹出开始确认 ›");
            tvPermissionBanner.setVisibility(View.VISIBLE);
        } else {
            bannerAction = 0;
            tvPermissionBanner.setVisibility(View.GONE);
        }
    }

    private void openPermissionSettings() {
        if (bannerAction == 0) {
            return;
        }
        Intent intent = null;
        if (bannerAction == 1) {
            intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        } else if (bannerAction == 2) {
            intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName()));
        } else if (bannerAction == 3) {
            intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
        } else if (bannerAction == 4 && Build.VERSION.SDK_INT >= 34) {
            intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:" + getPackageName()));
        }
        try {
            if (intent != null) {
                startActivity(intent);
            }
        } catch (Exception ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception alsoIgnored) {
                Toast.makeText(this, "请在系统设置中开启权限", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
