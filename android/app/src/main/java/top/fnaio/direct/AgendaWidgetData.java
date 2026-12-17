package top.fnaio.direct;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Jot 桌面小组件的数据：读取 Jot 入口当前地址和 WebView 登录 Cookie，
 * 请求服务端 /api/agenda，并把最后一次成功结果缓存在本机。
 */
final class AgendaWidgetData {
    interface Callback { void onDone(boolean ok); }

    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "jot-agenda-widget");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String WIDGET_PREFS = "jot_widget";
    private static final String ENTRY_PREFS = "jot_entry";
    private static final String KEY_AGENDA = "agenda";

    private AgendaWidgetData() {}

    static String agenda(Context context) {
        return context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).getString(KEY_AGENDA, null);
    }

    static int page(Context context, int widgetId) {
        return context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).getInt("page_" + widgetId, 0);
    }

    static void setPage(Context context, int widgetId, int page) {
        context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
                .edit().putInt("page_" + widgetId, Math.max(0, page)).apply();
    }

    static void changePage(Context context, int widgetId, int delta) {
        setPage(context, widgetId, page(context, widgetId) + delta);
    }

    /** 在主线程调用：先取当前 Jot 地址和 WebView 登录 Cookie，再在后台请求。 */
    static void refresh(Context context, Callback callback) {
        String base = jotBase(context);
        if (base == null) {
            callback.onDone(false);
            return;
        }
        String cookie = CookieManager.getInstance().getCookie(base + "/");
        String date = LocalDate.now().toString();
        QUEUE.execute(() -> {
            boolean ok = false;
            try {
                if (cookie == null || cookie.isEmpty()) throw new IllegalStateException("no-cookie");
                String body = get(base + "/api/agenda?date=" + date, cookie);
                context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_AGENDA, body).apply();
                ok = true;
            } catch (Exception ignored) {
            }
            final boolean result = ok;
            MAIN.post(() -> callback.onDone(result));
        });
    }

    private static String get(String address, String cookie) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cookie", cookie);
            int status = connection.getResponseCode();
            if (status != 200) throw new IllegalStateException("HTTP " + status);
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String jotBase(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(ENTRY_PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString("items", null);
        try {
            String url;
            if (stored == null) {
                url = prefs.getString("url", "");
            } else {
                JSONArray items = new JSONArray(stored);
                int active = prefs.getInt("active", 0);
                if (active < 0 || active >= items.length()) return null;
                JSONObject item = items.optJSONObject(active);
                if (item == null) return null;
                url = item.optString("url", "");
            }
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            String authority = uri.getEncodedAuthority();
            if (scheme == null || authority == null || uri.getUserInfo() != null) return null;
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return null;
            return scheme.toLowerCase(Locale.ROOT) + "://" + authority;
        } catch (Exception e) {
            return null;
        }
    }
}
