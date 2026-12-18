package top.fnaio.direct;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Jot 日程同步的本地记录：每次同步结果、最后成功时间和同步历史。 */
final class JotSyncStore {
    private static final String PREFS = "jot_sync";
    private static final String KEY_LAST_SUCCESS = "last_success";
    private static final String KEY_LAST_ATTEMPT = "last_attempt";
    private static final String KEY_LAST_TRIGGER = "last_trigger";
    private static final String KEY_LAST_ERROR = "last_error";
    private static final String KEY_HISTORY = "history";
    private static final int MAX_HISTORY = 200;

    private JotSyncStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static long lastSuccess(Context context) {
        return prefs(context).getLong(KEY_LAST_SUCCESS, 0L);
    }

    static long lastAttempt(Context context) {
        return prefs(context).getLong(KEY_LAST_ATTEMPT, 0L);
    }

    static String lastTrigger(Context context) {
        return prefs(context).getString(KEY_LAST_TRIGGER, "");
    }

    static String lastError(Context context) {
        return prefs(context).getString(KEY_LAST_ERROR, "");
    }

    /** 返回形如「3 分钟前更新」的相对时间。 */
    static String relative(long at) {
        long diff = Math.max(0L, System.currentTimeMillis() - at);
        if (diff < 60_000L) return "刚刚更新";
        long minutes = diff / 60_000L;
        if (minutes < 60) return minutes + "分钟前更新";
        long hours = minutes / 60;
        if (hours < 24) return hours + "小时前更新";
        return (hours / 24) + "天前更新";
    }

    static String formatClock(long at) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(at));
    }

    /** 小组件底部展示真实同步时间：当天只显示时分，跨天补月日。 */
    static String lastUpdateClock(Context context) {
        long at = lastSuccess(context);
        if (at <= 0) return "尚未更新";
        LocalDate day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate();
        String time = new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(at));
        if (day.equals(LocalDate.now())) return time + " 更新";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(at)) + " 更新";
    }

    static String formatFull(long at) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(at));
    }

    static String triggerLabel(String trigger) {
        if (trigger == null) return "后台同步";
        switch (trigger) {
            case "widget": return "小组件刷新";
            case "manual": return "手动刷新";
            case "app": return "打开 Jot";
            case "app-open": return "进入 Jot";
            case "app-close": return "离开 Jot";
            case "boot": return "开机";
            case "update": return "应用更新";
            case "time": return "时间变更";
            case "fallback": return "后台兜底";
            case "sync": return "后台同步";
            default: return trigger;
        }
    }

    static JSONArray history(Context context) {
        String raw = prefs(context).getString(KEY_HISTORY, null);
        if (raw == null) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static void record(Context context, String trigger, boolean ok, String error,
                       int items, int added, int updated, int removed, int calendarEvents,
                       long at, long durationMs) {
        SharedPreferences p = prefs(context);
        SharedPreferences.Editor editor = p.edit();
        if (ok) {
            editor.putLong(KEY_LAST_SUCCESS, at);
            editor.putString(KEY_LAST_ERROR, "");
        } else {
            editor.putString(KEY_LAST_ERROR, error == null ? "" : error);
        }
        editor.putLong(KEY_LAST_ATTEMPT, at);
        editor.putString(KEY_LAST_TRIGGER, trigger == null ? "" : trigger);

        JSONArray history = history(context);
        JSONObject entry = new JSONObject();
        try {
            entry.put("at", at);
            entry.put("trigger", trigger == null ? "" : trigger);
            entry.put("ok", ok);
            entry.put("error", error == null ? "" : error);
            entry.put("items", items);
            entry.put("added", added);
            entry.put("updated", updated);
            entry.put("removed", removed);
            entry.put("events", calendarEvents);
            entry.put("duration", durationMs);
        } catch (JSONException ignored) {
        }
        JSONArray next = new JSONArray();
        int start = Math.max(0, history.length() - MAX_HISTORY + 1);
        for (int i = start; i < history.length(); i++) next.put(history.opt(i));
        next.put(entry);
        editor.putString(KEY_HISTORY, next.toString());
        editor.apply();
    }

}
