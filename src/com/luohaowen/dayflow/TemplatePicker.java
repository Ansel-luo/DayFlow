package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputFilter;
import android.widget.EditText;
import android.widget.Toast;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/** 新建日程和随时开始共用。无固定时长的常用任务只套用标题和类型。 */
final class TemplatePicker {
    private TemplatePicker() {}

    static void show(Activity host, String title, String type, int minutes,
                     Consumer<CommonTemplate> select, LongConsumer deleted) {
        List<CommonTemplate> templates = EventDb.get(host).getTemplates();
        String[] names = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) {
            CommonTemplate t = templates.get(i);
            names[i] = t.title + (Event.TYPE_STUDY.equals(t.taskType) ? " · 学习" : " · 其他")
                    + (t.planMinutes > 0 ? " · " + TimeUtils.minutesText(t.planMinutes) : "");
        }
        AlertDialog.Builder picker = new AlertDialog.Builder(host)
                .setTitle("常用任务")
                .setNegativeButton("取消", null)
                .setPositiveButton("新建常用", (dialog, which) -> create(host, title, type, minutes, select));
        if (names.length == 0) {
            picker.setMessage("还没有常用任务，可以把当前任务保存为常用。");
        } else {
            picker.setItems(names, (dialog, index) -> select.accept(templates.get(index)));
            picker.setNeutralButton("删除常用", (dialog, which) ->
                    new AlertDialog.Builder(host).setTitle("选择要删除的常用任务")
                            .setItems(names, (d, index) -> {
                                CommonTemplate target = templates.get(index);
                                confirmDelete(host, target, () -> deleted.accept(target.id));
                            }).setNegativeButton("取消", null).show());
        }
        picker.show();
    }

    private static void create(Activity host, String title, String type, int minutes,
                               Consumer<CommonTemplate> select) {
        EditText input = new EditText(host);
        input.setHint("常用任务名称");
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        input.setText(title);
        input.setSelection(input.length());
        String detail = Event.TYPE_STUDY.equals(type) ? "学习任务" : "其他任务";
        AlertDialog dialog = new AlertDialog.Builder(host)
                .setTitle("新建常用任务")
                .setMessage(detail + (minutes > 0 ? " · " + TimeUtils.minutesText(minutes) : " · 不限定时长"))
                .setPositiveButton("保存并使用", null)
                .setNegativeButton("取消", null).create();
        int inset = Math.round(20 * host.getResources().getDisplayMetrics().density);
        dialog.setView(input, inset, 0, inset, 0);
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) {
                input.setError("请填写任务名称");
                return;
            }
            CommonTemplate t = new CommonTemplate();
            t.title = name;
            t.taskType = type;
            t.planMinutes = minutes;
            EventDb.get(host).insertTemplate(t);
            dialog.dismiss();
            select.accept(t);
            Toast.makeText(host, "已保存为常用任务", Toast.LENGTH_SHORT).show();
        }));
        dialog.show();
    }

    static void confirmDelete(Activity host, CommonTemplate template, Runnable deleted) {
        new AlertDialog.Builder(host).setTitle("删除常用任务？")
                .setMessage("删除「" + template.title + "」后，已建日程和历史记录仍会保留。")
                .setPositiveButton("删除", (d, which) -> {
                    EventDb.get(host).deleteTemplate(template.id);
                    deleted.run();
                })
                .setNegativeButton("取消", null).show();
    }
}
