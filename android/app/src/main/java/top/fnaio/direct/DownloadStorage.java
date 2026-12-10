package top.fnaio.direct;

import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.IOException;

/**
 * 自动写入公共「下载/DSH」目录：Android 10+ 走 MediaStore，不需要用户选位置，
 * 不申请广泛存储权限，文件在系统文件管理器里可见、可分享。
 */
public final class DownloadStorage {
    static final class Target {
        final Uri uri;
        final String name;
        Target(Uri uri, String name) { this.uri = uri; this.name = name; }
    }
    private DownloadStorage() {}
    static boolean available() { return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q; }
    static String label() { return "下载/DSH"; }
    @TargetApi(Build.VERSION_CODES.Q)
    static Target create(ContentResolver resolver, String name, String mime) throws IOException {
        String unique = uniqueName(resolver, DownloadPolicy.safeName(name));
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, unique);
        values.put(MediaStore.MediaColumns.MIME_TYPE, DownloadPolicy.mime(mime));
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath());
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("无法创建下载文件");
        return new Target(uri, unique);
    }
    /** 下载写完后才让其他应用看到，避免半成品出现在文件管理器里。 */
    @TargetApi(Build.VERSION_CODES.Q)
    static void publish(ContentResolver resolver, Uri uri) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, values, null, null);
    }
    static void discard(ContentResolver resolver, Uri uri) {
        try { resolver.delete(uri, null, null); } catch (Exception ignored) {}
    }
    @TargetApi(Build.VERSION_CODES.Q)
    private static String relativePath() { return Environment.DIRECTORY_DOWNLOADS + "/DSH/"; }
    /** 同名时追加「 (1)」，不覆盖已有文件。 */
    @TargetApi(Build.VERSION_CODES.Q)
    private static String uniqueName(ContentResolver resolver, String name) {
        String base = name, extension = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0 && name.length() - dot <= 16) { base = name.substring(0, dot); extension = name.substring(dot); }
        String path = relativePath();
        for (int index = 1; index <= 99; index++) {
            String candidate = index == 1 ? name : base + " (" + index + ")" + extension;
            try (Cursor cursor = resolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[] {MediaStore.MediaColumns.DISPLAY_NAME},
                    MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                    new String[] {path, candidate}, null)) {
                if (cursor == null || !cursor.moveToFirst()) return candidate;
            } catch (Exception e) { return candidate; }
        }
        return base + " (" + System.currentTimeMillis() + ")" + extension;
    }
}
