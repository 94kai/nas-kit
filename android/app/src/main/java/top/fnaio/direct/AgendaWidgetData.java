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
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Jot 桌面小组件的数据：读取 Jot 入口当前地址和 WebView 登录 Cookie，
 * 请求服务端 /api/agenda，并把最后一次成功结果缓存在本机。
 */
final class AgendaWidgetData {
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

    static String base(Context context) {
        return jotBase(context);
    }

    /** CookieManager 的读取放回主线程，Worker 里可以安全调用。 */
    static String cookie(Context context, String base) throws Exception {
        AtomicReference<String> value = new AtomicReference<>();
        if (Looper.myLooper() == Looper.getMainLooper()) {
            value.set(CookieManager.getInstance().getCookie(base + "/"));
            return value.get();
        }
        CountDownLatch latch = new CountDownLatch(1);
        MAIN.post(() -> {
            value.set(CookieManager.getInstance().getCookie(base + "/"));
            latch.countDown();
        });
        if (!latch.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("读取 Cookie 超时");
        return value.get();
    }

    static String get(String address, String cookie) throws Exception {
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
