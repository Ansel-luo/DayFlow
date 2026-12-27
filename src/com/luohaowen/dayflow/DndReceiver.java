package com.luohaowen.dayflow;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class DndReceiver extends BroadcastReceiver {
    public static final String ACTION_START = "com.luohaowen.dayflow.action.AUTO_DND_START";
    public static final String ACTION_END = "com.luohaowen.dayflow.action.AUTO_DND_END";

    @Override
    public void onReceive(Context context, Intent intent) {
        DndScheduler.sync(context);
    }
}
