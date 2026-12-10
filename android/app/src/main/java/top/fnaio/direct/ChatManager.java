package top.fnaio.direct;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 多工作区、多话题的入口：配置、话题列表、控制实例、前台服务与通知。 */
final class ChatManager {
    private static ChatManager instance;

    static ChatManager open(Context context) throws Exception {
        if (instance != null) return instance;
        ChatStore.Data data = ChatStore.load(context);
        if (data == null) return null;
        instance = new ChatManager(context.getApplicationContext(), data);
        return instance;
    }
    static ChatManager peek() { return instance; }
    static void close() {
        if (instance == null) return;
        instance.dispose();
        instance = null;
    }

    private static final String RESULT_CHANNEL = "chat-result";
    private static final long WAKE_TIMEOUT_MS = 20 * 60 * 1000L;

    private final Context context;
    private final ChatStore.Data data;
    private final Map<String, FeishuChat.Config> configs = new LinkedHashMap<>();
    private final Map<String, List<TopicStore.Topic>> topics = new LinkedHashMap<>();
    private final Map<String, TopicStore.Topic> drafts = new LinkedHashMap<>();
    private final Map<String, ChatControl> controls = new LinkedHashMap<>();
    private final Set<ChatControl> waiting = new LinkedHashSet<>();
    private final Map<String, String> selected = new LinkedHashMap<>();
    private String activeWorkspace;
    private boolean foreground, waitService, disposed, resumed;
    private PowerManager.WakeLock wake;

    private ChatManager(Context context, ChatStore.Data data) {
        this.context = context;
        this.data = data;
        ChatStore.Workspace active = data.activeWorkspace();
        this.activeWorkspace = active == null ? "" : active.id;
        for (ChatStore.Workspace workspace : data.workspaces) configs.put(workspace.id, workspace.config(data));
        ensureResultChannel();
    }

    ChatStore.Data data() { return data; }
    List<ChatStore.Workspace> workspaces() { return data.workspaces; }

    ChatStore.Workspace workspace(String id) {
        for (ChatStore.Workspace workspace : data.workspaces) if (workspace.id.equals(id)) return workspace;
        return null;
    }
    FeishuChat.Config config(String workspaceId) { return configs.get(workspaceId); }
    String workspaceLabel(String workspaceId) {
        ChatStore.Workspace workspace = workspace(workspaceId);
        return workspace == null ? "" : workspace.label;
    }

    String activeWorkspace() { return activeWorkspace; }
    void setActiveWorkspace(String workspaceId) {
        if (workspace(workspaceId) == null || workspaceId.equals(activeWorkspace)) return;
        activeWorkspace = workspaceId;
        persist();
        refreshVisibility();
    }

    List<TopicStore.Topic> topics(String workspaceId) {
        List<TopicStore.Topic> list = topics.get(workspaceId);
        if (list != null) return list;
        FeishuChat.Config config = config(workspaceId);
        list = config == null ? new ArrayList<>() : TopicStore.load(context, config.identity());
        if (config != null) {
            // 旧版本点「新会话」会立刻存一个空话题；这里把从没发过东西的清理掉。
            boolean changed = list.removeIf(topic -> topic.root.isEmpty()
                && ("新话题".equals(topic.title) || topic.title.isEmpty())
                && FeishuChat.isEmpty(context, config, topic.id));
            if (changed) TopicStore.save(context, config.identity(), list);
        }
        topics.put(workspaceId, list);
        return list;
    }

    TopicStore.Topic topic(String workspaceId, String topicId) {
        for (TopicStore.Topic topic : topics(workspaceId)) if (topic.id.equals(topicId)) return topic;
        TopicStore.Topic draft = drafts.get(workspaceId);
        return draft != null && draft.id.equals(topicId) ? draft : null;
    }
    String topicTitle(String workspaceId, String topicId) {
        TopicStore.Topic topic = topic(workspaceId, topicId);
        return topic == null || topic.title.isEmpty() ? "新话题" : topic.title;
    }

    String selectedTopic(String workspaceId) {
        String topicId = selected.get(workspaceId);
        if (topicId != null && topic(workspaceId, topicId) != null) return topicId;
        List<TopicStore.Topic> list = topics(workspaceId);
        topicId = list.isEmpty() ? null : list.get(0).id;
        if (topicId != null) selected.put(workspaceId, topicId);
        return topicId;
    }

    ChatControl control(String workspaceId, String topicId) {
        if (topicId == null) return null;
        String key = workspaceId + "\u0000" + topicId;
        ChatControl existing = controls.get(key);
        if (existing != null) return existing;
        FeishuChat.Config config = config(workspaceId);
        if (config == null) return null;
        try {
            ChatControl created = new ChatControl(this, new FeishuChat(context, config, topicId), workspaceId, topicId);
            controls.put(key, created);
            return created;
        } catch (Exception e) {
            return null;
        }
    }

