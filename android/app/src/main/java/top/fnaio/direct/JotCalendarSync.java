package top.fnaio.direct;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 把 Jot 的日程/提前提醒/待办同步成系统日历事件，并写入 vivo 的闹钟提醒扩展字段。 */
final class JotCalendarSync {
    private static final String PREFS = "jot_calendar";
    private static final String KEY_EVENTS = "events";
    private static final String KEY_SELECTED_ID = "selected_calendar_id";
    private static final String KEY_CALENDAR_NAME = "calendar_name";
    private static final String KEY_CALENDAR_ACCOUNT = "calendar_account";

    private JotCalendarSync() {}

    static final class SyncResult {
        final int added;
        final int updated;
        final int removed;
        final int count;

        SyncResult(int added, int updated, int removed, int count) {
            this.added = added;
            this.updated = updated;
            this.removed = removed;
            this.count = count;
        }
    }

    private static final class CalendarInfo {
        long id;
        String name;
        String accountName;
        String accountType;
    }

    static boolean hasPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                && context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    static int count(Context context) {
        return mapping(context).length();
    }

    static String targetName(Context context) {
        return prefs(context).getString(KEY_CALENDAR_NAME, "");
    }

    static SyncResult sync(Context context, JSONArray desired) throws Exception {
        if (!hasPermission(context)) throw new SecurityException("未授予日历权限");
        CalendarInfo calendar = findCalendar(context);
        ContentResolver resolver = context.getContentResolver();
        JSONArray old = mapping(context);
        Map<String, JSONObject> oldByKey = new LinkedHashMap<>();
        for (int i = 0; i < old.length(); i++) {
            JSONObject entry = old.optJSONObject(i);
            if (entry != null) oldByKey.put(entry.optString("key"), entry);
        }
        Map<String, JSONObject> newByKey = new LinkedHashMap<>();
        for (int i = 0; i < desired.length(); i++) {
            JSONObject entry = desired.optJSONObject(i);
            if (entry != null) newByKey.put(entry.optString("key"), entry);
        }

        int added = 0, updated = 0, removed = 0;
        List<JSONObject> result = new ArrayList<>();
        for (JSONObject oldEntry : oldByKey.values()) {
            String key = oldEntry.optString("key");
            if (newByKey.containsKey(key)) continue;
            deleteEvent(resolver, oldEntry.optLong("eventId", 0L));
            removed++;
        }
        for (JSONObject next : newByKey.values()) {
            String key = next.optString("key");
            JSONObject previous = oldByKey.get(key);
            boolean exists = previous != null && eventExists(resolver, previous.optLong("eventId", 0L));
            if (previous != null && exists && sameEntry(previous, next)) {
                result.add(previous);
                continue;
            }
            if (previous != null && exists) deleteEvent(resolver, previous.optLong("eventId", 0L));
            long eventId = insertEvent(context, calendar, next);
            JSONObject saved = new JSONObject(next.toString());
            saved.put("eventId", eventId);
            saved.put("calendarId", calendar.id);
            result.add(saved);
            if (previous == null) added++;
            else updated++;
        }
        JSONArray savedArray = new JSONArray();
        for (JSONObject entry : result) savedArray.put(entry);
        prefs(context).edit()
                .putString(KEY_EVENTS, savedArray.toString())
                .putLong(KEY_SELECTED_ID, calendar.id)
                .putString(KEY_CALENDAR_NAME, calendar.name)
                .putString(KEY_CALENDAR_ACCOUNT, (calendar.accountName == null ? "" : calendar.accountName)
                        + " / " + (calendar.accountType == null ? "" : calendar.accountType))
                .apply();
        return new SyncResult(added, updated, removed, savedArray.length());
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static JSONArray mapping(Context context) {
        String raw = prefs(context).getString(KEY_EVENTS, null);
        if (raw == null) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static CalendarInfo findCalendar(Context context) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        String[] projection = {
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.ACCOUNT_TYPE,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                CalendarContract.Calendars.VISIBLE,
                CalendarContract.Calendars.ALLOWED_REMINDERS
        };
        long preferredId = prefs(context).getLong(KEY_SELECTED_ID, -1L);
        CalendarInfo best = null;
        int bestScore = -1;
        Cursor cursor = null;
        try {
            cursor = resolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null);
            if (cursor == null) throw new IllegalStateException("查询系统日历失败");
            while (cursor.moveToNext()) {
                int access = cursor.getInt(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL));
                if (access < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue;
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID));
                boolean visible = cursor.getInt(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)) == 1;
                String name = cursor.getString(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME));
                String type = cursor.getString(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE));
                String accountName = cursor.getString(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME));
                String allowed = cursor.getString(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ALLOWED_REMINDERS));
                boolean allowsAlert = allowed == null || allowed.contains("1");
                boolean local = CalendarContract.ACCOUNT_TYPE_LOCAL.equals(type)
                        || (type != null && type.toLowerCase(Locale.ROOT).contains("local"));
                boolean vivo = (type != null && type.toLowerCase(Locale.ROOT).contains("vivo"))
                        || (accountName != null && accountName.toLowerCase(Locale.ROOT).contains("vivo"));
                int score = (allowsAlert ? 200 : 0) + (local ? 100 : 0) + (vivo ? 20 : 0) + (visible ? 10 : 0);
                if (id == preferredId) {
                    best = info(id, name, accountName, type);
                    bestScore = Integer.MAX_VALUE;
                } else if (bestScore == Integer.MAX_VALUE) {
                    continue;
                } else if (best == null || score > bestScore) {
                    best = info(id, name, accountName, type);
                    bestScore = score;
                }
            }
        } finally {
            if (cursor != null) cursor.close();
        }
        if (best == null) throw new IllegalStateException("没有可写的系统日历");
        return best;
    }

    private static CalendarInfo info(long id, String name, String accountName, String accountType) {
        CalendarInfo calendar = new CalendarInfo();
        calendar.id = id;
        calendar.name = name == null ? "系统日历" : name;
        calendar.accountName = accountName == null ? "" : accountName;
        calendar.accountType = accountType == null ? "" : accountType;
        return calendar;
    }

    private static void deleteEvent(ContentResolver resolver, long eventId) {
        if (eventId <= 0) return;
        try {
            resolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), null, null);
        } catch (Exception ignored) {
        }
    }

    private static boolean eventExists(ContentResolver resolver, long eventId) {
        if (eventId <= 0) return false;
        Cursor cursor = null;
        try {
            cursor = resolver.query(CalendarContract.Events.CONTENT_URI,
                    new String[]{CalendarContract.Events._ID},
                    CalendarContract.Events._ID + "=?", new String[]{String.valueOf(eventId)}, null);
            return cursor != null && cursor.moveToFirst();
        } catch (Exception e) {
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    private static long insertEvent(Context context, CalendarInfo calendar, JSONObject entry) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        long startAt = startAt(entry);
        long endAt = startAt + 30 * 60_000L;
        ContentValues values = new ContentValues();
        values.put(CalendarContract.Events.CALENDAR_ID, calendar.id);
        values.put(CalendarContract.Events.TITLE, entry.optString("title", "Jot 日程"));
        values.put(CalendarContract.Events.DESCRIPTION, entry.optString("description", "来自 Jot"));
        values.put(CalendarContract.Events.DTSTART, startAt);
        values.put(CalendarContract.Events.DTEND, endAt);
        values.put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().getId());
        Uri eventUri = resolver.insert(CalendarContract.Events.CONTENT_URI, values);
        if (eventUri == null) throw new IllegalStateException("写入系统日历失败");
        long eventId = ContentUris.parseId(eventUri);
        try {
            JSONArray reminders = entry.optJSONArray("reminders");
            if (reminders == null || reminders.length() == 0) reminders = new JSONArray().put(0);
            for (int i = 0; i < reminders.length(); i++) {
                ContentValues reminder = new ContentValues();
                reminder.put(CalendarContract.Reminders.EVENT_ID, eventId);
                reminder.put(CalendarContract.Reminders.MINUTES, reminders.optInt(i, 0));
                reminder.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
                if (resolver.insert(CalendarContract.Reminders.CONTENT_URI, reminder) == null) {
                    throw new IllegalStateException("写入日历提醒失败");
                }
            }
            ContentValues extended = new ContentValues();
            extended.put(CalendarContract.ExtendedProperties.EVENT_ID, eventId);
            extended.put(CalendarContract.ExtendedProperties.NAME, "reminder_alert_type");
            extended.put(CalendarContract.ExtendedProperties.VALUE, "1");
            Uri extendedUri = CalendarContract.ExtendedProperties.CONTENT_URI.buildUpon()
                    .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                    .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, calendar.accountName)
                    .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, calendar.accountType)
                    .build();
            if (resolver.insert(extendedUri, extended) == null) {
                throw new IllegalStateException("写入闹钟提醒方式失败");
            }
            return eventId;
        } catch (Exception e) {
            deleteEvent(resolver, eventId);
            if (e instanceof SecurityException) throw e;
            if (e instanceof IllegalStateException) throw e;
            throw new IllegalStateException("写入日历提醒失败：" + e.getMessage());
        }
    }

    private static long startAt(JSONObject entry) {
        LocalDateTime local = LocalDateTime.of(LocalDate.parse(entry.optString("date")),
                LocalTime.parse(entry.optString("time")));
        return local.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static boolean sameEntry(JSONObject a, JSONObject b) {
        JSONArray oldReminders = a.optJSONArray("reminders");
        JSONArray newReminders = b.optJSONArray("reminders");
        return a.optString("key").equals(b.optString("key"))
                && a.optString("title").equals(b.optString("title"))
                && a.optString("date").equals(b.optString("date"))
                && a.optString("time").equals(b.optString("time"))
                && a.optString("description").equals(b.optString("description"))
                && oldReminders != null && newReminders != null
                && oldReminders.toString().equals(newReminders.toString());
    }
}
