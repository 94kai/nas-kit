package top.fnaio.direct;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 一个话题（飞书话题/会话）的轮询与状态。轮询不再挂在聊天 Activity 上，
 * 由 ChatManager 统一保活；Activity 只订阅当前话题并渲染。
 */
final class ChatControl {
    interface Listener { void onChatChanged(); }
    interface Callback { void done(String failure, boolean changed); }

    private final ChatManager manager;
    private final FeishuChat client;
    private final String workspaceId, topicId;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Runnable poll = () -> run("state", null, Collections.emptyList(), null, false);
    private final Runnable syncPoll = this::syncAttachments;

    private JSONObject model;
    private String error = "";
    private boolean busy, writing, synced, disposed, waiting;
    private String phase = "idle";
    private JSONObject question;

    ChatControl(ChatManager manager, FeishuChat client, String workspaceId, String topicId) {
        this.manager = manager;
        this.client = client;
        this.workspaceId = workspaceId;
        this.topicId = topicId;
        this.model = client.snapshot();
        derive();
    }

    String workspaceId() { return workspaceId; }
    String topicId() { return topicId; }
    FeishuChat client() { return client; }
    JSONObject model() { return model; }
    String error() { return error; }
    boolean busy() { return busy; }
    boolean writing() { return writing; }
    boolean synced() { return synced; }
    boolean waiting() { return waiting; }
    String rootId() { return client.rootId(); }

    void addListener(Listener listener) { if (!listeners.contains(listener)) listeners.add(listener); }
    void removeListener(Listener listener) { listeners.remove(listener); }
    private void emit() { for (Listener listener : listeners) listener.onChatChanged(); }

    void refreshNow(boolean manual) {
        run("state", null, Collections.emptyList(), null, manual);
    }

    void write(String action, JSONObject payload, List<byte[]> images, Callback callback) {
        run(action, payload, images, callback, true);
    }

    private void run(String action, JSONObject payload, List<byte[]> images, Callback callback, boolean manual) {
        if (busy || disposed) return;
        boolean write = payload != null;
        final String before = history();
        final JSONObject beforeTail = tail(model);
        final JSONObject beforeQuestion = question;
        busy = true;
        writing = write;
        if (write || manual) error = "";
        if (write && !waiting) {
            waiting = true;
            manager.waitingChanged(this, true);
        }
        emit();
        io.execute(() -> {
            String failure = "";
            try {
                client.run(action, payload, images);
            } catch (FeishuChat.Problem e) {
                failure = e.getMessage();
            } catch (javax.net.ssl.SSLException e) {
                failure = "飞书 HTTPS 证书校验失败。";
            } catch (Exception e) {
                failure = "未能完成飞书请求，请检查网络或稍后补收。";
            }
            final JSONObject response = client.snapshot();
            final String problem = failure;
            main.post(() -> {
                if (disposed) return;
                busy = false;
                writing = false;
                model = response;
                error = problem;
                if (!write) synced = problem.isEmpty();
                derive();
                manager.onTopicUpdated(this);
                schedule();
                if (!manager.isVisible(workspaceId, topicId) && problem.isEmpty())
                    detect(response, beforeTail, beforeQuestion);
                emit();
                if (callback != null) callback.done(problem, !before.equals(history()));
            });
        });
    }

    private void derive() {
        phase = model == null ? "idle" : model.optString("phase", "idle");
        question = model == null ? null : model.optJSONObject("question");
    }

    private void schedule() {
        if (disposed) return;
        main.removeCallbacks(poll);
        main.removeCallbacks(syncPoll);
        boolean visible = manager.isVisible(workspaceId, topicId);
        boolean connecting = error.isEmpty() && !synced;
        boolean active = !"idle".equals(phase) && !"send_uncertain".equals(phase);
        boolean keep = writing || "running".equals(phase) || "answer_uncertain".equals(phase);
        if (!busy && (connecting || (visible ? active : keep))) main.postDelayed(poll, visible ? 3500 : 6000);
        if (visible && synced && !busy && !active && !keep) main.postDelayed(syncPoll, 15000);
        if (keep != waiting) {
            waiting = keep;
            manager.waitingChanged(this, keep);
        }
    }

