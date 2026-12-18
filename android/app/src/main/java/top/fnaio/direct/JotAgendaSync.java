package top.fnaio.direct;

import android.content.Context;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

/** 统一入队一次 Jot 日程同步，避免小组件、页面和 App 各自发网络请求。 */
final class JotAgendaSync {
    static final String UNIQUE_WORK = "jot-agenda-sync";
    /** 自动来源的最小间隔；手动刷新和页面「立即同步」不受限制。 */
    private static final long MIN_INTERVAL_MS = 2 * 60_000L;

    private JotAgendaSync() {}

    static void enqueue(Context context, String trigger) {
        String source = trigger == null ? "sync" : trigger;
        if (!"manual".equals(source)
                && System.currentTimeMillis() - JotSyncStore.lastAttempt(context) < MIN_INTERVAL_MS) {
            return;
        }
        Data input = new Data.Builder().putString("trigger", source).build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(JotAgendaSyncWorker.class)
                .setInputData(input)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.KEEP, request);
    }
}
