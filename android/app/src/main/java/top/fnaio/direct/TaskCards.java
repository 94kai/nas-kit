package top.fnaio.direct;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

/**
 * 让每个桌面入口在最近任务里是一张独立的卡片：给任务打上自己的标题和图标。
 * 卡片头只是观感，取图标或写描述在个别机型上可能失败，任何异常都不该拦住启动。
 */
final class TaskCards {
    /** 卡片头部配色：和 App 的浅色背景一致，避免卡片顶部出现深色条。 */
    private static final int CARD_COLOR = 0xFFF1F5F4;

    private TaskCards() {}

    static void apply(Activity activity) {
        try {
            ActivityInfo info = activity.getPackageManager().getActivityInfo(activity.getComponentName(), 0);
            int icon = info != null && info.icon != 0 ? info.icon : activity.getApplicationInfo().icon;
            CharSequence label = activity.getTitle();
            if (label == null || label.length() == 0) {
                label = info != null
                    ? info.loadLabel(activity.getPackageManager())
                    : activity.getApplicationInfo().loadLabel(activity.getPackageManager());
            }
            activity.setTaskDescription(new ActivityManager.TaskDescription(
                label.toString(), bitmap(activity, icon), CARD_COLOR));
        } catch (Throwable ignored) {
        }
    }

    /** 卡片图标要位图；直接把 adaptive icon 塞进去，部分机型会显示成白块。 */
    private static Bitmap bitmap(Activity activity, int resId) {
        Drawable drawable = activity.getDrawable(resId);
        int size = Math.round(72 * activity.getResources().getDisplayMetrics().density);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(canvas);
        return out;
    }
}
