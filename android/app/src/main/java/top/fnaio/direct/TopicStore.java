package top.fnaio.direct;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** 工作区里的话题：App 创建的飞书话题（会话），按工作区隔离保存。 */
final class TopicStore {
    static final class Topic {
        final String id;
        String title, root;
        long created, updated;
        Topic(String id, String title, String root, long created, long updated) {
            this.id = id;
            this.title = title;
            this.root = root;
            this.created = created;
            this.updated = updated;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("feishu_topics", Context.MODE_PRIVATE);
    }

    static List<Topic> load(Context context, String identity) {
        String raw = prefs(context).getString(identity, "");
        if (!raw.isEmpty()) {
            List<Topic> topics = new ArrayList<>();
            try {
                JSONArray items = new JSONArray(raw);
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null) continue;
                    topics.add(new Topic(item.getString("id"), item.optString("title"), item.optString("root"),
                        item.optLong("created"), item.optLong("updated")));
                }
            } catch (Exception ignored) {
                return topics;
            }
            topics.sort((left, right) -> Long.compare(right.updated, left.updated));
            return topics;
        }
        List<Topic> migrated = migrate(context, identity);
        if (!migrated.isEmpty()) save(context, identity, migrated);
        return migrated;
    }

    static void save(Context context, String identity, List<Topic> topics) {
        try {
            JSONArray items = new JSONArray();
            for (Topic topic : topics) {
                items.put(new JSONObject().put("id", topic.id).put("title", topic.title)
                    .put("root", topic.root).put("created", topic.created).put("updated", topic.updated));
            }
            prefs(context).edit().putString(identity, items.toString()).apply();
        } catch (Exception ignored) {
            // 列表写不进去不影响这一轮，下一次发送仍会补上。
        }
    }

    /** 旧版单会话状态迁移成第一个话题，沿用原来的存储键。 */
    private static List<Topic> migrate(Context context, String identity) {
        List<Topic> topics = new ArrayList<>();
        SharedPreferences legacy = context.getSharedPreferences("feishu_chat", Context.MODE_PRIVATE);
        String raw = legacy.getString("history:" + identity, "");
        if (raw.isEmpty()) return topics;
        try {
            JSONObject state = new JSONObject(raw);
            JSONArray history = state.optJSONArray("history");
            JSONObject active = state.optJSONObject("active");
            if ((history == null || history.length() == 0) && active == null) return topics;
            String title = "";
            for (int i = 0; history != null && i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item != null && "user".equals(item.optString("role"))) {
                    title = item.optString("text", "").replaceAll("\\s+", " ").trim();
                    break;
                }
            }
            if (title.length() > 40) title = title.substring(0, 40) + "…";
            if (title.isEmpty()) title = "之前的会话";
            long now = System.currentTimeMillis();
            topics.add(new Topic("legacy", title, state.optString("lastRoot", ""), now, now));
        } catch (Exception ignored) {
            // 解析失败就当没有旧会话。
        }
        return topics;
    }
}
