package top.fnaio.direct;

import android.webkit.CookieManager;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 把 App 的前后台状态上报给当前导航对应的 DSH，供「任务完成微信提醒」判断：
 * 只有在前台时发起的任务、且结束时不在了，DSH 才会推微信。
 *
 * 只在 onResume / onPause / 切导航时各发一次，不轮询；失败不重试，下一次切换会重新上报。
 * 地址取入口的服务根地址（AIO 服务地址要带上 /app/aio/s/xxx/ 前缀，DSH 才能收到）。
 */
final class Presence {
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "presence-report");
        thread.setDaemon(true);
        return thread;
    });

    private Presence() {}

    /** 入口地址对应的服务根地址：去掉查询串与文件名，保留到最后一个斜杠。 */
    static String baseUrl(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            String authority = uri.getRawAuthority();
            if (scheme == null || authority == null) return null;
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return null;
            if (uri.getRawUserInfo() != null) return null;
            // 入口地址就是服务根（可能挂在 /dsh 这类子路径下），所以整段路径都算根，
            // 不能把最后一段当文件名剥掉，否则 /dsh/api/... 会变成 /api/...。
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (path.isEmpty() || !path.endsWith("/")) path = path + "/";
            return scheme.toLowerCase(Locale.ROOT) + "://" + authority + path;
        } catch (Exception e) {
            return null;
        }
    }

    /** 在主线程调用：先取当前服务根地址的登录 Cookie，再交给后台线程发送。 */
    static void report(String base, boolean foreground) {
        if (base == null || base.isEmpty()) return;
        String cookie = CookieManager.getInstance().getCookie(base);
        QUEUE.execute(() -> post(base, cookie, foreground));
    }

    private static void post(String base, String cookie, boolean foreground) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(base + "api/done-notify/presence");
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("X-Done-Notify", "1");
            if (cookie != null && !cookie.isEmpty()) connection.setRequestProperty("Cookie", cookie);
            byte[] body = ("{\"state\":\"" + (foreground ? "foreground" : "background") + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            connection.getResponseCode();
        } catch (Exception ignored) {
            // 上报失败不重试：下一次前后台切换或切导航会再报一次。
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
