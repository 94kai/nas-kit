package top.fnaio.direct;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机、App 更新或系统时间/时区变化后补一次同步（系统日历事件由系统日历自身持久化）。 */
public final class JotBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) return;
        String trigger = "boot";
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) trigger = "update";
        else if (Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) trigger = "time";
        JotAgendaSync.enqueue(context, trigger);
    }
}
