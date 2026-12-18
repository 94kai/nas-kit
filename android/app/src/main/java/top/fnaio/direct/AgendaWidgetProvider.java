package top.fnaio.direct;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Jot 桌面小组件：只显示今天和明天的日程、提前提醒和有日期的待办，支持翻页。 */
public final class AgendaWidgetProvider extends AppWidgetProvider {
    private static final String ACTION_REFRESH = "top.fnaio.direct.JOT_WIDGET_REFRESH";
    private static final String ACTION_PREV = "top.fnaio.direct.JOT_WIDGET_PREV";
    private static final String ACTION_NEXT = "top.fnaio.direct.JOT_WIDGET_NEXT";
    private static final String ACTION_NOOP = "top.fnaio.direct.JOT_WIDGET_NOOP";
    private static final String EXTRA_WIDGET_ID = "widget_id";
    private static final int ITEM_HEIGHT_DP = 33;
    private static final int FIXED_CHROME_DP = 48;
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private static final class Entry {
        final String day;
        final JSONObject item;

        Entry(String day, JSONObject item) {
            this.day = day;
            this.item = item;
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (ACTION_NOOP.equals(action)) return;
        if (ACTION_PREV.equals(action) || ACTION_NEXT.equals(action)) {
            int widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                AgendaWidgetData.changePage(context, widgetId, ACTION_NEXT.equals(action) ? 1 : -1);
                updateWidget(context, widgetId);
            }
            return;
        }
        if (ACTION_REFRESH.equals(action)) {
            updateAll(context);
            JotAgendaSync.enqueue(context, "manual");
            return;
        }
        super.onReceive(context, intent);
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        updateAll(context);
        JotAgendaSync.enqueue(context, "widget");
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int widgetId, android.os.Bundle options) {
        updateWidget(context, widgetId);
    }

