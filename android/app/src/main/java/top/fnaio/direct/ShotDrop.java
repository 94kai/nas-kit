package top.fnaio.direct;

import android.content.ContentResolver;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * 把一张截图发给当前 DSH 页面对应的服务（POST /api/shotdrop），由网页端放进输入框附件区。
 * 读取、编码、上传都在后台线程；只在用户点「添加到附件」时发送一次，失败由界面决定是否重试。
 * 日志不记录地址、Cookie 或正文。
 */
final class ShotDrop {
    private static final int MAX_BYTES = 15 * 1024 * 1024;
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "shotdrop-send");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    interface Callback { void onResult(boolean ok); }

    private ShotDrop() {}

    /** 在主线程调用：base 为服务根地址（以 / 结尾），cookie 为该地址现有的登录 Cookie。 */
    static void send(ContentResolver resolver, String base, String cookie, ScreenshotWatcher.Shot shot, Callback callback) {
        if (base == null || base.isEmpty()) { callback.onResult(false); return; }
        QUEUE.execute(() -> {
            boolean ok;
            try {
                ok = post(base, cookie, new JSONObject()
                        .put("mediaType", shot.mime)
                        .put("data", Base64.encodeToString(read(resolver, shot), Base64.NO_WRAP))
                        .put("name", name(shot))
                        .put("takenAt", shot.takenAt));
            } catch (Exception e) { ok = false; }
            boolean result = ok;
            MAIN.post(() -> callback.onResult(result));
        });
    }

    private static byte[] read(ContentResolver resolver, ScreenshotWatcher.Shot shot) throws IOException {
        try (InputStream in = resolver.openInputStream(shot.uri); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("unreadable");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) {
                out.write(buffer, 0, count);
                if (out.size() > MAX_BYTES) throw new IOException("too large");
            }
            return out.toByteArray();
        }
    }

    private static boolean post(String base, String cookie, JSONObject body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(base + "api/shotdrop").openConnection();
        try {
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("X-Shotdrop", "1");
            if (cookie != null && !cookie.isEmpty()) connection.setRequestProperty("Cookie", cookie);
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(payload); }
            return connection.getResponseCode() == 200;
        } finally { connection.disconnect(); }
    }

    private static String name(ScreenshotWatcher.Shot shot) {
        String time = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date(shot.takenAt));
        return "screenshot-" + time + ("image/jpeg".equals(shot.mime) ? ".jpg" : ".png");
    }
}
