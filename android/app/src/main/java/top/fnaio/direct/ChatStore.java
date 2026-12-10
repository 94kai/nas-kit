package top.fnaio.direct;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.crypto.Cipher;

/** 工作区配置：共用一个传话机器人，每个工作区对应一个 DSH 机器人。 */
final class ChatStore {
    static final class Workspace {
        final String id, label, target, open, bot;
        Workspace(String id, String label, String target, String open, String bot) {
            this.id = id;
            this.label = label;
            this.target = target;
            this.open = open;
            this.bot = bot;
        }
        FeishuChat.Config config(Data data) {
            return new FeishuChat.Config(data.app, data.secret, data.chat, target, open, bot, label);
        }
    }

    static final class Data {
        final String app, secret, chat, active;
        final List<Workspace> workspaces;
        Data(String app, String secret, String chat, List<Workspace> workspaces, String active) {
            this.app = app;
            this.secret = secret;
            this.chat = chat;
            this.workspaces = workspaces;
            this.active = active;
        }
        Workspace activeWorkspace() {
            for (Workspace workspace : workspaces) if (workspace.id.equals(active)) return workspace;
            return workspaces.isEmpty() ? null : workspaces.get(0);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("feishu_workspaces", Context.MODE_PRIVATE);
    }

    static Data load(Context context) throws Exception {
        String raw = prefs(context).getString("data", "");
        if (raw.isEmpty()) return migrate(context);
        JSONObject stored = new JSONObject(raw);
        Cipher cipher = FeishuChat.cipher(Cipher.DECRYPT_MODE, Base64.decode(stored.getString("iv"), Base64.NO_WRAP));
        String secret = new String(cipher.doFinal(Base64.decode(stored.getString("sealed"), Base64.NO_WRAP)), StandardCharsets.UTF_8);
        JSONArray items = stored.optJSONArray("items");
        List<Workspace> workspaces = new ArrayList<>();
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            workspaces.add(new Workspace(item.optString("id"), item.optString("label"), item.optString("target"),
                item.optString("open"), item.optString("bot")));
        }
        if (workspaces.isEmpty()) return null;
        return new Data(stored.getString("app"), secret, stored.getString("chat"), workspaces,
            stored.optString("active", workspaces.get(0).id));
    }

    static void save(Context context, Data data) throws Exception {
        JSONArray items = new JSONArray();
        for (Workspace workspace : data.workspaces) {
            items.put(new JSONObject().put("id", workspace.id).put("label", workspace.label)
                .put("target", workspace.target).put("open", workspace.open).put("bot", workspace.bot));
        }
        Cipher cipher = FeishuChat.cipher(Cipher.ENCRYPT_MODE, null);
        byte[] sealed = cipher.doFinal(data.secret.getBytes(StandardCharsets.UTF_8));
        JSONObject stored = new JSONObject().put("app", data.app).put("chat", data.chat)
            .put("items", items).put("active", data.active)
            .put("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
            .put("sealed", Base64.encodeToString(sealed, Base64.NO_WRAP));
        if (!prefs(context).edit().putString("data", stored.toString()).commit())
            throw new java.io.IOException("无法保存工作区配置。");
    }

    /** 旧版单机器人配置迁移成一个工作区。 */
    private static Data migrate(Context context) throws Exception {
        FeishuChat.Config old = FeishuChat.loadConfig(context);
        if (old == null) return null;
        Workspace workspace = new Workspace(UUID.randomUUID().toString(), old.workspace, old.target, old.open, old.name);
        Data data = new Data(old.app, old.secret, old.chat, new ArrayList<>(List.of(workspace)), workspace.id);
        save(context, data);
        return data;
    }
}