    /** 新会话先只在内存里占一个话题，第一次真正发送时才写入列表。 */
    TopicStore.Topic draftTopic(String workspaceId) {
        TopicStore.Topic draft = drafts.get(workspaceId);
        if (draft != null) return draft;
        long now = System.currentTimeMillis();
        draft = new TopicStore.Topic(UUID.randomUUID().toString(), "新话题", "", now, now);
        drafts.put(workspaceId, draft);
        return draft;
    }
    boolean isDraft(String workspaceId, String topicId) {
        TopicStore.Topic draft = drafts.get(workspaceId);
        return topicId != null && draft != null && draft.id.equals(topicId);
    }
    void commitTopic(String workspaceId, String topicId, String title) {
        TopicStore.Topic draft = drafts.get(workspaceId);
        if (draft == null || !draft.id.equals(topicId)) return;
        String cleaned = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) cleaned = "新话题";
        if (cleaned.length() > 40) cleaned = cleaned.substring(0, 40) + "…";
        draft.title = cleaned;
        draft.updated = System.currentTimeMillis();
        drafts.remove(workspaceId);
        topics(workspaceId).add(0, draft);
        saveTopics(workspaceId);
    }

    void renameTopic(String workspaceId, String topicId, String title) {
        TopicStore.Topic topic = topic(workspaceId, topicId);
        if (topic == null) return;
        String cleaned = title == null ? "" : title.trim();
        topic.title = cleaned.isEmpty() ? "新话题" : cleaned;
        if (!isDraft(workspaceId, topicId)) saveTopics(workspaceId);
    }

    void select(String workspaceId, String topicId) {
        if (workspace(workspaceId) == null) return;
        if (!workspaceId.equals(activeWorkspace)) {
            activeWorkspace = workspaceId;
            persist();
        }
        if (topicId != null) selected.put(workspaceId, topicId);
        refreshVisibility();
    }

    boolean isVisible(String workspaceId, String topicId) {
        return foreground && workspaceId.equals(activeWorkspace) && topicId != null
            && topicId.equals(selectedTopic(workspaceId));
    }
    boolean isTopicWaiting(String workspaceId, String topicId) {
        for (ChatControl control : waiting)
            if (control.workspaceId().equals(workspaceId) && control.topicId().equals(topicId)) return true;
        return false;
    }
    String topicState(String workspaceId, String topicId) {
        if (isTopicWaiting(workspaceId, topicId)) return "运行中";
        ChatControl control = controls.get(workspaceId + "\u0000" + topicId);
        if (control != null) {
            JSONObject model = control.model();
            if (model != null && model.optJSONObject("question") != null) return "等回答";
        }
        return "";
    }

    void setForeground(boolean value) {
        foreground = value;
        if (value) {
            resumeActiveTopics();
            if (!waiting.isEmpty() && !waitService) waitService = ChatWaitService.start(context, waitText());
        }
        if (value) cancelSelectedAlert();
        refreshVisibility();
        updateWake();
    }

    /** App 重新打开时，把各工作区里还在跑的话题重新接上轮询。 */
    private void resumeActiveTopics() {
        if (resumed) return;
        resumed = true;
        for (ChatStore.Workspace workspace : data.workspaces) {
            FeishuChat.Config config = config(workspace.id);
            if (config == null) continue;
            for (TopicStore.Topic topic : topics(workspace.id)) {
                if (!FeishuChat.hasActive(context, config, topic.id)) continue;
                ChatControl control = control(workspace.id, topic.id);
                if (control != null) control.resume();
            }
        }
    }

    private void refreshVisibility() {
        for (ChatControl control : controls.values()) control.onVisibilityChanged();
        if (foreground) cancelSelectedAlert();
        pruneIdle();
    }

    /** 不显示也不在跑的话题不必一直占着一个轮询线程，切回去时按需重建。 */
    private void pruneIdle() {
        for (ChatControl control : new ArrayList<>(controls.values())) {
            if (control.waiting() || control.busy()) continue;
            if (control.workspaceId().equals(activeWorkspace)
                && control.topicId().equals(selectedTopic(activeWorkspace))) continue;
            controls.remove(control.workspaceId() + "\u0000" + control.topicId());
            control.dispose();
        }
    }

    private void cancelSelectedAlert() {
        ChatControl control = controls.get(activeWorkspace + "\u0000" + selectedTopic(activeWorkspace));
        if (control != null) cancelAlert(control);
    }

    /** 控制层每次轮询/写操作后回调，用来更新话题根消息、标题和最近活动时间。 */
    void onTopicUpdated(ChatControl control) {
        TopicStore.Topic topic = topic(control.workspaceId(), control.topicId());
        if (topic == null) return;
        String root = control.rootId();
        if (!root.isEmpty()) topic.root = root;
        if (topic.title.isEmpty() || "新话题".equals(topic.title)) {
            String title = firstUser(control.model());
            if (!title.isEmpty()) topic.title = title;
        }
        topic.updated = System.currentTimeMillis();
        if (!isDraft(control.workspaceId(), control.topicId())) saveTopics(control.workspaceId());
    }

    private static String firstUser(JSONObject model) {
        JSONArray history = model == null ? null : model.optJSONArray("history");
        for (int i = 0; history != null && i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item == null || !"user".equals(item.optString("role"))) continue;
            String text = item.optString("text", "").replaceAll("\\s+", " ").trim();
            if (text.isEmpty()) continue;
            return text.length() > 40 ? text.substring(0, 40) + "…" : text;
        }
        return "";
    }

    private void saveTopics(String workspaceId) {
        FeishuChat.Config config = config(workspaceId);
        if (config != null) TopicStore.save(context, config.identity(), topics(workspaceId));
    }

    void waitingChanged(ChatControl control, boolean waitingNow) {
        if (disposed) return;
        if (waitingNow) waiting.add(control);
        else waiting.remove(control);
        if (!waiting.isEmpty() && !waitService) {
            waitService = ChatWaitService.start(context, waitText());
        } else if (waiting.isEmpty() && waitService) {
            ChatWaitService.stop(context);
            waitService = false;
        } else if (waitService && !waiting.isEmpty()) {
            ChatWaitService.update(context, waitText());
        }
        updateWake();
    }

    private String waitText() {
        return waiting.size() == 1 ? "1 个任务进行中" : waiting.size() + " 个任务进行中";
    }

    @SuppressLint({"MissingPermission", "NotificationPermission"})
    void notifyResult(ChatControl control, String title, String text, int icon) {
        if (Build.VERSION.SDK_INT >= 33
            && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        String label = workspaceLabel(control.workspaceId());
        String topic = topicTitle(control.workspaceId(), control.topicId());
        String body = (label.isEmpty() ? "" : label + " · ")
            + ("新话题".equals(topic) ? "" : topic + " · ") + text;
        if (body.length() > 1500) body = body.substring(0, 1500) + "…";
        int color = icon == R.drawable.ic_notify_fail ? 0xFFB4433A
            : icon == R.drawable.ic_notify_question ? 0xFFB7791F
            : icon == R.drawable.ic_notify_ended ? 0xFF6B7A74 : 0xFF1A846A;
        PendingIntent open = PendingIntent.getActivity(context, notificationId(control), new Intent(context, RelayChatActivity.class)
                .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .putExtra("workspace", control.workspaceId()).putExtra("topic", control.topicId())
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(icon)
            .setLargeIcon(ChatWaitService.largeIcon(context,icon,color))
            .setContentTitle(title)
            .setContentText(body.length() > 100 ? body.substring(0, 100) + "…" : body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setColor(color);
        manager.notify(notificationId(control), builder.build());
    }

    void cancelAlert(ChatControl control) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(notificationId(control));
    }

    private int notificationId(ChatControl control) {
        int id = ("chat-result:" + control.workspaceId() + ":" + control.topicId()).hashCode();
        return id == 6 || id == 7 ? id + 1000 : id;
    }

    private void ensureResultChannel() {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(RESULT_CHANNEL, "聊天回复", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("离开聊天入口后，DSH 回复或追问时的提醒");
        manager.createNotificationChannel(channel);
    }

    private void updateWake() {
        if (!foreground && !waiting.isEmpty()) holdWake();
        else releaseWake();
    }
    private void holdWake() {
        if (wake == null) {
            PowerManager power = context.getSystemService(PowerManager.class);
            if (power == null) return;
            wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dsh:chat-poll");
            wake.setReferenceCounted(false);
        }
        if (!wake.isHeld()) wake.acquire(WAKE_TIMEOUT_MS);
    }
    private void releaseWake() { if (wake != null && wake.isHeld()) wake.release(); }

    private void persist() {
        try {
            ChatStore.save(context, new ChatStore.Data(data.app, data.secret, data.chat, data.workspaces, activeWorkspace));
        } catch (Exception ignored) {
            // 配置写不进去不影响当前会话，下次改动会重试。
        }
    }

    private void dispose() {
        disposed = true;
        releaseWake();
        if (waitService) { ChatWaitService.stop(context); waitService = false; }
        for (ChatControl control : new ArrayList<>(controls.values())) control.dispose();
        controls.clear();
        waiting.clear();
    }
}
