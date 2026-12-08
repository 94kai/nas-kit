package top.fnaio.direct;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

/** Talks only to Feishu's fixed public OpenAPI origins. Invoked on the chat I/O thread. */
final class FeishuChat {
    private static final String API="https://open.feishu.cn/open-apis";
    private static final String TOKEN="https://accounts.feishu.cn/oauth/v3/token";
    private static final String SCOPES="im:message:send_as_bot im:message:readonly im:message.group_msg im:chat:read";
    private static final String IM="/im/v1/messages", CARDS="card_msg_content_type=user_card_content";
    private static final String ALIAS="feishu-chat-app-secret";
    private static final Pattern QUESTION=Pattern.compile("请补充信息(?:[（(](\\d+)/(\\d+)[）)])?$");
    private static final Pattern OPTION=Pattern.compile("^(\\d+)[.、]\\s*(.+)$",Pattern.DOTALL);
    private static final Pattern PHOTO_FILE=Pattern.compile("[0-9a-f-]{36}\\.jpg");
    private final SharedPreferences prefs;
    private final String storeKey;
    private final JSONObject state;
    private final File imageDir;
    private final Config config;
    private String token="";
    private long expires;
    private boolean checked;

    static final class Config {
        final String app, chat, target, open, name, workspace;
        final String secret;
        Config(String app,String secret,String chat,String target,String open,String name,String workspace){
            if(!app.matches("cli_[A-Za-z0-9_]+")||!target.matches("cli_[A-Za-z0-9_]+")||app.equals(target)
                ||!chat.matches("oc_[A-Za-z0-9_]+")||!open.matches("ou_[A-Za-z0-9_]+")||name.isEmpty())
                throw new IllegalArgumentException("请检查 App ID、群 ID、目标 Open ID 和机器人名称。");
            this.app=app;this.secret=secret;this.chat=chat;this.target=target;this.open=open;this.name=name;this.workspace=workspace.isEmpty()?name:workspace;
        }
        String identity(){return app+":"+chat+":"+target;}
    }
    private static SharedPreferences prefs(Context context){return context.getSharedPreferences("feishu_chat",Context.MODE_PRIVATE);}
    private static Cipher cipher(int mode,byte[] iv)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        SecretKey key=(SecretKey)ks.getKey(ALIAS,null);
        if(key==null&&mode==Cipher.ENCRYPT_MODE){
            KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            key=generator.generateKey();
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        if(mode==Cipher.ENCRYPT_MODE)cipher.init(mode,key);else cipher.init(mode,key,new GCMParameterSpec(128,iv));
        return cipher;
    }
    static Config loadConfig(Context context)throws Exception{
        String stored=prefs(context).getString("config","");
        if(stored.isEmpty())return null;
        JSONObject c=new JSONObject(stored);
        Cipher cipher=cipher(Cipher.DECRYPT_MODE,Base64.decode(c.getString("iv"),Base64.NO_WRAP));
        String secret=new String(cipher.doFinal(Base64.decode(c.getString("sealed"),Base64.NO_WRAP)),StandardCharsets.UTF_8);
        return new Config(c.getString("app"),secret,c.getString("chat"),c.getString("target"),c.getString("open"),c.getString("name"),c.getString("workspace"));
    }
    static void saveConfig(Context context,Config c)throws Exception{
        Cipher cipher=cipher(Cipher.ENCRYPT_MODE,null);
        byte[] sealed=cipher.doFinal(c.secret.getBytes(StandardCharsets.UTF_8));
        JSONObject config=obj("app",c.app,"chat",c.chat,"target",c.target,"open",c.open,"name",c.name,"workspace",c.workspace,
            "iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP),"sealed",Base64.encodeToString(sealed,Base64.NO_WRAP));
        if(!prefs(context).edit().putString("config",config.toString()).commit())throw new IOException();
    }
    FeishuChat(Context context,Config config)throws JSONException{
        this.config=config;prefs=prefs(context);storeKey="history:"+config.identity();
        imageDir=new File(new File(context.getNoBackupFilesDir(),"feishu-chat-images"),config.identity());
        state=new JSONObject(prefs.getString(storeKey,"{}"));
        if(state.optJSONArray("history")==null)state.put("history",new JSONArray());
    }
    JSONObject snapshot(){
        JSONObject task=state.optJSONObject("active");
        JSONArray log=state.optJSONArray("history"), copy=new JSONArray();
        for(int i=0;i<log.length();i++)copy.put(log.opt(i));
        return obj("workspace",config.workspace,"history",copy,
            "can_reuse",!state.optString("lastRoot").isEmpty(),"phase",task==null?"idle":task.optString("phase"),
            "turn",task==null?"":task.optString("nonce"),"question",task==null?null:task.optJSONObject("question"));
    }
    void run(String action,JSONObject input,List<byte[]> images)throws Exception{
        if("abandon".equals(action)){abandon(input);return;}
        if("state".equals(action)){
            if(!checked){api("/im/v1/chats/"+config.chat,null);checked=true;}
            refresh();return;
        }
        String text=input.getString("text");
        if("ask".equals(action))ask(text,input.optBoolean("reuse"),images);
        else answer(text,input.getString("revision"),"option".equals(input.optString("display")));
    }
    private void save()throws IOException{
        JSONArray log=state.optJSONArray("history");
        JSONObject active=state.optJSONObject("active");
        if(active==null||!active.optString("phase").endsWith("_uncertain"))while(log.length()>40)log.remove(0);
        if(!prefs.edit().putString(storeKey,state.toString()).commit())throw new IOException("无法保存聊天状态。");
        prunePhotos(log);
    }
    File photoFile(String name){return PHOTO_FILE.matcher(name).matches()?new File(imageDir,name):null;}
    private JSONArray savePhotos(List<byte[]> images){
        JSONArray names=new JSONArray();
        if(images.isEmpty()||(!imageDir.isDirectory()&&!imageDir.mkdirs()))return names;
        for(byte[] bytes:images){
            String name=uuid()+".jpg";
            try(FileOutputStream out=new FileOutputStream(new File(imageDir,name))){out.write(bytes);names.put(name);}
            catch(IOException ignored){/* The message may still be sent without a local preview. */}
        }
        return names;
    }
    private void prunePhotos(JSONArray log){
        String[] files=imageDir.list();if(files==null)return;
        HashSet<String> kept=new HashSet<>();
        for(int i=0;i<log.length();i++){
            JSONObject item=log.optJSONObject(i);if(item==null)continue;
            JSONArray names=item.optJSONArray("photos");
            for(int j=0;names!=null&&j<names.length();j++)kept.add(names.optString(j));
        }
        for(String name:files){File file=photoFile(name);if(file!=null&&!kept.contains(name))file.delete();}
    }
    private void add(String role,String text){state.optJSONArray("history").put(obj("role",role,"text",text));}
    private void ask(String text,boolean reuse,List<byte[]> images)throws Exception{
        if(state.optJSONObject("active")!=null)throw new Problem("还有一轮未结束。",false);
        String root=reuse?state.optString("lastRoot"):"";
        if(reuse){
            if(root.isEmpty())throw new Problem("没有可以复用的话题。",false);
            JSONObject original=message(root);validate(original);
            if(original.optBoolean("deleted")){state.remove("lastRoot");save();throw new Problem("上次话题已撤回，请新开话题。",false);}
        }
        authenticate();
        List<String> imageKeys=uploadImages(images);
        JSONObject task=obj("phase","send_uncertain","nonce",uuid(),"reused",reuse);
        state.put("active",task);add("mode",reuse?"延续上次话题":"新话题");
        state.optJSONArray("history").put(obj("role","user","text",text,"images",imageKeys.size(),"photos",savePhotos(images)));save();
        try{task.put("id",send(text,root,imageKeys));}
        catch(Problem e){if(e.rejected){state.remove("active");undo(2);save();}throw e;}
        task.put("phase","running");save();
    }
    private void answer(String text,String revision,boolean option)throws Exception{
        if(text.startsWith("/"))throw new Problem("补充答案不能以 / 开头。",false);
        refresh();
        JSONObject task=state.optJSONObject("active");
        JSONObject question=task==null?null:task.optJSONObject("question");
        if(question==null||!revision.equals(question.optString("revision")))throw new Problem("追问已变化，请按当前问题作答。",false);
        JSONObject current=message(question.getString("id"));
        JSONObject latest=question(current);
        if(!isTarget(current)||!task.optString("thread").equals(field(current,"thread_id"))||latest==null||!sameQuestion(question,latest))
            throw new Problem("追问已变化，请先补收。",false);
        String label="";
        JSONArray options=question.getJSONArray("options");
        for(int i=0;i<options.length();i++){
            JSONObject value=options.getJSONObject(i);
            if(text.equals(value.getString("index")))label=value.getString("label");
        }
        if(option&&label.isEmpty())throw new Problem("该选项不再可用。",false);
        String heading=question.optString("heading"), detail=question.optString("question");
        add("question",detail.isEmpty()||heading.equals(detail)?heading:heading+"\n\n"+detail);
        add("answer",option?label:text);
        JSONArray answered=task.optJSONArray("answered");
        if(answered==null){answered=new JSONArray();task.put("answered",answered);}
        answered.put(signature(question));task.remove("question");task.put("phase","answer_uncertain");save();
        try{send(text,question.getString("id"),java.util.Collections.emptyList());}
        catch(Problem e){if(e.rejected){answered.remove(answered.length()-1);task.put("phase","needs_input");task.put("question",question);undo(2);save();}throw e;}
        task.put("phase","running");save();
    }
    private void undo(int count){JSONArray log=state.optJSONArray("history");while(count-->0)log.remove(log.length()-1);}
    private void abandon(JSONObject expected)throws Exception{
        JSONObject task=state.optJSONObject("active");
        if(task==null||!task.optString("nonce").equals(expected.optString("turn"))||!task.optString("phase").equals(expected.optString("phase")))
            throw new Problem("当前任务已变化。",false);
        if(task.optBoolean("reused"))state.remove("lastRoot");
        state.remove("active");add("mode","已结束跟踪；未取消 DSH 任务");save();
    }
    private void refresh()throws Exception{
        JSONObject task=state.optJSONObject("active");
        if(task==null||!task.has("id"))return;
        String id=task.getString("id");JSONObject original=message(id);validate(original);
        if(original.optBoolean("deleted")){finish("飞书中的原提问已撤回。","");return;}
        String thread=field(original,"thread_id"), root=field(original,"root_id");
        if(root.isEmpty())root=id;
        long created=original.getLong("create_time");
        // A newly posted root may not expose a thread ID until it has replies.
        Uri.Builder query=new Uri.Builder().appendQueryParameter("container_id_type",thread.isEmpty()?"chat":"thread")
            .appendQueryParameter("container_id",thread.isEmpty()?config.chat:thread)
            .appendQueryParameter("sort_type","ByCreateTimeDesc").appendQueryParameter("page_size","50")
            .appendQueryParameter("card_msg_content_type","user_card_content");
        if(thread.isEmpty())query.appendQueryParameter("start_time",Long.toString(Math.max(0,created/1000-1)));
        JSONObject pending=null;
        boolean taskCardSeen=false;
        for(int page=0;page<20;page++){
            JSONObject data=api(IM+"?"+query.build().getEncodedQuery(),null).getJSONObject("data");
            JSONArray batch=data.optJSONArray("items");boolean older=false;
            for(int i=0;batch!=null&&i<batch.length();i++){
                JSONObject item=batch.getJSONObject(i);
                if(item.optLong("create_time")<created){older=true;continue;}
                String parent=field(item,"parent_id");
                if(!isTarget(item)||!(parent.equals(id)||(root.equals(field(item,"root_id"))&&(parent.isEmpty()||parent.equals(root)))))continue;
                JSONObject card=card(item);
                if(card==null)continue;
                if(!taskCardSeen&&title(card).endsWith("任务过程")){
                    taskCardSeen=true;
                    String footer=footer(card);
                    if("已完成".equals(footer)){finish(result(card,"已完成。"),root);return;}
                    if("已失败".equals(footer)||"已取消".equals(footer)||"已停止".equals(footer)){finish(result(card,"DSH "+footer+"。"),"");return;}
                }
                if(pending==null){JSONObject q=question(item);if(q!=null&&!answered(task,signature(q)))pending=q;}
            }
            if(older||!data.optBoolean("has_more"))break;
            if(page==19)throw new Problem("本轮话题消息过多，未能完整补收。",false);
            String next=data.getString("page_token");
            query.clearQuery().appendQueryParameter("container_id_type",thread.isEmpty()?"chat":"thread")
                .appendQueryParameter("container_id",thread.isEmpty()?config.chat:thread).appendQueryParameter("sort_type","ByCreateTimeDesc")
                .appendQueryParameter("page_size","50").appendQueryParameter("card_msg_content_type","user_card_content").appendQueryParameter("page_token",next);
            if(thread.isEmpty())query.appendQueryParameter("start_time",Long.toString(Math.max(0,created/1000-1)));
        }
        JSONObject previous=task.optJSONObject("question");
        if(pending!=null&&!thread.isEmpty()&&(previous==null||!sameQuestion(previous,pending))){
            pending.put("revision",uuid());task.put("thread",thread);task.put("question",pending);task.put("phase","needs_input");save();
        }else if(pending==null&&previous!=null){task.remove("question");task.put("phase","running");save();}
    }
    private void finish(String text,String root)throws IOException{
        if(!root.isEmpty())set(state,"lastRoot",root);
        state.remove("active");add("assistant",text);save();
    }
    private boolean isTarget(JSONObject item){return config.target.equals(sender(item))&&config.chat.equals(field(item,"chat_id"))&&!item.optBoolean("deleted");}
    private String sender(JSONObject item){JSONObject sender=item.optJSONObject("sender");return sender==null?"":field(sender,"id");}
    private void validate(JSONObject item)throws Problem{
        if(!config.chat.equals(field(item,"chat_id"))||!config.app.equals(sender(item)))throw new Problem("原消息不属于配置的群或传话机器人。",false);
        if(item.optBoolean("deleted"))return;
        JSONArray mentions=item.optJSONArray("mentions");
        for(int i=0;mentions!=null&&i<mentions.length();i++)if(config.target.equals(field(mentions.optJSONObject(i),"id")))return;
        throw new Problem("飞书确认的 @ 对象和 DSH App ID 不匹配，请检查目标 Open ID。",false);
    }
    private JSONObject message(String id)throws Exception{
        checkMessageId(id);
        JSONArray items=api(IM+"/"+id+"?user_id_type=open_id&"+CARDS,null).getJSONObject("data").optJSONArray("items");
        for(int i=0;items!=null&&i<items.length();i++){JSONObject item=items.getJSONObject(i);if(id.equals(field(item,"message_id")))return item;}
        throw new Problem("没有读到飞书消息，稍后可补收。",false);
    }
    private String send(String text,String parent,List<String> images)throws Exception{
        JSONObject body;
        if(images.isEmpty()){
            String mention="<at user_id=\""+config.open+"\">"+escape(config.name)+"</at> ";
            body=obj("msg_type","text","content",obj("text",mention+escape(text)).toString(),"uuid",uuid());
        }else{
            JSONArray paragraphs=new JSONArray();
            paragraphs.put(new JSONArray().put(obj("tag","at","user_id",config.open))
                .put(obj("tag","text","text"," "+(text.isEmpty()?"请查看图片。":text))));
            for(String key:images)paragraphs.put(new JSONArray().put(obj("tag","img","image_key",key)));
            body=obj("msg_type","post","content",obj("zh_cn",obj("content",paragraphs)).toString(),"uuid",uuid());
        }
        String path=IM+"?receive_id_type=chat_id";
        if(parent.isEmpty())body.put("receive_id",config.chat);
        else{checkMessageId(parent);path=IM+"/"+parent+"/reply";body.put("reply_in_thread",true);}
        String id=api(path,body).getJSONObject("data").getString("message_id");checkMessageId(id);return id;
    }
    private List<String> uploadImages(List<byte[]> images)throws Exception{
        List<String> keys=new ArrayList<>();
        if(images.isEmpty())return keys;
        // Keep image permissions separate so an app without them can still send text.
        String mediaToken;
        try{
            mediaToken=accessToken("im:resource").getString("access_token");
            if(mediaToken.isEmpty())throw new JSONException("empty token");
        }
        catch(Problem e){throw new Problem("无法取得图片上传权限，请为传话机器人开通 im:resource。 "+e.getMessage(),true);}
        for(byte[] image:images){
            String boundary="FeishuImage"+uuid();
            ByteArrayOutputStream payload=new ByteArrayOutputStream();
            payload.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"image_type\"\r\n\r\nmessage\r\n"
                +"--"+boundary+"\r\nContent-Disposition: form-data; name=\"image\"; filename=\"photo.jpg\"\r\n"
                +"Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            payload.write(image);payload.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
            try{
                String key=httpBytes(API+"/im/v1/images",payload.toByteArray(),"multipart/form-data; boundary="+boundary,mediaToken)
                    .getJSONObject("data").getString("image_key");
                if(!key.startsWith("img_"))throw new IOException();
                keys.add(key);
            }catch(Problem e){throw new Problem("飞书图片上传失败，消息未发送。 "+e.getMessage(),true);}
            catch(IOException|JSONException e){throw new Problem("图片上传未完成，消息未发送，图片仍在草稿中。",true);}
        }
        return keys;
    }
    private static void checkMessageId(String id)throws Problem{if(!id.matches("om_[A-Za-z0-9_]+"))throw new Problem("飞书返回的消息 ID 无效。",false);}
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private JSONObject api(String path,JSONObject payload)throws Exception{
        authenticate();return http(API+path,payload==null?null:payload.toString(),"application/json",token);
    }
    private void authenticate()throws Exception{
        if(!token.isEmpty()&&SystemClock.elapsedRealtime()<expires)return;
        try{
            JSONObject response=accessToken(SCOPES);
            token=response.getString("access_token");expires=SystemClock.elapsedRealtime()+Math.max(0,response.getLong("expires_in")-60)*1000;
            if(token.isEmpty())throw new JSONException("empty token");
        }catch(Problem e){throw new Problem("飞书认证失败，请核对传话机器人的 App ID、App Secret 和权限。 "+e.getMessage(),true);}
    }
    private JSONObject accessToken(String scope)throws Exception{
        String form="grant_type=client_credentials&client_id="+enc(config.app)+"&client_secret="+enc(config.secret)+"&scope="+enc(scope);
        return http(TOKEN,form,"application/x-www-form-urlencoded","");
    }
    private static String enc(String text)throws Exception{return URLEncoder.encode(text,"UTF-8");}
    private static JSONObject http(String address,String body,String type,String token)throws Exception{
        return httpBytes(address,body==null?null:body.getBytes(StandardCharsets.UTF_8),type+"; charset=utf-8",token);
    }
    private static JSONObject httpBytes(String address,byte[] body,String type,String token)throws Exception{
        HttpsURLConnection connection=(HttpsURLConnection)new URL(address).openConnection();
        try{
            connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);connection.setConnectTimeout(12000);connection.setReadTimeout(18000);
            connection.setRequestProperty("Accept","application/json");
            if(!token.isEmpty())connection.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){
                connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setFixedLengthStreamingMode(body.length);
                connection.setRequestProperty("Content-Type",type);
                try(OutputStream out=connection.getOutputStream()){out.write(body);}
            }
            int status=connection.getResponseCode();
            InputStream stream=status>=400?connection.getErrorStream():connection.getInputStream();
            if(stream==null)throw new Problem("飞书 HTTP "+status,status>=400&&status<500);
            try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>8*1024*1024)throw new IOException();out.write(b,0,n);}
                JSONObject result=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));int code=result.optInt("code",-1);
                if(status!=200||code!=0)throw new Problem("飞书请求失败（HTTP "+status+"，code "+code+"）。",status>=400&&status<500||status==200&&code>0);
                return result;
            }
        }finally{connection.disconnect();}
    }
    static final class Problem extends Exception {
        final boolean rejected;
        Problem(String message,boolean rejected){super(message);this.rejected=rejected;}
    }

    private static JSONObject card(JSONObject item){
        if(!"interactive".equals(field(item,"msg_type")))return null;
        try{return new JSONObject(item.getJSONObject("body").getString("content"));}catch(JSONException e){return null;}
    }
    private static String title(JSONObject card){JSONObject h=card.optJSONObject("header");return field(h==null?null:h.optJSONObject("title"),"content").trim();}
    private static JSONArray elements(JSONObject card){JSONObject body=card.optJSONObject("body");return (body==null?card:body).optJSONArray("elements");}
    private static String footer(JSONObject card){
        JSONObject config=card.optJSONObject("config");JSONArray all=elements(card);
        if(config==null||!Boolean.FALSE.equals(config.opt("streaming_mode"))||all==null||all.length()==0)return "";
        JSONObject last=all.optJSONObject(all.length()-1);
        return "markdown".equals(field(last,"tag"))?field(last,"content").replaceAll("^[*_\\s]+|[*_\\s]+$",""):"";
    }
    private static JSONObject question(JSONObject item){
        JSONObject card=card(item);if(card==null)return null;
        Matcher match=QUESTION.matcher(title(card).replaceAll("\\s+",""));if(!match.find())return null;
        ArrayList<String> texts=new ArrayList<>(),buttons=new ArrayList<>(),prompts=new ArrayList<>();
        collectQuestion(elements(card),texts,buttons);if(buttons.isEmpty())return null;
        JSONArray options=new JSONArray();
        for(String text:texts){Matcher o=OPTION.matcher(text);if(o.matches())options.put(obj("index",o.group(1),"label",o.group(2)));else prompts.add(text);}
        String heading=prompts.isEmpty()?"请补充信息":prompts.get(0);
        String detail=prompts.size()<2?"":String.join("\n\n",prompts.subList(1,prompts.size()));
        JSONObject result=obj("id",field(item,"message_id"),"heading",heading,"question",detail,"options",options);
        if(match.group(1)!=null){set(result,"question_index",match.group(1));set(result,"question_total",match.group(2));}
        return result;
    }
    private static void collectQuestion(Object node,ArrayList<String> texts,ArrayList<String> buttons){
        if(node instanceof JSONArray){JSONArray list=(JSONArray)node;for(int i=0;i<list.length();i++)collectQuestion(list.opt(i),texts,buttons);}
        else if(node instanceof JSONObject){JSONObject item=(JSONObject)node;String content=field(item.optJSONObject("text"),"content").trim();
            if("button".equals(field(item,"tag"))){if(!item.optBoolean("disabled")&&!content.isEmpty())buttons.add(content);return;}
            if(!content.isEmpty())texts.add(content);
            for(String key:new String[]{"elements","columns"})collectQuestion(item.opt(key),texts,buttons);
        }
    }
    private static String result(JSONObject card,String fallback){
        ArrayList<String> parts=new ArrayList<>();JSONArray all=elements(card);
        for(int i=0;all!=null&&i<all.length()-1;i++)collectResult(all.opt(i),parts);
        return parts.isEmpty()?fallback:String.join("\n\n",parts);
    }
    private static void collectResult(Object node,ArrayList<String> parts){
        if(node instanceof JSONArray){JSONArray all=(JSONArray)node;for(int i=0;i<all.length();i++)collectResult(all.opt(i),parts);}
        else if(node instanceof JSONObject){JSONObject item=(JSONObject)node;String tag=field(item,"tag");if("collapsible_panel".equals(tag))return;
            String content=field(item,"content");if(("markdown".equals(tag)||"plain_text".equals(tag)||"lark_md".equals(tag))&&!content.trim().isEmpty())parts.add(content);
            for(String key:new String[]{"elements","columns","text"})collectResult(item.opt(key),parts);
        }
    }
    private static String signature(JSONObject q){JSONObject copy=obj("id",field(q,"id"),"heading",field(q,"heading"),"question",field(q,"question"),
        "options",q.optJSONArray("options"),"index",field(q,"question_index"),"total",field(q,"question_total"));return copy.toString();}
    private static boolean sameQuestion(JSONObject a,JSONObject b){return signature(a).equals(signature(b));}
    private static boolean answered(JSONObject task,String q){JSONArray all=task.optJSONArray("answered");for(int i=0;all!=null&&i<all.length();i++)if(q.equals(all.optString(i)))return true;return false;}
    private static String field(JSONObject o,String name){return o==null||o.isNull(name)?"":o.optString(name,"");}
    private static String uuid(){return UUID.randomUUID().toString();}
    static JSONObject obj(Object... values){JSONObject o=new JSONObject();for(int i=0;i<values.length;i+=2)set(o,(String)values[i],values[i+1]);return o;}
    private static void set(JSONObject o,String key,Object value){try{o.put(key,value);}catch(JSONException e){throw new IllegalArgumentException(e);}}
}