    static void refreshAll(Context context, String trigger) {
        updateAll(context);
        JotAgendaSync.enqueue(context, trigger);
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, AgendaWidgetProvider.class));
        for (int id : ids) updateWidget(context, id);
    }

    private static void updateWidget(Context context, int widgetId) {
        AppWidgetManager.getInstance(context).updateAppWidget(widgetId, build(context, widgetId));
    }

    private static RemoteViews build(Context context, int widgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_agenda);
        LocalDate today = LocalDate.now();
        views.setTextViewText(R.id.widget_updated, JotSyncStore.lastUpdateClock(context));
        views.setOnClickPendingIntent(R.id.widget_refresh, broadcast(context, ACTION_REFRESH, widgetId));
        views.setOnClickPendingIntent(R.id.widget_root, noop(context));

        String raw = AgendaWidgetData.agenda(context);
        if (raw == null) {
            showMessage(views, "打开 Jot 连接后点刷新");
            return views;
        }
        try {
            JSONObject root = new JSONObject(raw);
            JSONObject todayGroup = root.getJSONObject("today");
            JSONObject tomorrowGroup = root.getJSONObject("tomorrow");
            String todayDate = todayGroup.getString("date");
            String tomorrowDate = tomorrowGroup.getString("date");
            if (!todayDate.equals(today.toString()) || !tomorrowDate.equals(today.plusDays(1).toString())) {
                showMessage(views, "点刷新获取今天和明天");
                return views;
            }
            JSONArray todayItems = todayGroup.optJSONArray("items");
            JSONArray tomorrowItems = tomorrowGroup.optJSONArray("items");
            Set<String> reminderKeys = new HashSet<>();
            collectReminderKeys(todayItems, reminderKeys);
            collectReminderKeys(tomorrowItems, reminderKeys);
            List<Entry> entries = new ArrayList<>();
            if (todayItems != null) {
                for (int i = 0; i < todayItems.length(); i++) {
                    JSONObject item = todayItems.optJSONObject(i);
                    if (item != null && shouldShowWidgetItem(item, todayDate, reminderKeys)) {
                        entries.add(new Entry("今天", item));
                    }
                }
            }
            if (tomorrowItems != null) {
                for (int i = 0; i < tomorrowItems.length(); i++) {
                    JSONObject item = tomorrowItems.optJSONObject(i);
                    if (item != null && shouldShowWidgetItem(item, tomorrowDate, reminderKeys)) {
                        entries.add(new Entry("明天", item));
                    }
                }
            }
            if (entries.isEmpty()) {
                showMessage(views, "今天和明天没有安排");
                return views;
            }

            int available = availableBodyHeight(context, widgetId);
            int rowsPerPage = Math.max(1, available / ITEM_HEIGHT_DP);
            int totalPages = (entries.size() + rowsPerPage - 1) / rowsPerPage;
            int page = Math.max(0, Math.min(AgendaWidgetData.page(context, widgetId), totalPages - 1));
            AgendaWidgetData.setPage(context, widgetId, page);

            views.removeAllViews(R.id.widget_rows);
            views.setViewVisibility(R.id.widget_rows, View.VISIBLE);
            views.setViewVisibility(R.id.widget_empty, View.GONE);

            int from = page * rowsPerPage, to = Math.min(entries.size(), from + rowsPerPage);
            for (int i = from; i < to; i++) {
                views.addView(R.id.widget_rows, row(context, widgetId, entries.get(i), i));
            }
            for (int i = to - from; i < rowsPerPage; i++) {
                views.addView(R.id.widget_rows, new RemoteViews(context.getPackageName(), R.layout.widget_agenda_spacer));
            }

            views.setViewVisibility(R.id.widget_pager_group, totalPages > 1 ? View.VISIBLE : View.GONE);
            if (totalPages > 1) {
                views.setTextViewText(R.id.widget_page, (page + 1) + " / " + totalPages);
                boolean hasPrev = page > 0, hasNext = page < totalPages - 1;
                views.setInt(R.id.widget_prev, "setBackgroundResource",
                        hasPrev ? R.drawable.widget_pager_bg : R.drawable.widget_pager_off_bg);
                views.setTextColor(R.id.widget_prev, context.getColor(hasPrev ? R.color.widget_green : R.color.widget_faint));
                views.setInt(R.id.widget_next, "setBackgroundResource",
                        hasNext ? R.drawable.widget_pager_bg : R.drawable.widget_pager_off_bg);
                views.setTextColor(R.id.widget_next, context.getColor(hasNext ? R.color.widget_green : R.color.widget_faint));
                if (hasPrev) views.setOnClickPendingIntent(R.id.widget_prev, broadcast(context, ACTION_PREV, widgetId));
                if (hasNext) views.setOnClickPendingIntent(R.id.widget_next, broadcast(context, ACTION_NEXT, widgetId));
            }
            return views;
        } catch (Exception e) {
            showMessage(views, "点刷新获取今天和明天");
            return views;
        }
    }

    private static RemoteViews row(Context context, int widgetId, Entry entry, int index) {
        JSONObject item = entry.item;
        RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_agenda_row);
        String kind = item.optString("kind", "todo");
        String time = item.optString("time", "09:00");
        String title = item.optString("title", "无标题");
        boolean done = item.optBoolean("done", false);
        boolean today = "今天".equals(entry.day);
        boolean past = today && time.compareTo(LocalTime.now().format(HH_MM)) < 0;
        boolean dayGray = past && !done;

        row.setTextViewText(R.id.row_day, today ? "今" : "明");
        row.setInt(R.id.row_day, "setBackgroundResource",
                today && !dayGray ? R.drawable.widget_day_bg : R.drawable.widget_day_tomorrow_bg);
        row.setTextColor(R.id.row_day, context.getColor(dayGray ? R.color.widget_faint : today ? R.color.widget_deep : R.color.widget_mut));

        row.setTextViewText(R.id.row_time, time);
        row.setTextColor(R.id.row_time, context.getColor(done || past ? R.color.widget_faint : R.color.widget_green));
        row.setTextViewText(R.id.row_title, title);
        row.setTextColor(R.id.row_title, context.getColor(done ? R.color.widget_mut : past ? R.color.widget_faint : R.color.widget_ink));
        if (done) {
            row.setInt(R.id.row_title, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG | Paint.ANTI_ALIAS_FLAG);
        }

        if ("event".equals(kind)) {
            row.setViewVisibility(R.id.row_rel, View.GONE);
            row.setImageViewResource(R.id.row_icon, R.drawable.ic_widget_star);
            row.setInt(R.id.row_icon, "setColorFilter", context.getColor(past ? R.color.widget_faint : R.color.widget_amber));
        } else if ("remind".equals(kind)) {
            row.setImageViewResource(R.id.row_icon, R.drawable.ic_widget_bell);
            row.setInt(R.id.row_icon, "setColorFilter", context.getColor(past ? R.color.widget_faint : R.color.widget_amber));
            row.setTextViewText(R.id.row_rel, relativeDay(item.optInt("lead", 0)));
            row.setViewVisibility(R.id.row_rel, View.VISIBLE);
            row.setTextColor(R.id.row_rel, context.getColor(past ? R.color.widget_faint : R.color.widget_amber));
            row.setViewVisibility(R.id.row_tag, View.GONE);
        } else {
            row.setViewVisibility(R.id.row_rel, View.GONE);
            row.setImageViewResource(R.id.row_icon, done ? R.drawable.ic_widget_box_checked : R.drawable.ic_widget_box);
            row.setViewVisibility(R.id.row_tag, View.GONE);
        }

        Intent intent = new Intent(context, JotActivity.class);
        intent.putExtra("jot", "1");
        intent.putExtra("jotItem", String.valueOf(item.optLong("id", 0)));
        intent.setData(Uri.parse("jotwidget://open/" + widgetId + "/" + index));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(context, index, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        row.setOnClickPendingIntent(R.id.row_root, open);
        return row;
    }

    private static void collectReminderKeys(JSONArray items, Set<String> keys) {
        if (items == null) return;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || !"remind".equals(item.optString("kind", ""))) continue;
            keys.add(item.optLong("id", 0L) + "|" + item.optString("occurrence", ""));
        }
    }

    private static boolean shouldShowWidgetItem(JSONObject item, String date, Set<String> reminderKeys) {
        if (!"event".equals(item.optString("kind", ""))) return true;
        return !reminderKeys.contains(item.optLong("id", 0L) + "|" + date);
    }

    private static String relativeDay(int lead) {
        if (lead <= 0) return "今天";
        if (lead == 1) return "明天";
        return lead + "天后";
    }

    private static int availableBodyHeight(Context context, int widgetId) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        android.os.Bundle options = manager.getAppWidgetOptions(widgetId);
        boolean landscape = context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int height = options.getInt(landscape
                ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (height <= 0) height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        if (height <= 0) height = 180;
        return Math.max(ITEM_HEIGHT_DP, height - FIXED_CHROME_DP);
    }

    private static void showMessage(RemoteViews views, String message) {
        views.removeAllViews(R.id.widget_rows);
        views.setViewVisibility(R.id.widget_rows, View.GONE);
        views.setViewVisibility(R.id.widget_empty, View.VISIBLE);
        views.setTextViewText(R.id.widget_empty, message);
        views.setViewVisibility(R.id.widget_pager_group, View.GONE);
    }

    private static PendingIntent broadcast(Context context, String action, int widgetId) {
        Intent intent = new Intent(context, AgendaWidgetProvider.class).setAction(action);
        intent.putExtra(EXTRA_WIDGET_ID, widgetId);
        intent.setData(Uri.parse("jotwidget://action/" + widgetId + "/" + action));
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 空白区域吃掉点击，避免桌面把整个小组件当成打开 App 的入口。 */
    private static PendingIntent noop(Context context) {
        Intent intent = new Intent(context, AgendaWidgetProvider.class).setAction(ACTION_NOOP);
        intent.setData(Uri.parse("jotwidget://noop"));
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

}
