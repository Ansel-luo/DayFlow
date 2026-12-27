package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class EditActivity extends Activity {
    public static final String EXTRA_EVENT_ID = "event_id";
    static final String EXTRA_MOVE_TO = "move_to";
    public static final String EXTRA_DATE = "date";
    public static final String EXTRA_UNPLANNED_ID = "unplanned_id";
    public static final String EXTRA_TODO_ID = "todo_id";
    public static final String EXTRA_PREFILL_TITLE = "prefill_title";
    public static final String EXTRA_DEFAULT_KIND = "default_kind";
    public static final String EXTRA_DEFAULT_TASK_TYPE = "default_task_type";
    private static final String PREFS = "dayflow_prefs";
    private static final int REQ_PICK_TASK = 302;
    private static final int REQ_SOUND = 301;

    private EventDb db;
    private SharedPreferences prefs;
    private long eventId = -1L;
    private boolean sourceSelected;
    private long unplannedId = -1L;
    private long todoId = -1L;

    private LocalDate selectedDate;
    private LocalTime selectedStart;
    private LocalTime selectedEnd;
    private int selectedLead;
    private boolean selectedRemind = true;
    private boolean selectedTimerMode = true;
    private String selectedKind = Event.KIND_RANGE;
    private String selectedTaskType = Event.TYPE_STUDY;
    private String selectedSoundUri = "";
    private long selectedTemplateId = -1L;

    private TextView tvEditTitle;
    private TextView btnDelete;
    private EditText etTitle;
    private EditText etNote;
    private TextView btnCommon;
    private TextView tvDateValue;
    private TextView tvStartTime;
    private TextView tvEndTime;
    private TextView tvStartLabel;
    private TextView tvLabelDate;
    private TextView tvLabelTimeRange;
    private TextView tvDash;
    private View rowDate;
    private View rowStart;
    private View rowEnd;
    private View startReminderCard;
    private View leadGroup;
    private Switch switchReminder;
    private TextView tvReminderSummary;
    private View rowReminderOnly;
    private Switch switchReminderOnly;
    private TextView chipStudy;
    private TextView chipOther;
    private TextView chipRange;
    private TextView chipPoint;
    private TextView tvRangeHint;
    private View taskTypeSection;
    private View endAlarmSection;
    private TextView tvEndSound;
    private TextView tvEndAlarmHint;
    private View btnSave;
    private View btnBack;
    private View rowEndSound;

    private final int[] chipIds = {R.id.chip0, R.id.chip5, R.id.chip15, R.id.chip30};
    private final int[] chipMinutes = {0, 5, 15, 30};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_edit);

        db = EventDb.get(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        unplannedId = getIntent().getLongExtra(EXTRA_UNPLANNED_ID, -1L);
        todoId = getIntent().getLongExtra(EXTRA_TODO_ID, -1L);

        Event existing = eventId > 0 ? db.getById(eventId) : null;
        if (eventId > 0 && existing == null) {
            Toast.makeText(this, "日程不存在或已删除", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        bindViews();

        String moveDate = getIntent().getStringExtra(EXTRA_MOVE_TO);
        if (existing != null) {
            tvEditTitle.setText(R.string.edit_existing_title);
            btnDelete.setVisibility(View.VISIBLE);
            if (existing.completed || existing.timerActive) {
                findViewById(R.id.btnPickTask).setVisibility(View.GONE);
            }
        }

        if (savedInstanceState != null) {
            restoreState(savedInstanceState, existing);
        } else if (existing != null) {
            selectedDate = LocalDate.parse(existing.date);
            selectedStart = TimeUtils.localTime(existing.startAt);
            selectedEnd = existing.endAt > existing.startAt
                    ? TimeUtils.localTime(existing.endAt) : selectedStart;
            selectedLead = existing.leadMinutes;
            selectedRemind = existing.remind;
            selectedKind = existing.kind == null ? Event.KIND_RANGE : existing.kind;
            selectedTaskType = existing.taskType == null ? Event.TYPE_OTHER : existing.taskType;
            selectedTimerMode = existing.timerMode;
            selectedSoundUri = existing.endSoundUri == null ? "" : existing.endSoundUri;
            selectedTemplateId = existing.templateId;
            etTitle.setText(existing.title);
            etNote.setText(existing.note);
        } else {
            selectedDate = parseDate(getIntent().getStringExtra(EXTRA_DATE));
            initDefaultTimes();
            selectedLead = 0;
            selectedRemind = false;
            selectedKind = Event.KIND_RANGE;
            selectedTaskType = Event.TYPE_STUDY;
            selectedSoundUri = "";
            selectedTemplateId = -1L;
            String prefill = getIntent().getStringExtra(EXTRA_PREFILL_TITLE);
            if ((unplannedId > 0 || todoId > 0 || prefill != null) && prefill != null) {
                etTitle.setText(prefill);
            }
            String defaultKind = getIntent().getStringExtra(EXTRA_DEFAULT_KIND);
            if (defaultKind != null) {
                selectedKind = defaultKind;
                selectedRemind = isPoint();
            }
            String defaultType = getIntent().getStringExtra(EXTRA_DEFAULT_TASK_TYPE);
            if (defaultType != null) {
                selectedTaskType = defaultType;
            }
        }

        if (moveDate != null && existing != null) {
            tvEditTitle.setText("重新安排");
            btnDelete.setVisibility(View.GONE);
            if (savedInstanceState == null) {
                selectedDate = LocalDate.parse(moveDate);
                if (Event.KIND_RANGE.equals(existing.planKind)) {
                    selectedStart = TimeUtils.localTime(existing.planStartAt);
                    selectedEnd = TimeUtils.localTime(existing.planEndAt);
                }
            }
        }

        bindActions();
        applyKindUi();
        updateDateTimeViews();
    }

    private void restoreState(Bundle state, Event existing) {
        try {
            selectedDate = LocalDate.parse(state.getString("date"));
            selectedStart = LocalTime.parse(state.getString("start"));
            selectedEnd = LocalTime.parse(state.getString("end"));
        } catch (Exception ignored) {
            selectedDate = existing != null ? LocalDate.parse(existing.date) : LocalDate.now();
            selectedStart = LocalTime.of(9, 0);
            selectedEnd = LocalTime.of(10, 0);
        }
        sourceSelected = state.getBoolean("source_selected");
        unplannedId = state.getLong(EXTRA_UNPLANNED_ID, -1L);
        todoId = state.getLong(EXTRA_TODO_ID, -1L);
        selectedLead = state.getInt("lead", 0);
        selectedRemind = state.getBoolean("remind", true);
        selectedKind = state.getString("kind", Event.KIND_RANGE);
        selectedTaskType = state.getString("task_type", Event.TYPE_STUDY);
        selectedTimerMode = state.getBoolean("timer_mode", true);
        selectedSoundUri = state.getString("sound_uri", "");
        selectedTemplateId = state.getLong("template_id", -1L);
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private LocalDate parseDate(String value) {
        if (value != null) {
            try {
                return LocalDate.parse(value);
            } catch (Exception ignored) {
            }
        }
        return LocalDate.now();
    }

    private void initDefaultTimes() {
        if (!selectedDate.equals(LocalDate.now())) {
            selectedStart = LocalTime.of(9, 0);
            selectedEnd = LocalTime.of(10, 0);
            return;
        }
        LocalTime now = LocalTime.now();
        int totalMinutes = now.getHour() * 60 + now.getMinute();
        int startMinutes = ((totalMinutes + 30 + 29) / 30) * 30;
        if (startMinutes > 23 * 60 + 30) {
            selectedStart = LocalTime.of(23, 55);
            selectedEnd = LocalTime.of(23, 59);
        } else {
            selectedStart = LocalTime.of(startMinutes / 60, startMinutes % 60);
            LocalTime end = selectedStart.plusHours(1);
            selectedEnd = end.isAfter(selectedStart) ? end : LocalTime.of(23, 59);
        }
    }

    private void bindViews() {
        tvEditTitle = findViewById(R.id.tvEditTitle);
        btnDelete = findViewById(R.id.btnDelete);
        etTitle = findViewById(R.id.etTitle);
        etNote = findViewById(R.id.etNote);
        btnCommon = findViewById(R.id.btnCommon);
        tvDateValue = findViewById(R.id.tvDateValue);
        tvStartTime = findViewById(R.id.tvStartTime);
        tvEndTime = findViewById(R.id.tvEndTime);
        tvStartLabel = findViewById(R.id.tvStartLabel);
        tvLabelDate = findViewById(R.id.tvLabelDate);
        tvLabelTimeRange = findViewById(R.id.tvLabelTimeRange);
        tvDash = findViewById(R.id.tvDash);
        rowDate = findViewById(R.id.rowDate);
        rowStart = findViewById(R.id.rowStart);
        rowEnd = findViewById(R.id.rowEnd);
        startReminderCard = findViewById(R.id.startReminderCard);
        leadGroup = findViewById(R.id.leadGroup);
        switchReminder = findViewById(R.id.switchReminder);
        tvReminderSummary = findViewById(R.id.tvReminderSummary);
        rowReminderOnly = findViewById(R.id.rowReminderOnly);
        switchReminderOnly = findViewById(R.id.switchReminderOnly);
        chipStudy = findViewById(R.id.chipStudy);
        chipOther = findViewById(R.id.chipOther);
        chipRange = findViewById(R.id.chipRange);
        chipPoint = findViewById(R.id.chipPoint);
        tvRangeHint = findViewById(R.id.tvRangeHint);
        taskTypeSection = findViewById(R.id.taskTypeSection);
        endAlarmSection = findViewById(R.id.endAlarmSection);
        tvEndSound = findViewById(R.id.tvEndSound);
        tvEndAlarmHint = findViewById(R.id.tvEndAlarmHint);
        btnSave = findViewById(R.id.btnSave);
        btnBack = findViewById(R.id.btnBack);
        rowDate = findViewById(R.id.rowDate);
        rowStart = findViewById(R.id.rowStart);
        rowEndSound = findViewById(R.id.rowEndSound);
    }

    private void bindActions() {
        btnBack.setOnClickListener(v -> finish());
        btnDelete.setOnClickListener(v -> confirmDelete());
        rowDate.setOnClickListener(v -> pickDate());
        rowStart.setOnClickListener(v -> pickStartTime());
        rowEnd.setOnClickListener(v -> pickEndTime());
        rowEndSound.setOnClickListener(v -> pickEndSound());
        btnSave.setOnClickListener(v -> saveEvent());
        View pickTask = findViewById(R.id.btnPickTask);
        pickTask.setOnClickListener(v -> startActivityForResult(
                new Intent(this, UnplannedActivity.class).putExtra(UnplannedActivity.EXTRA_PICK, true),
                REQ_PICK_TASK));
        btnCommon.setOnClickListener(v -> showTemplateDialog());
        switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            selectedRemind = isChecked;
            updateLeadUi();
            updateRangeHint();
        });
        for (int i = 0; i < chipIds.length; i++) {
            final int minutes = chipMinutes[i];
            TextView chip = findViewById(chipIds[i]);
            chip.setOnClickListener(v -> {
                if (!selectedRemind) {
                    return;
                }
                selectedLead = minutes;
                updateLeadUi();
            });
        }
        chipStudy.setOnClickListener(v -> setTaskType(Event.TYPE_STUDY));
        chipOther.setOnClickListener(v -> setTaskType(Event.TYPE_OTHER));
        chipRange.setOnClickListener(v -> setKind(Event.KIND_RANGE));
        chipPoint.setOnClickListener(v -> setKind(Event.KIND_POINT));
        switchReminderOnly.setOnCheckedChangeListener((buttonView, isChecked) -> {
            selectedTimerMode = !isChecked;
            updateLeadUi();
            updateRangeHint();
        });
    }

    private boolean isPoint() {
        return Event.KIND_POINT.equals(selectedKind);
    }

    private String effectiveTaskType() {
        return selectedTaskType;
    }

    private void setKind(String kind) {
        if (kind.equals(selectedKind)) {
            return;
        }
        selectedKind = kind;
        if (isPoint()) {
            selectedEnd = selectedStart;
            selectedRemind = true;
            selectedLead = 0;
            selectedTimerMode = true;
        } else if (!selectedEnd.isAfter(selectedStart)) {
            LocalTime candidate = selectedStart.plusHours(1);
            selectedEnd = candidate.isAfter(selectedStart) ? candidate : LocalTime.of(23, 59);
        }
        applyKindUi();
        updateDateTimeViews();
    }

    private void setTaskType(String taskType) {
        selectedTaskType = taskType;
        updateTaskTypeUi();
        updateTimerModeUi();
        updateRangeHint();
        updateLeadUi();
    }

    private void applyKindUi() {
        boolean point = isPoint();
        rowDate.setVisibility(View.VISIBLE);
        tvLabelDate.setVisibility(View.VISIBLE);
        rowStart.setVisibility(View.VISIBLE);
        rowEnd.setVisibility(point ? View.GONE : View.VISIBLE);
        tvLabelTimeRange.setVisibility(View.VISIBLE);
        tvDash.setVisibility(point ? View.GONE : View.VISIBLE);
        startReminderCard.setVisibility(View.VISIBLE);
        endAlarmSection.setVisibility(point ? View.GONE : View.VISIBLE);
        tvStartLabel.setText(point ? "时间" : "开始");
        tvLabelTimeRange.setText(point ? "响铃时间" : "时间范围");
        taskTypeSection.setVisibility(View.VISIBLE);

        chipRange.setBackgroundResource(!point ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        chipRange.setTextColor(getColor(!point ? R.color.white : R.color.ink_soft));
        chipPoint.setBackgroundResource(point ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        chipPoint.setTextColor(getColor(point ? R.color.white : R.color.ink_soft));

        updateTaskTypeUi();
        updateTimerModeUi();
        updateRangeHint();
        updateSoundText();
        updateEndAlarmHint();
        updateLeadUi();
    }

    private void updateTaskTypeUi() {
        boolean study = Event.TYPE_STUDY.equals(selectedTaskType);
        chipStudy.setBackgroundResource(study ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        chipStudy.setTextColor(getColor(study ? R.color.white : R.color.ink_soft));
        chipOther.setBackgroundResource(!study ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        chipOther.setTextColor(getColor(!study ? R.color.white : R.color.ink_soft));
    }

    private void updateTimerModeUi() {
        boolean show = isPoint() && Event.TYPE_STUDY.equals(selectedTaskType);
        rowReminderOnly.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            switchReminderOnly.setChecked(!selectedTimerMode);
        }
    }

    private void updateRangeHint() {
        if (isPoint() && Event.TYPE_STUDY.equals(selectedTaskType)) {
            tvRangeHint.setText(selectedTimerMode
                    ? "到点自动计时，也可在日程卡片上提前启动。结束后需填写认真学习时间。"
                    : "仅提醒：到点只响铃提醒一次并自动完成，不计时。");
        } else if (isPoint()) {
            tvRangeHint.setText("定时闹钟：到点响铃一次并自动完成，不记录学习时长。");
        } else if (Event.TYPE_STUDY.equals(selectedTaskType)) {
            tvRangeHint.setText("答对数学题并确认后自动在后台计时。可在日程卡片中休息、延后或结束。");
        } else {
            tvRangeHint.setText("其他任务：到开始时间提醒，结束时响铃并自动完成，之后可以填写实际用时（不计入学习统计）。");
        }
    }

    private void updateEndAlarmHint() {
        if (Event.TYPE_STUDY.equals(selectedTaskType)) {
            tvEndAlarmHint.setText("结束时响铃；如果还没填写认真学习时间，闹钟会持续响并把音量逐渐调大，直到填完。");
        } else {
            tvEndAlarmHint.setText("结束时按这个声音响铃一次，任务自动完成；之后点击任务可填写实际做了多久。");
        }
    }

    private void pickDate() {
        new DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate = LocalDate.of(year, month + 1, dayOfMonth);
                    updateDateTimeViews();
                },
                selectedDate.getYear(), selectedDate.getMonthValue() - 1, selectedDate.getDayOfMonth()).show();
    }

    private void pickStartTime() {
        new TimePickerDialog(this,
                (view, hourOfDay, minute) -> {
                    LocalTime picked = LocalTime.of(hourOfDay, minute);
                    selectedStart = picked;
                    if (isPoint()) {
                        selectedEnd = picked;
                    } else if (!selectedEnd.isAfter(selectedStart)) {
                        LocalTime next = picked.plusHours(1);
                        selectedEnd = next.isAfter(picked) ? next : LocalTime.of(23, 59);
                    }
                    updateDateTimeViews();
                },
                selectedStart.getHour(), selectedStart.getMinute(), true).show();
    }

    private void pickEndTime() {
        new TimePickerDialog(this,
                (view, hourOfDay, minute) -> {
                    selectedEnd = LocalTime.of(hourOfDay, minute);
                    updateDateTimeViews();
                },
                selectedEnd.getHour(), selectedEnd.getMinute(), true).show();
    }

    private void updateDateTimeViews() {
        tvDateValue.setText(TimeUtils.dateFull(selectedDate));
        tvStartTime.setText(TimeUtils.timeText(selectedStart));
        tvEndTime.setText(TimeUtils.timeText(selectedEnd));
    }

    private void updateLeadUi() {
        boolean studyRange = !isPoint() && Event.TYPE_STUDY.equals(selectedTaskType);
        boolean timer = isPoint() && Event.TYPE_STUDY.equals(selectedTaskType) && selectedTimerMode;
        // 仅提醒的闹钟本身必须响铃，学习计时则允许用户单独关闭开始铃声。
        if (isPoint() && !timer) {
            selectedRemind = true;
        }
        switchReminder.setVisibility(isPoint() && !timer ? View.GONE : View.VISIBLE);
        switchReminder.setChecked(selectedRemind);
        String summary;
        if (isPoint()) {
            summary = timer ? (selectedRemind ? "到点响铃并计时" : "仅在后台开始计时") : "到点响铃一次";
        } else if (!selectedRemind) {
            summary = studyRange ? "开始时页面必弹，不响铃" : getString(R.string.lead_off);
        } else if (selectedLead <= 0) {
            summary = studyRange ? "开始时页面弹出，同时响铃" : getString(R.string.lead_on_time);
        } else {
            summary = getString(R.string.lead_ahead, selectedLead);
        }
        tvReminderSummary.setText(summary);
        leadGroup.setVisibility(selectedRemind && !studyRange && !isPoint() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < chipIds.length; i++) {
            TextView chip = findViewById(chipIds[i]);
            boolean active = selectedRemind && chipMinutes[i] == selectedLead;
            chip.setBackgroundResource(active ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
            chip.setTextColor(active ? getColor(R.color.white) : getColor(R.color.ink_soft));
            chip.setEnabled(selectedRemind);
            chip.setAlpha(selectedRemind ? 1f : 0.45f);
        }
    }

    private void updateSoundText() {
        tvEndSound.setText(getRingtoneTitle(selectedSoundUri));
    }

    private String getRingtoneTitle(String uriString) {
        if (uriString == null || uriString.trim().isEmpty()) {
            return "默认闹钟";
        }
        try {
            Ringtone ringtone = RingtoneManager.getRingtone(this, Uri.parse(uriString));
            if (ringtone != null) {
                CharSequence title = ringtone.getTitle(this);
                if (title != null && title.length() > 0) {
                    return title.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return "自定义闹钟";
    }

    private void pickEndSound() {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "选择结束闹钟声音");
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        if (selectedSoundUri != null && !selectedSoundUri.isEmpty()) {
            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(selectedSoundUri));
        } else {
            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, DayFlowApp.defaultAlarmUri());
        }
        try {
            startActivityForResult(intent, REQ_SOUND);
        } catch (Exception ex) {
            Toast.makeText(this, "没有可用的系统铃声选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_TASK && resultCode == RESULT_OK && data != null) {
            sourceSelected = true;
            unplannedId = data.getLongExtra(EXTRA_UNPLANNED_ID, -1L);
            todoId = data.getLongExtra(EXTRA_TODO_ID, -1L);
            selectedTemplateId = -1L;
            etTitle.setText(data.getStringExtra(EXTRA_PREFILL_TITLE));
            return;
        }
        if (requestCode == REQ_SOUND && resultCode == RESULT_OK) {
            Uri picked = null;
            if (data != null) {
                try {
                    picked = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
                } catch (Exception ignored) {
                }
            }
            selectedSoundUri = picked == null ? "" : picked.toString();
            updateSoundText();
        }
    }

    private void showTemplateDialog() {
        final List<CommonTemplate> templates = db.getTemplates();
        String currentTitle = etTitle.getText().toString().trim();
        if (templates.isEmpty()) {
            AlertDialog.Builder builder = new AlertDialog.Builder(this)
                    .setTitle("常用事件")
                    .setMessage("还没有常用事件。\n先填好标题、类型和时长，再点「保存当前为常用」，之后就能直接选。")
                    .setNegativeButton("关闭", null);
            if (!currentTitle.isEmpty() && !isPoint()) {
                builder.setNeutralButton("保存当前为常用", (dialog, which) -> saveCurrentAsTemplate());
            }
            builder.show();
            return;
        }

        String[] items = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) {
            CommonTemplate t = templates.get(i);
            String type = Event.TYPE_STUDY.equals(t.taskType) ? "学习" : "其他";
            String duration = t.planMinutes > 0 ? " · " + t.planMinutes + "分钟" : "";
            items[i] = t.title + " · " + type + duration;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("选择常用事件")
                .setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, items),
                        (dialog, which) -> applyTemplate(templates.get(which)))
                .setNeutralButton("保存当前为常用", null)
                .setNegativeButton("取消", null);
        final AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            neutral.setEnabled(!currentTitle.isEmpty() && !isPoint());
            neutral.setOnClickListener(v -> {
                if (saveCurrentAsTemplate()) {
                    dialog.dismiss();
                    showTemplateDialog();
                }
            });
        });
        dialog.show();
    }

    private boolean saveCurrentAsTemplate() {
        String title = etTitle.getText().toString().trim();
        if (title.isEmpty()) {
            Toast.makeText(this, "先填写标题", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (isPoint()) {
            Toast.makeText(this, "定时闹钟不保存为带时长的常用事件", Toast.LENGTH_SHORT).show();
            return false;
        }
        CommonTemplate template = new CommonTemplate();
        template.title = title;
        template.taskType = effectiveTaskType();
        template.planMinutes = Math.max(1, TimeUtils.minutesBetween(
                TimeUtils.millis(selectedDate, selectedStart),
                TimeUtils.millis(selectedDate, selectedEnd)));
        db.insertTemplate(template);
        selectedTemplateId = template.id;
        Toast.makeText(this, "已保存为常用事件", Toast.LENGTH_SHORT).show();
        return true;
    }

    private void applyTemplate(CommonTemplate template) {
        sourceSelected = true;
        unplannedId = todoId = -1L;
        etTitle.setText(template.title);
        selectedTaskType = template.taskType == null ? Event.TYPE_STUDY : template.taskType;
        selectedTemplateId = template.id;
        if (!isPoint() && template.planMinutes > 0) {
            LocalTime candidate = selectedStart.plusMinutes(template.planMinutes);
            selectedEnd = candidate.isAfter(selectedStart) ? candidate : LocalTime.of(23, 59);
            updateDateTimeViews();
        }
        applyKindUi();
        Toast.makeText(this, "已套用常用事件", Toast.LENGTH_SHORT).show();
    }

    private void saveEvent() {
        String title = etTitle.getText().toString().trim();
        if (title.isEmpty()) {
            etTitle.setError(getString(R.string.title_empty));
            etTitle.requestFocus();
            return;
        }
        boolean point = isPoint();
        if (!point && !selectedEnd.isAfter(selectedStart)) {
            Toast.makeText(this, R.string.time_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        String type = effectiveTaskType();
        long now = System.currentTimeMillis();
        long startAt = TimeUtils.millis(selectedDate, selectedStart);
        long endAt = point ? startAt : TimeUtils.millis(selectedDate, selectedEnd);

        Event existing = eventId > 0 ? db.getById(eventId) : null;
        if (eventId > 0 && existing == null) {
            Toast.makeText(this, "原日程已变更，请重新打开", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Event event = existing != null ? existing : new Event();
        boolean studyTask = Event.TYPE_STUDY.equals(type);
        boolean rangeStudy = studyTask && !point;
        boolean timerStudy = studyTask && point && selectedTimerMode;
        boolean scheduleChanged = existing == null
                || !selectedKind.equals(existing.kind)
                || !type.equals(existing.taskType)
                || existing.startAt != startAt
                || existing.endAt != endAt
                || (point && existing.timerMode != timerStudy);
        boolean move = existing != null && scheduleChanged;
        if (move && (existing.timerActive || StudyStats.needsReview(existing)
                || (existing.interrupted && !existing.interruptResolved))) {
            Toast.makeText(this, "请先结束计时、完成复盘并处理打断", Toast.LENGTH_SHORT).show();
            return;
        }
        if (getIntent().hasExtra(EXTRA_MOVE_TO) && !move) {
            Toast.makeText(this, "请选择新的安排时间", Toast.LENGTH_SHORT).show();
            return;
        }

        event.title = title;
        event.note = etNote.getText().toString().trim();
        event.date = selectedDate.toString();
        event.startAt = startAt;
        event.endAt = endAt;
        event.kind = selectedKind;
        event.taskType = type;
        event.remind = (point && !timerStudy) || selectedRemind;
        event.leadMinutes = selectedLead;
        event.templateId = selectedTemplateId;
        event.endSoundUri = point ? "" : (selectedSoundUri == null ? "" : selectedSoundUri);
        event.timerMode = timerStudy;
        if (scheduleChanged) {
            event.plannedStudyMinutes = rangeStudy ? TimeUtils.minutesBetween(startAt, endAt) : 0;
            event.actualDoingMinutes = 0;
            event.interrupted = false;
            event.interruptResolved = false;
            event.interruptStartedAt = 0;
            event.interruptAccumulatedMs = 0;
            event.interruptKind = "";
            event.actualStudyMinutes = 0;
            event.checkYes = 0;
            event.checkNo = 0;
            event.bad = false;
            event.reviewed = !studyTask || (point && !selectedTimerMode);
            event.completed = endAt <= now;
            event.breakSeconds = 0;
            event.breakStartedAt = 0;
            event.timerActive = false;
            event.timerStartedAt = 0;
            event.timerAccumulatedMs = 0;
            event.studyStartedAt = 0;
            ReminderScheduler.prepareCheckTimes(event);
        }

        boolean hasSource = unplannedId > 0 || todoId > 0;
        Event previous = (hasSource || sourceSelected) && existing != null ? db.getById(eventId) : null;
        if (hasSource || sourceSelected) {
            event.sourceType = unplannedId > 0 ? "unplanned" : (todoId > 0 ? "todo" : "");
            event.sourceId = unplannedId > 0 ? unplannedId : todoId;
        }
        if (move) {
            if (!db.reschedule(event, now)) {
                Toast.makeText(this, "原日程已变更，请重新打开", Toast.LENGTH_SHORT).show();
                return;
            }
        } else if (existing != null) {
            db.update(event);
        } else {
            db.insert(event);
        }
        if (previous != null && previous.sourceId > 0) {
            db.restoreSource(previous);
            if ("todo".equals(previous.sourceType)) TodoScheduler.rescheduleAll(this);
        }
        if (hasSource || (move && event.sourceId > 0)) {
            db.consumeSource(event);
            if ("todo".equals(event.sourceType)) TodoScheduler.cancelTodo(this, event.sourceId);
        }
        prefs.edit()
                .putInt("last_lead", selectedLead)
                .putBoolean("last_remind", event.remind)
                .apply();
        ReminderScheduler.scheduleEvent(this, event);
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_EVENT_ID, event.id));
        if (move) {
            Toast.makeText(this, "已重新安排，原任务保留在当日复盘", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    private void confirmDelete() {
        if (eventId <= 0) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_title)
                .setMessage(R.string.delete_message)
                .setPositiveButton(R.string.delete_confirm, (dialog, which) -> {
                    long now = System.currentTimeMillis();
                    db.stopBreak(eventId, now);
                    db.softDelete(eventId, now);
                    ReminderScheduler.cancelAll(this, eventId);
                    Toast.makeText(this, "已移入回收站，首页顶部下拉可恢复", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("source_selected", sourceSelected);
        outState.putLong(EXTRA_UNPLANNED_ID, unplannedId);
        outState.putLong(EXTRA_TODO_ID, todoId);
        outState.putString("date", selectedDate.toString());
        outState.putString("start", selectedStart.toString());
        outState.putString("end", selectedEnd.toString());
        outState.putInt("lead", selectedLead);
        outState.putBoolean("remind", selectedRemind);
        outState.putString("kind", selectedKind);
        outState.putString("task_type", selectedTaskType);
        outState.putBoolean("timer_mode", selectedTimerMode);
        outState.putString("sound_uri", selectedSoundUri);
        outState.putLong("template_id", selectedTemplateId);
    }
}
