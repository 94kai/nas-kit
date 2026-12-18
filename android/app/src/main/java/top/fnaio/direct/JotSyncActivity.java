package top.fnaio.direct;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

/** Jot 悬浮球里的原生页面：系统日历同步状态和同步记录。 */
public final class JotSyncActivity extends Activity {
    private LinearLayout logList;
    private TextView summary;
    private TextView permissionSummary;
    private boolean receiverRegistered;

    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            render();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_jot_sync);
        if (Build.VERSION.SDK_INT >= 23) {
            getWindow().setStatusBarColor(getColor(R.color.jot_sync_bg));
            getWindow().setNavigationBarColor(getColor(R.color.jot_sync_bg));
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        summary = findViewById(R.id.sync_summary);
        permissionSummary = findViewById(R.id.permission_summary);
        logList = findViewById(R.id.log_list);
        findViewById(R.id.sync_back).setOnClickListener(v -> finish());
        findViewById(R.id.sync_now).setOnClickListener(v -> {
            JotAgendaSync.enqueue(this, "manual");
            Toast.makeText(this, "已请求同步", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.calendar_permission).setOnClickListener(v -> requestCalendarPermission());
        findViewById(R.id.calendar_open).setOnClickListener(v -> openCalendar());
        maybeAskCalendarPermission();
    }

    private void maybeAskCalendarPermission() {
        if (JotCalendarSync.hasPermission(this)) return;
        android.content.SharedPreferences prefs = getSharedPreferences("jot_sync", MODE_PRIVATE);
        if (prefs.getBoolean("calendar_prompted", false)) return;
        prefs.edit().putBoolean("calendar_prompted", true).apply();
        requestCalendarPermission();
    }

    private void requestCalendarPermission() {
        if (JotCalendarSync.hasPermission(this)) {
            Toast.makeText(this, "日历权限已允许", Toast.LENGTH_SHORT).show();
            return;
        }
        requestPermissions(new String[]{
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR
        }, 811);
    }

    private void openCalendar() {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR));
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI));
            } catch (ActivityNotFoundException ignored) {
                openAppDetails();
            }
        }
    }

    private void openAppDetails() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(JotAgendaSyncWorker.ACTION_SYNC_DONE);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(syncReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(syncReceiver, filter);
            }
            receiverRegistered = true;
        }
        render();
    }

    @Override
    protected void onPause() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(syncReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 811) {
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) if (result != PackageManager.PERMISSION_GRANTED) granted = false;
            if (granted) JotAgendaSync.enqueue(this, "manual");
            else Toast.makeText(this, "需要日历权限才能写入闹钟提醒", Toast.LENGTH_LONG).show();
        }
        render();
    }

    private void render() {
        long success = JotSyncStore.lastSuccess(this);
        long attempt = JotSyncStore.lastAttempt(this);
        String error = JotSyncStore.lastError(this);
        StringBuilder state = new StringBuilder();
        state.append("上次成功：").append(success > 0
                ? JotSyncStore.formatFull(success) + " · " + JotSyncStore.relative(success)
                : "尚未成功");
        state.append("\n上次尝试：");
        if (attempt > 0) {
            state.append(JotSyncStore.formatFull(attempt))
                    .append(" · ").append(JotSyncStore.triggerLabel(JotSyncStore.lastTrigger(this)))
                    .append(" · ").append(error.isEmpty() ? "成功" : "失败：" + error);
        } else {
            state.append("暂无");
        }
        state.append("\n日历事件：").append(JotCalendarSync.count(this)).append(" 个");
        summary.setText(state.toString());

        boolean allowed = JotCalendarSync.hasPermission(this);
        String target = JotCalendarSync.targetName(this);
        permissionSummary.setText("系统日历：" + (allowed ? "已允许" : "未允许")
                + " · 目标日历：" + (target.isEmpty() ? "尚未同步" : target)
                + " · 提醒方式：闹钟提醒");
        renderLogs(JotSyncStore.history(this));
    }

    private void renderLogs(JSONArray history) {
        logList.removeAllViews();
        if (history.length() == 0) {
            addEmpty(logList, "暂无更新记录");
            return;
        }
        int shown = 0;
        for (int i = history.length() - 1; i >= 0; i--) {
            JSONObject log = history.optJSONObject(i);
            if (log == null) continue;
            logList.addView(logRow(log, i == 0));
            shown++;
        }
        if (shown == 0) addEmpty(logList, "暂无更新记录");
    }

    private View logRow(JSONObject log, boolean last) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        boolean ok = log.optBoolean("ok", false);
        long at = log.optLong("at", 0L);
        String trigger = JotSyncStore.triggerLabel(log.optString("trigger", ""));
        TextView first = new TextView(this);
        first.setText(JotSyncStore.formatClock(at) + " · " + trigger + " · " + (ok ? "成功" : "失败"));
        first.setTextSize(12);
        first.setTextColor(getColor(ok ? R.color.jot_sync_green : R.color.jot_sync_red));
        first.setSingleLine(true);
        row.addView(first);

        TextView detail = new TextView(this);
        if (ok) {
            int events = log.has("events") ? log.optInt("events", 0) : log.optInt("alarms", 0);
            detail.setText(log.optInt("items", 0) + " 条 · 新增 " + log.optInt("added", 0)
                    + " / 更新 " + log.optInt("updated", 0)
                    + " / 取消 " + log.optInt("removed", 0)
                    + " · 日历 " + events
                    + " · " + log.optLong("duration", 0) + " ms");
        } else {
            detail.setText(log.optString("error", "同步失败"));
        }
        detail.setTextSize(11);
        detail.setTextColor(getColor(R.color.jot_sync_mut));
        detail.setPadding(0, dp(3), 0, 0);
        row.addView(detail);
        if (!last) row.addView(divider());
        return row;
    }

    private View divider() {
        View line = new View(this);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        line.setBackgroundColor(getColor(R.color.jot_sync_line));
        return line;
    }

    private void addEmpty(LinearLayout container, String text) {
        TextView empty = new TextView(this);
        empty.setText(text);
        empty.setTextSize(12);
        empty.setTextColor(getColor(R.color.jot_sync_mut));
        empty.setPadding(0, dp(18), 0, dp(18));
        empty.setGravity(android.view.Gravity.CENTER);
        container.addView(empty);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