    /** 停留在已完成的话题里时，安静地补收飞书侧新出现的图片/文件，不阻塞输入。 */
    private void syncAttachments() {
        if (busy || disposed || !synced) return;
        io.execute(() -> {
            try { client.syncAttachments(); } catch (Exception ignored) {}
            final JSONObject response = client.snapshot();
            main.post(() -> {
                if (disposed) return;
                model = response;
                derive();
                emit();
                schedule();
            });
        });
    }

    void onVisibilityChanged() {
        if (manager.isVisible(workspaceId, topicId)) manager.cancelAlert(this);
        schedule();
    }

    /** 进程重启后恢复一个还有进行中任务的话题。 */
    void resume() {
        schedule();
    }

    private String history() {
        JSONArray list = model == null ? null : model.optJSONArray("history");
        return list == null ? "[]" : list.toString();
    }
    private static JSONObject tail(JSONObject snapshot) {
        JSONArray list = snapshot == null ? null : snapshot.optJSONArray("history");
        return list == null || list.length() == 0 ? null : list.optJSONObject(list.length() - 1);
    }

    private void detect(JSONObject response, JSONObject beforeTail, JSONObject beforeQuestion) {
        JSONObject arrived = response.optJSONObject("question");
        if (arrived != null && (beforeQuestion == null
            || !arrived.optString("revision").equals(beforeQuestion.optString("revision")))) {
            notifyQuestion(arrived);
            return;
        }
        JSONObject last = tail(response);
        if (last != null && "assistant".equals(last.optString("role"))
            && (beforeTail == null || !last.toString().equals(beforeTail.toString())))
            notifyReply(last.optString("text"));
    }

    private void notifyReply(String text) {
        String body = plain(text);
        if (body.isEmpty()) body = "打开聊天查看";
        String title;
        int icon;
        if (text.startsWith("DSH 已失败")) {
            title = "❌ DSH 任务失败"; icon = R.drawable.ic_notify_fail;
        } else if (text.startsWith("DSH 已取消") || text.startsWith("DSH 已停止")) {
            title = "⏸ DSH 任务已结束"; icon = R.drawable.ic_notify_ended;
        } else {
            title = "✅ DSH 已完成"; icon = R.drawable.ic_notify_done;
        }
        manager.notifyResult(this, title, body, icon);
    }
    private void notifyQuestion(JSONObject value) {
        String heading = value.optString("heading", ""), detail = value.optString("question", "");
        String text = heading.isEmpty() ? detail : (detail.isEmpty() || detail.equals(heading) ? heading : heading + "\n" + detail);
        manager.notifyResult(this, "⏸ DSH 等你回答", plain(text), R.drawable.ic_notify_question);
    }

    void dispose() {
        disposed = true;
        if (waiting) { waiting = false; manager.waitingChanged(this, false); }
        main.removeCallbacksAndMessages(null);
        io.shutdownNow();
        listeners.clear();
    }

    /** 通知栏只显示纯文本，去掉 Markdown 标记。 */
    private static String plain(String value) {
        return String.valueOf(value == null ? "" : value)
            .replaceAll("```[\\s\\S]*?```", " ")
            .replaceAll("~~~[\\s\\S]*?~~~", " ")
            .replaceAll("`([^`]*)`", "$1")
            .replaceAll("!\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
            .replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
            .replaceAll("(?m)^#{1,6}\\s+", "")
            .replaceAll("(?m)^>\\s?", "")
            .replaceAll("(?m)^\\s*[-*+]\\s+", "")
            .replaceAll("(?m)^\\s*\\d+\\.\\s+", "")
            .replaceAll("\\|", " · ")
            .replaceAll("[*_~]{1,3}", "")
            .replaceAll("<[^>]+>", " ")
            .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
            .replaceAll("\\n{2,}", "\n")
            .trim();
    }
}
