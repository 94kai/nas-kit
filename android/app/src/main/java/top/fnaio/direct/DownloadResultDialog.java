package top.fnaio.direct;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Button;

/** 下载完成后的一次性提示：普通文件可分享；APK 同样可分享，另加「安装」。 */
public final class DownloadResultDialog {
    private DownloadResultDialog() {}
    static void show(Activity activity, String name, boolean apk, String location, Runnable share, Runnable install) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        String message = name + "\n\n已保存到「" + location + "」，可在系统文件管理器中查看和分享。"
                + (apk ? "\n\n点「安装」打开系统安装界面，安装仍需系统确认。" : "");
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(apk ? "APK 已下载" : "下载完成")
                .setMessage(message);
        if (apk) builder.setNegativeButton("忽略", null).setNeutralButton("分享", null)
                .setPositiveButton("安装", (d, w) -> run(install));
        else builder.setNegativeButton("关闭", null).setPositiveButton("分享", null);
        AlertDialog dialog = builder.create();
        dialog.show();
        // 分享只是拉起系统分享面板，回来后提示框继续留着，方便再安装或关闭。
        Button shareButton = dialog.getButton(apk ? AlertDialog.BUTTON_NEUTRAL : AlertDialog.BUTTON_POSITIVE);
        if (shareButton != null) shareButton.setOnClickListener(v -> run(share));
    }
    private static void run(Runnable action) { if (action != null) action.run(); }
}
