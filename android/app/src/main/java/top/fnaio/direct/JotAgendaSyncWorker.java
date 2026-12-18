package top.fnaio.direct;

import android.content.Context;
import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.SSLException;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 拉取未来几天的日程/提醒/待办，更新小组件缓存，并写入系统日历的闹钟提醒。 */
public final class JotAgendaSyncWorker extends Worker {
    static final String ACTION_SYNC_DONE = "top.fnaio.direct.JOT_SYNC_DONE";

    public JotAgendaSyncWorker(@NonNull Context appContext, @NonNull WorkerParameters params) {
        super(appContext, params);
    }

    private static final class SyncData {
        final JSONArray entries;
        final int items;

        SyncData(JSONArray entries, int items) {
            this.entries = entries;
            this.items = items;
        }
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        String trigger = getInputData().getString("trigger");
        if (trigger == null || trigger.isEmpty()) trigger = "sync";
        long started = System.currentTimeMillis();
        int items = 0, added = 0, updated = 0, removed = 0;
        int eventCount = JotCalendarSync.count(context);
        boolean fetched = false, ok = false;
        String error = "";
        try {
            String base = AgendaWidgetData.base(context);
            if (base == null) throw new IllegalStateException("未配置 Jot 链接");
            String cookie = AgendaWidgetData.cookie(context, base);
            if (cookie == null || cookie.isEmpty()) throw new IllegalStateException("未登录 Jot");
            String date = LocalDate.now().toString();
            String body = AgendaWidgetData.get(base + "/api/agenda?date=" + date + "&days=8", cookie);
            JSONObject root = new JSONObject(body);
            SyncData data = collect(root);
            items = data.items;
            context.getSharedPreferences("jot_widget", Context.MODE_PRIVATE).edit()
                    .putString("agenda", body).apply();
            fetched = true;
            try {
                JotCalendarSync.SyncResult result = JotCalendarSync.sync(context, data.entries);
                added = result.added;
                updated = result.updated;
                removed = result.removed;
                eventCount = result.count;
                ok = true;
            } catch (Exception e) {
                error = friendly(e);
            }
        } catch (Exception e) {
            error = friendly(e);
        }
        long finished = System.currentTimeMillis();
        JotSyncStore.record(context, trigger, ok, error, items, added, updated, removed, eventCount,
                finished, finished - started);
        if (fetched) AgendaWidgetProvider.updateAll(context);
        Intent done = new Intent(ACTION_SYNC_DONE).setPackage(context.getPackageName());
        context.sendBroadcast(done);
        return Result.success();
    }

    private static String friendly(Exception e) {
        if (e instanceof UnknownHostException) return "网络不可用";
        if (e instanceof SocketTimeoutException) return "请求超时";
        if (e instanceof SSLException) return "HTTPS 连接失败";
        if (e instanceof IOException) return "网络错误";
        if (e instanceof JSONException) return "返回数据格式错误";
        String message = e.getMessage();
        if (message == null || message.isEmpty()) return e.getClass().getSimpleName();
        return message;
    }

    private static SyncData collect(JSONObject root) throws Exception {
        List<JSONObject> days = new ArrayList<>();
        JSONArray range = root.optJSONArray("days");
        if (range != null) {
            for (int i = 0; i < range.length(); i++) {
                JSONObject day = range.optJSONObject(i);
                if (day != null) days.add(day);
            }
        } else {
            JSONObject today = root.optJSONObject("today");
            JSONObject tomorrow = root.optJSONObject("tomorrow");
            if (today != null) days.add(today);
            if (tomorrow != null) days.add(tomorrow);
        }
        Map<String, JSONObject> entries = new LinkedHashMap<>();
        int items = 0;
        long now = System.currentTimeMillis();
        for (JSONObject day : days) {
            String date = day.optString("date", "");
            JSONArray dayItems = day.optJSONArray("items");
            if (date.isEmpty() || dayItems == null) continue;
            for (int i = 0; i < dayItems.length(); i++) {
                JSONObject item = dayItems.optJSONObject(i);
                if (item == null) continue;
                items++;
                String kind = item.optString("kind", "todo");
                if ("todo".equals(kind) && item.optBoolean("done", false)) continue;
                String time = item.optString("time", "09:00");
                long id = item.optLong("id", 0L);
                int lead = item.optInt("lead", 0);
                LocalDateTime local;
                try {
                    local = LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time));
                } catch (Exception ignored) {
                    continue;
                }
                long startAt = local.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                if (startAt <= now + 1000L) continue;
                String key;
                String title = item.optString("title", "无标题");
                String description;
                if ("event".equals(kind)) {
                    key = "event:" + id + ":" + date + ":" + time;
                    title = "日程：" + title;
                    description = "来自 Jot 日程";
                } else if ("remind".equals(kind)) {
                    key = "remind:" + id + ":" + date + ":" + time + ":" + lead;
                    title = "提前" + lead + "天：" + title;
                    description = "来自 Jot 提前提醒";
                } else if ("todo".equals(kind)) {
                    key = "todo:" + id + ":" + date + ":" + time;
                    title = "待办：" + title;
                    description = "来自 Jot 待办";
                } else {
                    continue;
                }
                if (entries.containsKey(key)) continue;
                JSONObject entry = new JSONObject();
                entry.put("key", key);
                entry.put("kind", kind);
                entry.put("id", id);
                entry.put("title", title);
                entry.put("date", date);
                entry.put("time", time);
                entry.put("startAt", startAt);
                entry.put("description", description);
                entry.put("reminders", new JSONArray().put(0));
                entries.put(key, entry);
            }
        }
        List<JSONObject> sorted = new ArrayList<>(entries.values());
        sorted.sort(Comparator.comparingLong(a -> a.optLong("startAt", 0L)));
        JSONArray array = new JSONArray();
        for (JSONObject entry : sorted) array.put(entry);
        return new SyncData(array, items);
    }
}
