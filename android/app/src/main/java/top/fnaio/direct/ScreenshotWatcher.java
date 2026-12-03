package top.fnaio.direct;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 系统截图监听：只看 MediaStore 里 Screenshots 目录、最近 20 秒内的图片。
 * 进入 DSH 页面时查一次（latest），停留在页面时用 ContentObserver 监听新增；
 * 两条路径都交给同一个回调，由调用方按图片 id 去重。查询在后台线程，回调在主线程。
 * 只读元数据和缩略图，不复制图片、不写日志。
 */
final class ScreenshotWatcher {
    /** 进入页面时往回看的时长。 */
    static final long RECENT_MS = 20_000;
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "screenshot-watch");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** 一张候选截图：MediaStore id、入库时间、内容 Uri、MIME。 */
    static final class Shot {
        final long id;
        final long takenAt;
        final Uri uri;
        final String mime;
        Shot(long id, long takenAt, Uri uri, String mime) { this.id = id; this.takenAt = takenAt; this.uri = uri; this.mime = mime; }
    }

    interface Callback { void onScreenshot(Shot shot); }

    private final ContentResolver resolver;
    private final Callback callback;
    private final Runnable settle;
    private ContentObserver observer;

    ScreenshotWatcher(Context context, Callback callback) {
        this.resolver = context.getContentResolver();
        this.callback = callback;
        // 相册写入截图后可能先建行再补字段：短暂去抖后查一次，没查到 1.3 秒再补查一次。
        Runnable probe = () -> QUEUE.execute(() -> { Shot shot = latest(resolver); if (shot != null) MAIN.post(() -> callback.onScreenshot(shot)); });
        settle = () -> { MAIN.removeCallbacks(probe); MAIN.postDelayed(probe, 500); MAIN.postDelayed(probe, 1300); };
    }

    /** 开始监听新截图；返回停止监听的 Runnable。 */
    Runnable start() {
        stop();
        observer = new ContentObserver(MAIN) {
            @Override public void onChange(boolean selfChange) { settle.run(); }
        };
        try { resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer); }
        catch (Exception e) { observer = null; }
        return this::stop;
    }

    void stop() {
        if (observer == null) return;
        try { resolver.unregisterContentObserver(observer); } catch (Exception ignored) {}
        observer = null;
    }

    /** 后台查询最近 20 秒内的最新截图，结果回到主线程；没有则回调 null。 */
    static void latest(ContentResolver resolver, java.util.function.Consumer<Shot> done) {
        QUEUE.execute(() -> { Shot shot = latest(resolver); MAIN.post(() -> done.accept(shot)); });
    }

    private static Shot latest(ContentResolver resolver) {
        String column = Build.VERSION.SDK_INT >= 29 ? MediaStore.Images.Media.RELATIVE_PATH : MediaStore.Images.Media.DATA;
        String[] projection = { MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.MIME_TYPE };
        String selection = MediaStore.Images.Media.DATE_ADDED + " >= ? AND " + column + " LIKE ?";
        String[] args = { String.valueOf((System.currentTimeMillis() - RECENT_MS) / 1000), "%Screenshots%" };
        try (Cursor cursor = resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, selection, args, MediaStore.Images.Media.DATE_ADDED + " DESC")) {
            if (cursor == null || !cursor.moveToFirst()) return null;
            String mime = cursor.getString(2);
            if (!"image/png".equals(mime) && !"image/jpeg".equals(mime) && !"image/webp".equals(mime)) return null;
            long id = cursor.getLong(0);
            return new Shot(id, cursor.getLong(1) * 1000, Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, String.valueOf(id)), mime);
        } catch (Exception e) { return null; }
    }

    /** 后台加载缩略图（约 120×168 px），结果回到主线程；失败回调 null。 */
    static void thumbnail(ContentResolver resolver, Shot shot, java.util.function.Consumer<Bitmap> done) {
        QUEUE.execute(() -> { Bitmap bitmap = thumbnail(resolver, shot.uri); MAIN.post(() -> done.accept(bitmap)); });
    }

    private static Bitmap thumbnail(ContentResolver resolver, Uri uri) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return resolver.loadThumbnail(uri, new android.util.Size(120, 168), null);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = resolver.openInputStream(uri)) { BitmapFactory.decodeStream(in, null, bounds); }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = Math.max(1, Math.min(bounds.outWidth, bounds.outHeight) / 120);
            try (InputStream in = resolver.openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, options); }
        } catch (Exception e) { return null; }
    }
}
