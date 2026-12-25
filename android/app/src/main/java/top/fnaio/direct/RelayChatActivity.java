package top.fnaio.direct;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Personal capture inbox routed to a fixed DSH workspace through Feishu. */
public final class RelayChatActivity extends Activity {
    private static final int INK=0xFF182D28, MUTED=0xFF4F6860, TEAL=0xFF08675A, PAPER=0xFFF3F6F1;
    private static final int MINT=0xFFDFEEE6, WARM=0xFFFFF6E1, LINE=0xFFDCE6DF;
    private static final int PICK_IMAGES=84, TAKE_PHOTO=85, SAVE_ATTACHMENT=87, MAX_IMAGES=4, MAX_IMAGE_EDGE=2048;
    private static final int NOTIFY_PERMISSION=86;
    private static final String CHANNEL_PREFS="chat-alert";
    private static final int CAMERA_GRANTS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final int MAX_IMAGE_BYTES=6*1024*1024;
    private final ExecutorService imageIo=Executors.newSingleThreadExecutor();
    private final ExecutorService previewIo=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private String phase="idle", turn="", error="", rendered="", renderedHistory="";
    private ChatManager manager;
    private String workspaceId, topicId;
    private ChatControl control;
    private FeishuChat.Config config;
    private JSONObject model, question;
    private boolean foreground, busy, writing, synced, configuring, importingImages;
    private boolean permissionWarned;
    private boolean focusOnEntry=true;
    private boolean imeVisible, pinOnImeResize;
    private LinearLayout messages, pending, panel, sessionMode, thumbnails;
    private TextView workspace, topicName, status;
    private Button newSession, continueSession, topicMenu, send, settings, refresh, downloadsButton, pickImages, takePhoto;
    private File pendingSaveFile;
    private String pendingSaveName, pendingSaveMime;
    private DownloadManagerDialog downloadManager;
    private ApkInstaller apkInstaller;
    private Uri cameraPhoto;
    private ScrollView scroll;
    private HorizontalScrollView imageDrafts;
    private EditText composer;
    private List<ChatPhoto> photos=new ArrayList<>();
    private final Map<String,String> drafts=new LinkedHashMap<>();
    private final Map<String,List<ChatPhoto>> draftPhotos=new LinkedHashMap<>();

    private static final class ChatPhoto {
        final byte[] jpeg;
        final Bitmap preview;
        ChatPhoto(byte[] jpeg,Bitmap preview){this.jpeg=jpeg;this.preview=preview;}
    }

    private final ChatControl.Listener changed=()->{syncState();updateHeader();draw();};

    @Override public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        TaskCards.apply(this);
        String capture=bundle==null?null:bundle.getString("camera_photo");
        if(capture!=null)cameraPhoto=Uri.parse(capture);
        try{
            manager=ChatManager.open(this);
            if(manager!=null){
                workspaceId=manager.activeWorkspace();
                topicId=manager.selectedTopic(workspaceId);
                if(topicId==null)topicId=manager.draftTopic(workspaceId).id;
                manager.select(workspaceId,topicId);
                config=manager.config(workspaceId);
                control=manager.control(workspaceId,topicId);
                if(control!=null)control.addListener(changed);
            }
        }catch(Exception e){error="无法读取飞书配置，请重新填写 App Secret。";}
        build();
        if(control!=null&&topicId!=null)restoreDraft();
        draw();
        handleIntent(getIntent());
        if(manager!=null)requestNotifyPermission();
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;
        if(manager!=null){manager.setForeground(true);if(control!=null)control.refreshNow(false);}
        if(downloadManager!=null)downloadManager.resume();
        if(manager!=null&&Build.VERSION.SDK_INT>=33
                &&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!permissionWarned){
            permissionWarned=true;
            Toast.makeText(this,"通知权限未开启，离开聊天后将收不到结果提醒",Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onPause(){
        foreground=false;
        if(manager!=null)manager.setForeground(false);
        if(downloadManager!=null)downloadManager.pause();
        super.onPause();
    }
    /** 返回键只退到后台，保留聊天页和后台轮询；彻底退出从最近任务划掉。 */
    @Override public void onBackPressed(){moveTaskToBack(true);}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(Intent.ACTION_MAIN.equals(intent.getAction())){focusOnEntry=true;focusComposerOnEntry();}
        handleIntent(intent);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)focusComposerOnEntry();
    }
    private void focusComposerOnEntry(){
        if(!focusOnEntry||!foreground||configuring||composer==null||!composer.isShown()||!composer.isEnabled()||!hasWindowFocus())return;
        if(!composer.requestFocus())return;
        focusOnEntry=false;
        composer.setSelection(composer.length());
        composer.post(()->{
            if(!composer.hasFocus()||!hasWindowFocus())return;
            InputMethodManager ime=getSystemService(InputMethodManager.class);
            if(ime!=null)ime.showSoftInput(composer,InputMethodManager.SHOW_IMPLICIT);
        });
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(cameraPhoto!=null)out.putString("camera_photo",cameraPhoto.toString());
    }
    @Override protected void onDestroy(){
        if(control!=null)control.removeListener(changed);
        if(manager!=null)manager.setForeground(false);
        if(downloadManager!=null){downloadManager.close();downloadManager=null;}
        if(apkInstaller!=null){apkInstaller.close();apkInstaller=null;}
        handler.removeCallbacksAndMessages(null);imageIo.shutdownNow();previewIo.shutdownNow();super.onDestroy();
    }

    /** 通知里带了工作区/话题就直接切过去。 */
    private void handleIntent(Intent intent){
        if(manager==null||intent==null)return;
        String ws=intent.getStringExtra("workspace"), topic=intent.getStringExtra("topic");
        if(ws==null||manager.workspace(ws)==null)return;
        String nextTopic=topic!=null?topic:manager.selectedTopic(ws);
        if(nextTopic==null||manager.topic(ws,nextTopic)==null)return;
        if(ws.equals(workspaceId)&&nextTopic.equals(topicId))return;
        switchTo(ws,nextTopic);
        intent.removeExtra("workspace");
        intent.removeExtra("topic");
    }

    private void switchTo(String ws,String topic){
        if(manager==null||manager.workspace(ws)==null||manager.topic(ws,topic)==null)return;
        saveDraft();
        if(control!=null)control.removeListener(changed);
        manager.select(ws,topic);
        workspaceId=ws;topicId=topic;config=manager.config(ws);
        control=manager.control(ws,topic);
        if(control!=null){control.addListener(changed);manager.cancelAlert(control);}
        syncState();
        restoreDraft();
        updateHeader();
        draw();
        if(control!=null)control.refreshNow(false);
    }

    private String draftKey(){return workspaceId+"\u0000"+topicId;}
    private void saveDraft(){
        if(control==null||composer==null)return;
        drafts.put(draftKey(),composer.getText().toString());
        draftPhotos.put(draftKey(),new ArrayList<>(photos));
    }
    private void restoreDraft(){
        if(composer==null)return;
        String key=draftKey();
        composer.setText(drafts.getOrDefault(key,""));
        photos=new ArrayList<>(draftPhotos.getOrDefault(key,new ArrayList<>()));
        drawPhotos();
    }

    private void updateHeader(){
        if(workspace==null)return;
        ChatStore.Workspace ws=manager==null?null:manager.workspace(workspaceId);
        workspace.setText((ws==null?"DSH":ws.label)+"  ▾");
        if(topicName!=null){
            String title=manager==null||ws==null?"":manager.topicTitle(workspaceId,topicId);
            topicName.setText(title);
            topicName.setVisibility(title.isEmpty()?View.GONE:View.VISIBLE);
        }
    }

    /** 轮询和通知都在 ChatControl 里，这里只把它的状态同步给界面。 */
    private void syncState(){
        if(control==null)return;
        model=control.model();
        error=control.error();
        busy=control.busy();
        writing=control.writing();
        synced=control.synced();
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    /** 气泡里真正能用的宽度：取当前窗口里的消息区，而不是整块屏幕。 */
    private int chatContentWidth(){
        int width=messages==null?0:messages.getWidth();
        if(width<=0){View decor=getWindow().getDecorView();width=decor.getWidth();}
        if(width<=0)width=getResources().getDisplayMetrics().widthPixels;
        return Math.max(dp(180),width-dp(42));
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private GradientDrawable surface(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private TextView text(CharSequence value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(3),1);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private Button button(String value,int fill,int ink){
        Button b=new Button(this);b.setAllCaps(false);b.setText(value);b.setTextSize(14);b.setTextColor(ink);
        b.setPadding(dp(12),dp(5),dp(12),dp(5));b.setMinWidth(0);b.setMinimumWidth(0);b.setMinimumHeight(dp(48));
        b.setStateListAnimator(null);b.setElevation(0);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x2208675A),surface(fill,14,0),null));return b;
    }
    private Button sessionOption(String label){
        Button option=button(label,Color.TRANSPARENT,MUTED);
        option.setTextSize(13);option.setSingleLine(true);option.setMinimumWidth(dp(68));
        option.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        option.setPadding(dp(9),0,dp(9),0);
        StateListDrawable fill=new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_selected},surface(MINT,16,0));
        fill.addState(new int[0],surface(Color.TRANSPARENT,16,0));
        option.setBackground(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(0x2208675A),fill,surface(Color.WHITE,16,0)),0,dp(9),0,dp(9)));
        return option;
    }
    private void gap(LinearLayout l,int size){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(size)));}

    private void build(){
        getWindow().setStatusBarColor(PAPER);getWindow().setNavigationBarColor(PAPER);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=column();root.setBackgroundColor(PAPER);root.setFocusableInTouchMode(true);
        root.setPadding(dp(16),dp(10),dp(16),dp(10));
        if(android.os.Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,i)->{
                boolean visible=i.isVisible(WindowInsets.Type.ime());
                if(visible&&!imeVisible){pinOnImeResize=true;scrollToBottom();}
                else if(!visible)pinOnImeResize=false;
                imeVisible=visible;
                android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
                v.setPadding(dp(16)+x.left,dp(10)+x.top,dp(16)+x.right,dp(10)+x.bottom);return i;
            });
            root.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE){
                @Override public WindowInsets onProgress(WindowInsets i,List<WindowInsetsAnimation> running){return i;}
                @Override public void onEnd(WindowInsetsAnimation animation){
                    if(imeVisible&&(animation.getTypeMask()&WindowInsets.Type.ime())!=0){pinOnImeResize=false;scrollToBottom();}
                }
            });
        }
        LinearLayout header=row(), titles=column();
        TextView eyebrow=text("DSH  ·  飞书传话",11,TEAL,true);eyebrow.setLetterSpacing(.07f);titles.addView(eyebrow);
        gap(titles,5);workspace=text("DSH",21,INK,true);workspace.setMaxLines(1);
        workspace.setEllipsize(android.text.TextUtils.TruncateAt.END);titles.addView(workspace);
        workspace.setOnClickListener(v->showWorkspaceList());
        gap(titles,2);topicName=text("",12,MUTED,false);topicName.setSingleLine(true);
        topicName.setEllipsize(android.text.TextUtils.TruncateAt.END);titles.addView(topicName);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        refresh=button("补收",Color.TRANSPARENT,TEAL);refresh.setOnClickListener(v->{if(control!=null)control.refreshNow(true);});header.addView(refresh);
        downloadsButton=button("下载",Color.TRANSPARENT,TEAL);downloadsButton.setOnClickListener(v->showDownloads());header.addView(downloadsButton);
        settings=button("设置",Color.TRANSPARENT,TEAL);settings.setOnClickListener(v->configure());header.addView(settings);
        root.addView(header);gap(root,8);
        status=text("",12,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);root.addView(status);gap(root,6);
        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);
        scroll.setPadding(0,dp(7),0,dp(6));scroll.setVerticalScrollBarEnabled(false);
        scroll.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->{
            int shrink=(oldB-oldT)-(b-t);
            if(shrink<=0)return;
            if(pinOnImeResize||(Build.VERSION.SDK_INT<30&&shrink>=dp(96)&&composer.hasFocus())){
                pinOnImeResize=false;scrollToBottom();
            }
        });
        LinearLayout timeline=column();messages=column();pending=column();timeline.addView(messages);timeline.addView(pending);
        messages.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{
            if((r-l)==(orr-ol))return;
            rendered="";renderedHistory="";draw();
        });
        scroll.addView(timeline,new android.widget.FrameLayout.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));gap(root,6);
        panel=column();panel.setPadding(dp(11),dp(7),dp(11),dp(10));panel.setBackground(surface(Color.WHITE,22,LINE));root.addView(panel);
        imageDrafts=new HorizontalScrollView(this);imageDrafts.setHorizontalScrollBarEnabled(false);
        thumbnails=row();imageDrafts.addView(thumbnails);panel.addView(imageDrafts,new LinearLayout.LayoutParams(-1,-2));
        composer=new EditText(this);composer.setTextSize(16);composer.setTextColor(INK);composer.setHintTextColor(MUTED);
        composer.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composer.setMinHeight(dp(70));composer.setMaxLines(4);composer.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4000)});
        composer.setGravity(Gravity.TOP);composer.setPadding(dp(5),dp(13),dp(5),dp(10));composer.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout input=row();input.setGravity(Gravity.TOP);input.addView(composer,new LinearLayout.LayoutParams(0,-2,1));
        takePhoto=mediaButton("拍照",this::capturePhoto);pickImages=mediaButton("图片",this::chooseImages);
        input.addView(takePhoto,new LinearLayout.LayoutParams(-2,dp(48)));
        input.addView(pickImages,new LinearLayout.LayoutParams(-2,dp(48)));panel.addView(input);
        LinearLayout actions=row();
        sessionMode=row();
        sessionMode.setBackground(new InsetDrawable(surface(PAPER,20,LINE),0,dp(6),0,dp(6)));
        sessionMode.setPadding(dp(3),0,dp(3),0);
        newSession=sessionOption("新会话");newSession.setOnClickListener(v->newTopic());
        continueSession=sessionOption("续上次");continueSession.setOnClickListener(v->continueLast());
        sessionMode.addView(newSession,new LinearLayout.LayoutParams(-2,dp(48)));
        sessionMode.addView(continueSession,new LinearLayout.LayoutParams(-2,dp(48)));
        topicMenu=button("▾",Color.TRANSPARENT,TEAL);topicMenu.setTextSize(13);topicMenu.setMinimumWidth(dp(34));
        topicMenu.setMinWidth(0);topicMenu.setMinimumWidth(dp(34));topicMenu.setPadding(dp(4),0,dp(4),0);
        topicMenu.setOnClickListener(v->showTopicList());
        sessionMode.addView(topicMenu,new LinearLayout.LayoutParams(-2,dp(48)));
        actions.addView(sessionMode);
        actions.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        send=button("发送",TEAL,Color.WHITE);send.setMinimumWidth(dp(74));
        StateListDrawable sendFill=new StateListDrawable();
        sendFill.addState(new int[]{-android.R.attr.state_enabled},surface(0xFFE4EFE8,20,0));
        sendFill.addState(new int[0],surface(TEAL,20,0));
        send.setBackground(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),sendFill,null),0,dp(6),0,dp(6)));
        send.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},new int[]{0xFF637A70,Color.WHITE}));
        send.setOnClickListener(v->submit(composer.getText().toString().trim(),false));
        actions.addView(send,new LinearLayout.LayoutParams(-2,dp(48)));panel.addView(actions);
        composer.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){updateSendButton();}
            @Override public void afterTextChanged(Editable value){}
        });
        setContentView(root);root.requestFocus();
        updateHeader();
    }

    private EditText setting(LinearLayout form,String label,String value,boolean secret){
        gap(form,8);form.addView(text(label,12,MUTED,true));
        EditText field=new EditText(this);field.setSingleLine(true);field.setTextSize(15);field.setText(value);
        field.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        if(secret)field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        form.addView(field);return field;
    }
    private String value(EditText v){return v.getText().toString().trim();}
    private void configure(){
        if(configuring||importingImages)return;
        showConfig(manager==null?null:manager.workspace(workspaceId));
    }
    private void showConfig(ChatStore.Workspace edit){
        if(configuring||importingImages)return;
        ChatStore.Data data=manager==null?null:manager.data();
        configuring=true;
        final AlertDialog[] dialogRef=new AlertDialog[1];
        LinearLayout form=column();form.setPadding(dp(22),dp(8),dp(22),0);
        form.addView(text("手机直接连接飞书公网，不需要中转地址。App Secret 仅在本机加密保存。",14,MUTED,false));
        EditText app=setting(form,"传话机器人 App ID",data==null?"":data.app,false);app.setHint("cli_…");
        EditText secret=setting(form,"传话机器人 App Secret","",true);secret.setHint(data==null?"填写 App Secret":"App ID 不变时可留空沿用");
        EditText chat=setting(form,"专用群 Chat ID",data==null?"":data.chat,false);chat.setHint("oc_…");
        gap(form,10);form.addView(text("工作区（对应一个 DSH 机器人）",13,INK,true));
        EditText label=setting(form,"工作区显示名",edit==null?"":edit.label,false);label.setHint("例如 JotData");
        EditText target=setting(form,"DSH 机器人 App ID",edit==null?"":edit.target,false);target.setHint("cli_…");
        EditText open=setting(form,"DSH 机器人 Open ID（传话机器人视角）",edit==null?"":edit.open,false);open.setHint("ou_…");
        EditText name=setting(form,"DSH 机器人名称",edit==null?"":edit.bot,false);
        if(edit!=null&&data!=null&&data.workspaces.size()>1){
            gap(form,14);Button remove=button("删除此工作区",WARM,0xFF8A3B12);
            remove.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除工作区")
                .setMessage("删除「"+edit.label+"」？它的历史话题会留在本机，但不再显示。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(dd,w)->{
                    java.util.List<ChatStore.Workspace> list=new ArrayList<>(data.workspaces);
                    list.removeIf(ws->ws.id.equals(edit.id));
                    try{
                        ChatStore.save(this,new ChatStore.Data(data.app,data.secret,data.chat,list,list.get(0).id));
                        if(dialogRef[0]!=null)dialogRef[0].dismiss();
                        reloadManager(list.get(0).id);
                    }catch(Exception e){Toast.makeText(this,"删除失败，请稍后重试",Toast.LENGTH_SHORT).show();}
                }).show());
            form.addView(remove);
        }
        ScrollView fields=new ScrollView(this);fields.addView(form);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(edit==null?"新增工作区":"配置飞书直连").setView(fields)
            .setNegativeButton("取消",null)
            .setPositiveButton("保存",null).create();
        dialogRef[0]=d;
        d.setOnDismissListener(di->{configuring=false;});
        d.setOnShowListener(di->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String entered=value(secret);
            if(entered.isEmpty()&&data!=null&&value(app).equals(data.app))entered=data.secret;
            if(entered.isEmpty()){secret.setError("请填写传话机器人 App Secret");return;}
            try{
                String labelText=value(label);
                String botName=value(name);
                ChatStore.Workspace ws=new ChatStore.Workspace(
                    edit==null?java.util.UUID.randomUUID().toString():edit.id,
                    labelText.isEmpty()?botName:labelText,
                    value(target),value(open),botName);
                java.util.List<ChatStore.Workspace> list=new ArrayList<>(data==null?new ArrayList<>():data.workspaces);
                int at=-1;for(int i=0;i<list.size();i++)if(list.get(i).id.equals(ws.id)){at=i;break;}
                if(at>=0)list.set(at,ws);else list.add(ws);
                for(ChatStore.Workspace other:list)
                    if(!other.id.equals(ws.id)&&other.target.equals(ws.target))
                        throw new IllegalArgumentException("这个 DSH 机器人已经是一个工作区了。");
                ChatStore.Data next=new ChatStore.Data(value(app),entered,value(chat),list,ws.id);
                ws.config(next);
                ChatStore.save(this,next);
                d.dismiss();configuring=false;reloadManager(ws.id);
            }catch(IllegalArgumentException e){android.widget.Toast.makeText(this,e.getMessage(),android.widget.Toast.LENGTH_LONG).show();return;}
            catch(Exception e){secret.setError("无法保存加密配置，请检查设备并重试");return;}
        }));
        d.show();
    }

    private void reloadManager(String selectWorkspace){
        if(control!=null)control.removeListener(changed);
        ChatManager.close();
        manager=null;control=null;config=null;model=null;synced=false;busy=false;writing=false;error="";
        try{manager=ChatManager.open(this);}catch(Exception ignored){manager=null;}
        if(manager!=null){
            workspaceId=manager.workspace(selectWorkspace)!=null?selectWorkspace:manager.activeWorkspace();
            topicId=manager.selectedTopic(workspaceId);
            if(topicId==null)topicId=manager.draftTopic(workspaceId).id;
            config=manager.config(workspaceId);
            control=manager.control(workspaceId,topicId);
            if(control!=null)control.addListener(changed);
            manager.select(workspaceId,topicId);
            manager.setForeground(foreground);
        }else{workspaceId=null;topicId=null;}
        syncState();updateHeader();restoreDraft();draw();
        if(control!=null)control.refreshNow(true);
        requestNotifyPermission();
    }

    private void newTopic(){
        if(manager==null)return;
        TopicStore.Topic topic=manager.draftTopic(workspaceId);
        switchTo(workspaceId,topic.id);
        focusOnEntry=true;focusComposerOnEntry();
    }

    private void selectRecentTopic(){
        if(manager==null)return;
        for(TopicStore.Topic topic:manager.topics(workspaceId)){
            if(!topic.root.isEmpty()){switchTo(workspaceId,topic.id);return;}
        }
        Toast.makeText(this,"还没有可以续上的话题",Toast.LENGTH_SHORT).show();
    }

    private void continueLast(){
        if(model!=null&&model.optBoolean("can_reuse")){focusOnEntry=true;focusComposerOnEntry();return;}
        selectRecentTopic();
    }

    private void showWorkspaceList(){
        if(manager==null){showConfig(null);return;}
        LinearLayout body=column();body.setPadding(dp(18),dp(4),dp(18),dp(6));
        final AlertDialog[] ref=new AlertDialog[1];
        for(ChatStore.Workspace ws:manager.workspaces()){
            LinearLayout line=row();line.setPadding(dp(10),dp(11),dp(10),dp(11));
            LinearLayout texts=column();
            texts.addView(text(ws.label,16,INK,true));
            TextView sub=text(ws.bot,12,MUTED,false);sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);texts.addView(sub);
            line.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            if(ws.id.equals(workspaceId))line.addView(text("当前",11,TEAL,true));
            line.setOnClickListener(v->{
                ref[0].dismiss();
                String topic=manager.selectedTopic(ws.id);
                if(topic==null)topic=manager.draftTopic(ws.id).id;
                switchTo(ws.id,topic);
            });
            body.addView(line);
        }
        Button add=button("新增工作区",Color.TRANSPARENT,TEAL);
        add.setOnClickListener(v->{ref[0].dismiss();showConfig(null);});
        body.addView(add);
        ref[0]=new AlertDialog.Builder(this).setTitle("切换工作区").setView(body)
            .setNegativeButton("关闭",null).create();
        ref[0].show();
    }

    private void showTopicList(){
        if(manager==null)return;
        LinearLayout body=column();body.setPadding(dp(18),dp(4),dp(18),dp(6));
        final AlertDialog[] ref=new AlertDialog[1];
        for(TopicStore.Topic topic:manager.topics(workspaceId)){
            LinearLayout line=row();line.setPadding(dp(10),dp(11),dp(10),dp(11));
            LinearLayout texts=column();
            LinearLayout titles=row();
            TextView label=text(topic.title,15,INK,true);label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titles.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            String state=manager.topicState(workspaceId,topic.id);
            if(!state.isEmpty())titles.addView(text(state,11,TEAL,true));
            if(topic.id.equals(topicId))titles.addView(text("当前",11,TEAL,true));
            texts.addView(titles);
            texts.addView(text(ago(topic.updated),11,MUTED,false));
            line.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            line.setOnClickListener(v->{ref[0].dismiss();switchTo(workspaceId,topic.id);});
            line.setOnLongClickListener(v->{ref[0].dismiss();showRename(topic);return true;});
            body.addView(line);
        }
        if(body.getChildCount()==0)body.addView(text("还没有话题，点「新会话」开始。",14,MUTED,false));
        ScrollView sheet=new ScrollView(this);sheet.addView(body);
        ref[0]=new AlertDialog.Builder(this).setTitle("续上次 · 选择话题").setView(sheet)
            .setNegativeButton("关闭",null).create();
        ref[0].show();
    }

    private void showRename(TopicStore.Topic topic){
        EditText input=new EditText(this);
        input.setSingleLine(true);input.setText(topic.title);input.setSelection(input.length());
        new AlertDialog.Builder(this).setTitle("重命名话题").setView(input)
            .setNegativeButton("取消",null)
            .setPositiveButton("保存",(d,w)->{
                manager.renameTopic(workspaceId,topic.id,input.getText().toString());
                updateHeader();showTopicList();
            }).show();
    }

    private static String ago(long time){
        long distance=Math.max(0,System.currentTimeMillis()-time);
        if(distance<60_000L)return "刚刚";
        if(distance<3_600_000L)return (distance/60_000L)+" 分钟前";
        if(distance<86_400_000L)return (distance/3_600_000L)+" 小时前";
        return (distance/86_400_000L)+" 天前";
    }

    private static String messageTime(long time){
        if(time<=0)return "";
        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        java.time.LocalDateTime at=java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(time),zone);
        java.time.LocalDate today=java.time.LocalDate.now(zone),day=at.toLocalDate();
        String clock=at.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        if(day.equals(today))return clock;
        if(day.equals(today.minusDays(1)))return "昨天 "+clock;
        if(day.getYear()==today.getYear())return day.getMonthValue()+"月"+day.getDayOfMonth()+"日 "+clock;
        return day.getYear()+"年"+day.getMonthValue()+"月"+day.getDayOfMonth()+"日 "+clock;
    }

    @SuppressWarnings("deprecation")
    private void chooseImages(){
        if(!canAddPhoto())return;
        Intent i=new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try{startActivityForResult(i,PICK_IMAGES);}
        catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"未找到系统图片选择器",Toast.LENGTH_SHORT).show();}
    }
    private Button mediaButton(String label,Runnable action){
        Button b=button(label,Color.TRANSPARENT,TEAL);b.setTextSize(13);b.setPadding(dp(8),0,dp(8),0);
        b.setMinimumWidth(dp(48));b.setOnClickListener(v->action.run());return b;
    }
    private boolean canAddPhoto(){return synced&&!busy&&!importingImages&&cameraPhoto==null&&photos.size()<MAX_IMAGES&&"idle".equals(phase);}
    @SuppressWarnings("deprecation")
    private void capturePhoto(){
        if(!canAddPhoto())return;
        try{
            cameraPhoto=ChatCameraProvider.allocate(this);
            Intent capture=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,cameraPhoto);
            capture.setClipData(ClipData.newRawUri("capture",cameraPhoto));capture.addFlags(CAMERA_GRANTS);
            startActivityForResult(capture,TAKE_PHOTO);
        }catch(IOException|RuntimeException e){
            if(cameraPhoto!=null){ChatCameraProvider.discard(this,cameraPhoto);cameraPhoto=null;}
            Toast.makeText(this,"无法打开系统相机",Toast.LENGTH_SHORT).show();
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(apkInstaller!=null&&apkInstaller.activityResult(request))return;
        if(request==SAVE_ATTACHMENT){finishSave(result,data);return;}
        if(request==TAKE_PHOTO){
            Uri output=cameraPhoto;cameraPhoto=null;
            if(output!=null){
                revokeUriPermission(output,CAMERA_GRANTS);
                if(result==RESULT_OK)importPhotos(java.util.Collections.singletonList(output),output);
                else ChatCameraProvider.discard(this,output);
            }
            return;
        }
        if(request!=PICK_IMAGES||result!=RESULT_OK||data==null)return;
        LinkedHashSet<Uri> selected=new LinkedHashSet<>();
        if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++){
            Uri uri=data.getClipData().getItemAt(i).getUri();if(uri!=null&&"content".equals(uri.getScheme()))selected.add(uri);
        }
        Uri single=data.getData();if(single!=null&&"content".equals(single.getScheme()))selected.add(single);
        if(!selected.isEmpty())importPhotos(selected,null);
    }
    private void importPhotos(java.util.Collection<Uri> selected,Uri capture){
        int room=MAX_IMAGES-photos.size();
        importingImages=true;draw();
        imageIo.execute(()->{
            List<ChatPhoto> added=new ArrayList<>();boolean failed=false;
            int read=0;
            for(Uri uri:selected){
                if(read++>=room)break;
                try{added.add(readPhoto(uri));}catch(IOException|RuntimeException e){failed=true;}
            }
            if(capture!=null)ChatCameraProvider.discard(this,capture);
            final boolean hadErrors=failed;
            handler.post(()->{
                if(isDestroyed())return;
                importingImages=false;photos.addAll(added);drawPhotos();draw();
                if(hadErrors||selected.size()>room)Toast.makeText(this,hadErrors?"有图片无法读取或过大":"最多可添加 4 张图片",Toast.LENGTH_SHORT).show();
            });
        });
    }
    private ChatPhoto readPhoto(Uri uri)throws IOException{
        Bitmap bitmap;
        if(Build.VERSION.SDK_INT>=28){
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight(),edge=Math.max(w,h);
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                if(edge>MAX_IMAGE_EDGE)decoder.setTargetSize(Math.max(1,(int)((long)w*MAX_IMAGE_EDGE/edge)),Math.max(1,(int)((long)h*MAX_IMAGE_EDGE/edge)));
            });
        }else{
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
            int edge=Math.max(options.outWidth,options.outHeight);
            if(edge<=0)throw new IOException();
            options.inJustDecodeBounds=false;options.inSampleSize=1;
            while(edge/options.inSampleSize>MAX_IMAGE_EDGE)options.inSampleSize*=2;
            try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,options);}
        }
        if(bitmap==null)throw new IOException();
        try(ByteArrayOutputStream output=new ByteArrayOutputStream()){
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,88,output)||output.size()>MAX_IMAGE_BYTES)throw new IOException();
            int w=bitmap.getWidth(), h=bitmap.getHeight(), edge=Math.max(w,h);
            Bitmap thumb=edge<=240?bitmap:Bitmap.createScaledBitmap(bitmap,Math.max(1,w*240/edge),Math.max(1,h*240/edge),true);
            return new ChatPhoto(output.toByteArray(),thumb);
        }
    }
    private void drawPhotos(){
        thumbnails.removeAllViews();
        for(ChatPhoto photo:photos){
            FrameLayout tile=new FrameLayout(this);
            tile.setBackground(surface(PAPER,12,LINE));tile.setClipToOutline(true);
            ImageView preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_CROP);preview.setImageBitmap(photo.preview);
            tile.addView(preview,new FrameLayout.LayoutParams(-1,-1));
            TextView remove=text("×",18,Color.WHITE,true);remove.setGravity(Gravity.CENTER);remove.setBackground(surface(0xD9182D28,12,0));
            remove.setContentDescription("移除这张图片");remove.setOnClickListener(v->{if(!busy&&!importingImages){photos.remove(photo);drawPhotos();draw();}});
            FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.TOP|Gravity.END);
            corner.topMargin=dp(3);corner.setMarginEnd(dp(3));tile.addView(remove,corner);
            LinearLayout.LayoutParams tileSize=new LinearLayout.LayoutParams(dp(76),dp(68));tileSize.setMarginEnd(dp(7));tileSize.bottomMargin=dp(5);
            thumbnails.addView(tile,tileSize);
        }
    }

    private void submit(String value,boolean option){
        if(control==null||busy||importingImages||!synced||(value.isEmpty()&&(question!=null||photos.isEmpty()))||(!"idle".equals(phase)&&question==null))return;
        JSONObject body=object("text",value);
        final boolean ask=question==null;
        if(question!=null){
            put(body,"revision",question.optString("revision"));
            if(option)put(body,"display","option");
        }else put(body,"reuse",model!=null&&model.optBoolean("can_reuse"));
        if(ask&&manager!=null&&manager.isDraft(workspaceId,topicId)){
            String title=value;
            if(title.isEmpty())title=photos.isEmpty()?"新话题":"图片";
            manager.commitTopic(workspaceId,topicId,title);
        }
        final String draft=composer.getText().toString();
        final List<byte[]> imageParts=new ArrayList<>();
        if(ask)for(ChatPhoto photo:photos)imageParts.add(photo.jpeg);
        final String sentWorkspace=workspaceId, sentTopic=topicId;
        control.write(ask?"ask":"answer",body,imageParts,(failure,changed)->{
            if(sentWorkspace.equals(workspaceId)&&sentTopic.equals(topicId)&&(failure.isEmpty()||changed)){
                if(composer.getText().toString().equals(draft))composer.setText("");
                if(!imageParts.isEmpty()){photos.clear();drawPhotos();}
            }
            syncState();updateHeader();draw();
        });
    }
    private JSONObject object(String name,Object value){JSONObject o=new JSONObject();put(o,name,value);return o;}
    private void put(JSONObject o,String name,Object value){try{o.put(name,value);}catch(org.json.JSONException e){throw new IllegalArgumentException(e);}}

    private String history(){JSONArray h=model==null?null:model.optJSONArray("history");return h==null?"[]":h.toString();}
    private void requestNotifyPermission(){
        if(Build.VERSION.SDK_INT<33)return;
        if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)return;
        SharedPreferences prefs=getSharedPreferences(CHANNEL_PREFS,MODE_PRIVATE);
        if(prefs.getBoolean("asked",false))return;
        prefs.edit().putBoolean("asked",true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY_PERMISSION);
    }
    private void draw(){
        phase=model==null?"idle":model.optString("phase","idle");
        turn=model==null?"":model.optString("turn","");question=model==null?null:model.optJSONObject("question");
        updateHeader();
        boolean configured=manager!=null&&control!=null;
        boolean ready=configured&&synced&&!busy;
        refresh.setVisibility(configured?View.VISIBLE:View.GONE);settings.setVisibility(manager!=null?View.VISIBLE:View.GONE);
        downloadsButton.setVisibility(manager!=null?View.VISIBLE:View.GONE);
        settings.setEnabled(!busy&&!importingImages);refresh.setEnabled(!busy);
        settings.setAlpha(busy?.5f:1f);refresh.setAlpha(busy?.5f:1f);
        String attachmentError=model==null?"":model.optString("attachment_error","");
        String hint;
        if(importingImages)hint="正在读取图片草稿…";
        else if(writing)hint=photos.isEmpty()?"正在提交到飞书…":"正在上传图片并发送…";
        else if(!error.isEmpty())hint=error;
        else if(manager==null)hint="未配置  ·  填写飞书机器人信息后使用";
        else if(control==null)hint="话题读取失败  ·  请重新选择工作区";
        else if(!synced)hint="正在连接飞书 OpenAPI…";
        else if("needs_input".equals(phase))hint="等待你补充信息";
        else if("send_uncertain".equals(phase))hint="发送未确认  ·  请先检查飞书";
        else if("answer_uncertain".equals(phase))hint="答案未确认  ·  正在补收原任务";
        else if("running".equals(phase))hint="已交给 DSH  ·  等待结果";
        else if(!attachmentError.isEmpty())hint=attachmentError;
        else hint="已连接  ·  飞书 → DSH";
        status.setText(hint);
        panel.setVisibility(model==null?View.GONE:View.VISIBLE);
        boolean canReuse=model!=null&&model.optBoolean("can_reuse");
        boolean otherRoot=false;
        if(manager!=null)for(TopicStore.Topic topic:manager.topics(workspaceId))
            if(!topic.id.equals(topicId)&&!topic.root.isEmpty()){otherRoot=true;break;}
        sessionMode.setVisibility(manager!=null?View.VISIBLE:View.GONE);
        newSession.setSelected(!canReuse);newSession.setEnabled(manager!=null&&!importingImages);
        newSession.setTextColor(!canReuse?TEAL:MUTED);
        continueSession.setSelected(canReuse);
        continueSession.setEnabled(manager!=null&&(canReuse||otherRoot));
        continueSession.setTextColor(canReuse?TEAL:(otherRoot?MUTED:0xFF778680));
        topicMenu.setEnabled(manager!=null);
        composer.setHint(question!=null?"输入你的补充答案…":"idle".equals(phase)?"记一件事，或问一个问题…":"等待这轮结束…");
        composer.setEnabled(configured&&!writing&&(question!=null||"idle".equals(phase)));
        boolean photoActions=canAddPhoto();
        for(Button media:new Button[]{takePhoto,pickImages}){
            media.setVisibility(question==null?View.VISIBLE:View.GONE);
            media.setEnabled(photoActions);media.setAlpha(photoActions?1f:.5f);
        }
        imageDrafts.setVisibility(question==null&&!photos.isEmpty()?View.VISIBLE:View.GONE);
        send.setText(question!=null?"提交答案":"发送");updateSendButton();
        focusComposerOnEntry();

        String revision=question==null?"":question.optString("revision");
        String historyKey=chatContentWidth()+"\n"+(config==null?"":config.identity())+":"+topicId+"\n"+history();
        String content=historyKey+"\n"+phase+"\n"+revision+"\n"+(model!=null)+"\n"+ready+"\n"+busy;
        if(content.equals(rendered))return;
        boolean latest=rendered.isEmpty()||scroll.getChildAt(0).getHeight()-scroll.getHeight()-scroll.getScrollY()<dp(70);
        rendered=content;
        if(!historyKey.equals(renderedHistory)){
            renderedHistory=historyKey;messages.removeAllViews();
            JSONArray list=model==null?null:model.optJSONArray("history");
            if(list==null||list.length()==0)emptyState();
            if(list!=null)for(int i=0;i<list.length();i++){
                JSONObject item=list.optJSONObject(i);if(item!=null)bubble(item);
            }
        }
        pending.removeAllViews();
        if(question!=null)questionCard(ready);
        else if(!"idle".equals(phase))waitingCard(!busy);
        if(latest)scrollToBottom();
    }

    private void scrollToBottom(){
        scroll.post(()->scroll.scrollTo(0,Math.max(0,scroll.getChildAt(0).getHeight()+scroll.getPaddingTop()+scroll.getPaddingBottom()-scroll.getHeight())));
    }

    private void updateSendButton(){
        boolean hasContent=!composer.getText().toString().trim().isEmpty()||(question==null&&!photos.isEmpty());
        send.setEnabled(synced&&!busy&&composer.isEnabled()&&!importingImages&&hasContent);
    }

    private void emptyState(){
        LinearLayout card=column();card.setPadding(dp(19),dp(19),dp(19),dp(19));card.setBackground(surface(MINT,21,0));
        card.addView(text("记录收件箱",12,TEAL,true));gap(card,8);
        card.addView(text("随手写，交给工作区",20,INK,true));gap(card,8);
        card.addView(text("记一笔体重、留个待办，或直接问。DSH 按工作区的规则处理，需要时会回来问你。",14,MUTED,false));
        if(manager==null){gap(card,12);Button b=button("配置飞书直连",TEAL,Color.WHITE);b.setOnClickListener(v->configure());card.addView(b);}
        messages.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(messages,13);
    }
    private void bubble(JSONObject item){
        String role=item.optString("role"),value=item.optString("text");
        if("mode".equals(role)){
            String when=messageTime(item.optLong("time",0));
            TextView marker=text(when.isEmpty()?value:value+" · "+when,11,MUTED,true);
            marker.setGravity(Gravity.CENTER);marker.setPadding(0,dp(8),0,dp(8));messages.addView(marker);return;
        }
        boolean inquiry="question".equals(role), attachment="attachment".equals(role);
        boolean mine=attachment?"user".equals(item.optString("from")):!inquiry&&!"assistant".equals(role);
        LinearLayout card=column();card.setBackground(surface(mine?MINT:Color.WHITE,18,mine?0:LINE));
        card.setPadding(dp(13),dp(10),dp(13),dp(10));
        String label=attachment?(mine?"飞书附件":"DSH 附件"):mine?("answer".equals(role)?"你的补充":"你的记录"):inquiry?"DSH 追问":"DSH";
        LinearLayout head=row();head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text(label,11,TEAL,true));
        String when=messageTime(item.optLong("time",0));
        if(!when.isEmpty()){
            head.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
            head.addView(text(when,11,MUTED,false));
        }
        card.addView(head);gap(card,5);
        boolean hasText=!value.isEmpty();
        if(hasText){
            if(mine){TextView b=text(value,16,INK,false);b.setTextIsSelectable(true);card.addView(b);}
            else ChatMarkdownRenderer.render(this,card,value,INK,MUTED,TEAL,chatContentWidth());
        }
        if(item.optInt("images")>0){if(hasText)gap(card,8);sentPhotos(card,item);hasText=true;}
        attachmentViews(card,item,hasText);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);
        if(mine)lp.leftMargin=dp(42);else lp.rightMargin=dp(16);messages.addView(card,lp);
    }
    private void sentPhotos(LinearLayout card,JSONObject item){
        JSONArray names=item.optJSONArray("photos");
        int shown=photoStrip(card,names,"发送的图片","");
        if(shown<item.optInt("images"))
            card.addView(text(shown==0?"图片 × "+item.optInt("images"):"部分图片未保存在本机",13,MUTED,false));
    }
    private int photoStrip(LinearLayout card,JSONArray names,String label,String emptyMessage){
        if(names==null||names.length()==0)return 0;
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout images=row();strip.addView(images);
        FeishuChat store=control==null?null:control.client();
        for(int i=0;store!=null&&i<names.length();i++){
            File file=store.photoFile(names.optString(i));if(file==null||!file.isFile())continue;
            ImageView preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.setBackground(surface(PAPER,12,LINE));preview.setClipToOutline(true);
            preview.setImageResource(android.R.drawable.ic_menu_gallery);
            preview.setContentDescription("查看第 "+(i+1)+" 张图片");
            preview.setOnClickListener(v->openPhoto(file,label));preview.setFocusable(true);
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(84),dp(84));size.setMarginEnd(dp(6));images.addView(preview,size);
            previewIo.execute(()->{
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(file.getPath(),bounds);
                int edge=Math.max(bounds.outWidth,bounds.outHeight);
                BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;
                while(edge/options.inSampleSize>384)options.inSampleSize*=2;
                Bitmap bitmap=BitmapFactory.decodeFile(file.getPath(),options);
                if(bitmap!=null)handler.post(()->{if(!isDestroyed())preview.setImageBitmap(bitmap);});
            });
        }
        if(images.getChildCount()>0)card.addView(strip,new LinearLayout.LayoutParams(-1,-2));
        if(images.getChildCount()==0&&!emptyMessage.isEmpty())card.addView(text(emptyMessage,13,MUTED,false));
        return images.getChildCount();
    }
    private void attachmentViews(LinearLayout card,JSONObject item,boolean hasContent){
        JSONArray all=item.optJSONArray("attachments");if(all==null||all.length()==0)return;
        JSONArray images=new JSONArray();ArrayList<JSONObject> files=new ArrayList<>();
        for(int i=0;i<all.length();i++){
            JSONObject attachment=all.optJSONObject(i);if(attachment==null)continue;
            if("image".equals(attachment.optString("kind")))images.put(attachment.optString("file"));
            else files.add(attachment);
        }
        if(images.length()>0){
            if(hasContent)gap(card,8);
            photoStrip(card,images,"图片","");hasContent=true;
        }
        for(JSONObject file:files){
            if(hasContent)gap(card,6);
            fileRow(card,file);hasContent=true;
        }
    }
    private void fileRow(LinearLayout card,JSONObject attachment){
        String name=attachment.optString("name","文件");
        LinearLayout line=row();line.setPadding(dp(10),dp(8),dp(10),dp(8));line.setBackground(surface(PAPER,12,LINE));
        TextView badge=text("文件",11,TEAL,true);badge.setGravity(Gravity.CENTER);
        badge.setBackground(surface(MINT,8,0));badge.setPadding(dp(7),dp(4),dp(7),dp(4));line.addView(badge);
        LinearLayout texts=column();texts.setPadding(dp(9),0,0,0);
        texts.addView(text(name,14,INK,true));
        texts.addView(text(fileSize(attachment.optLong("size"))+" · 点击打开",11,MUTED,false));
        line.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        File local=control==null?null:control.client().attachmentFile(attachment);
        boolean apk=name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
        TextView save=text(apk?"安装":"保存",12,TEAL,true);save.setGravity(Gravity.CENTER);
        save.setBackground(surface(MINT,8,0));save.setPadding(dp(9),dp(5),dp(9),dp(5));
        save.setOnClickListener(v->{if(local!=null)saveAttachment(local,name,fileMime(name));});
        line.addView(save,new LinearLayout.LayoutParams(-2,-2));
        line.setOnClickListener(v->openAttachment(attachment));
        card.addView(line,new LinearLayout.LayoutParams(-1,-2));
    }
    private static String fileSize(long bytes){
        if(bytes<1024)return bytes+" B";
        if(bytes<1024*1024)return String.format(java.util.Locale.getDefault(),"%.1f KB",bytes/1024.0);
        return String.format(java.util.Locale.getDefault(),"%.1f MB",bytes/1048576.0);
    }
    private void openAttachment(JSONObject attachment){
        File file=control==null?null:control.client().attachmentFile(attachment);
        if(file==null){Toast.makeText(this,"本机没有这个附件，请补收后再试",Toast.LENGTH_SHORT).show();return;}
        Uri uri=ChatFileProvider.uri(this,file);
        String name=attachment.optString("name"),mime=fileMime(name);
        Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime==null?"application/octet-stream":mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{
            Intent chooser=Intent.createChooser(intent,"打开文件");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        }catch(android.content.ActivityNotFoundException e){
            Toast.makeText(this,"没有可以打开这个文件的应用",Toast.LENGTH_SHORT).show();
        }
    }
    private void openPhoto(File file,String label){
        Dialog viewer=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout frame=column();frame.setBackgroundColor(0xFF101914);
        LinearLayout bar=row();bar.setPadding(dp(16),0,dp(8),0);
        bar.addView(text(label,15,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        Button save=button("保存",Color.TRANSPARENT,Color.WHITE);
        save.setOnClickListener(v->saveAttachment(file,photoSaveName(label),"image/jpeg"));bar.addView(save);
        Button close=button("关闭",Color.TRANSPARENT,Color.WHITE);close.setOnClickListener(v->viewer.dismiss());bar.addView(close);frame.addView(bar);
        ImageView photo=new ImageView(this);photo.setContentDescription("图片预览");photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(photo,new LinearLayout.LayoutParams(-1,0,1));viewer.setContentView(frame);viewer.show();
        previewIo.execute(()->{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(file.getPath(),bounds);
            int edge=Math.max(bounds.outWidth,bounds.outHeight),sample=1;
            while(edge/sample>2048)sample*=2;
            BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
            Bitmap bitmap=BitmapFactory.decodeFile(file.getPath(),options);
            handler.post(()->{
                if(isDestroyed()||!viewer.isShowing())return;
                if(bitmap!=null)photo.setImageBitmap(bitmap);
                else{viewer.dismiss();Toast.makeText(this,"本机图片无法打开",Toast.LENGTH_SHORT).show();}
            });
        });
    }
    private static String fileMime(String name){
        int dot=name==null?-1:name.lastIndexOf('.');
        String extension=dot>=0?name.substring(dot+1).toLowerCase():"";
        String mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return mime==null?"application/octet-stream":mime;
    }
    private static String photoSaveName(String label){
        return ("发送的图片".equals(label)?"聊天图片":"飞书图片")+"-"+System.currentTimeMillis()+".jpg";
    }
    private void saveAttachment(File file,String name,String mime){
        if(file==null||!file.isFile()){Toast.makeText(this,"本机没有这个附件",Toast.LENGTH_SHORT).show();return;}
        String safeName=DownloadPolicy.safeName(name);
        if(DownloadStorage.available()){saveToDownloads(file,safeName,mime);return;}
        // Android 9 及以下没有免权限的公共下载目录，只能让用户选一次位置。
        pendingSaveFile=file;pendingSaveName=safeName;pendingSaveMime=mime;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            .setType(mime).putExtra(Intent.EXTRA_TITLE,safeName);
        try{startActivityForResult(intent,SAVE_ATTACHMENT);}
        catch(android.content.ActivityNotFoundException e){
            pendingSaveFile=null;pendingSaveName=null;pendingSaveMime=null;
            Toast.makeText(this,"设备没有可用的文件保存器",Toast.LENGTH_SHORT).show();
        }
    }
    /** 聊天附件直接写进公共「下载/DSH」，不再弹系统另存为。 */
    private void saveToDownloads(File file,String name,String mime){
        Toast.makeText(this,"正在保存到「"+DownloadStorage.label()+"」",Toast.LENGTH_SHORT).show();
        imageIo.execute(()->{
            DownloadHistory history=DownloadHistory.shared(this);
            String id=history.add(name,mime,file.length());
            history.progress(id,DownloadRecord.State.DOWNLOADING,0,file.length(),0);
            Uri uri=null;
            try{
                DownloadStorage.Target target=DownloadStorage.create(getContentResolver(),name,mime);
                uri=target.uri;
                history.destination(id,uri.toString(),target.name);
                long copied=0;
                try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException();
                    byte[] buffer=new byte[65536];int count;
                    while((count=in.read(buffer))!=-1){out.write(buffer,0,count);copied+=count;}
                }
                DownloadStorage.publish(getContentResolver(),uri);
                history.finish(id,DownloadRecord.State.COMPLETED,"",copied);
                handler.post(()->{if(!isDestroyed())showSavedDialog(id);});
            }catch(Exception e){
                if(uri!=null)DownloadStorage.discard(getContentResolver(),uri);
                history.finish(id,DownloadRecord.State.FAILED,"保存失败，请检查存储空间",0);
                handler.post(()->{if(!isDestroyed())Toast.makeText(this,"保存失败，请检查存储空间",Toast.LENGTH_SHORT).show();});
            }
        });
    }
    private void showSavedDialog(String id){
        DownloadRecord record=DownloadHistory.shared(this).get(id);
        if(record==null)return;
        DownloadResultDialog.show(this,record.name,record.isApk(),DownloadStorage.label(),
            ()->openDownload(id,true),()->installDownload(id));
    }
    private void installDownload(String id){
        DownloadRecord record=DownloadHistory.shared(this).get(id);
        if(record==null||!record.canOpen()){Toast.makeText(this,"文件已移动或删除",Toast.LENGTH_SHORT).show();return;}
        ApkInstaller installer=apkInstaller();
        installer.install(id,Uri.parse(record.destination));
    }
    private ApkInstaller apkInstaller(){
        if(apkInstaller==null)apkInstaller=new ApkInstaller(this,
            message->Toast.makeText(this,message,Toast.LENGTH_LONG).show(),this::installDownload);
        return apkInstaller;
    }
    private void finishSave(int result,Intent data){
        File file=pendingSaveFile;String name=pendingSaveName,mime=pendingSaveMime;
        pendingSaveFile=null;pendingSaveName=null;pendingSaveMime=null;
        if(file==null||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri destination=data.getData();
        try{getContentResolver().takePersistableUriPermission(destination,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
        DownloadHistory history=DownloadHistory.shared(this);
        String id=history.add(name,mime,file.length());
        history.destination(id,destination.toString(),null);
        history.progress(id,DownloadRecord.State.DOWNLOADING,0,file.length(),0);
        imageIo.execute(()->{
            long copied=0;boolean failed=false;
            try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(destination,"wt")){
                if(out==null)throw new IOException();
                byte[] buffer=new byte[65536];int count;
                while((count=in.read(buffer))!=-1){out.write(buffer,0,count);copied+=count;}
            }catch(Exception e){failed=true;}
            final boolean error=failed;final long bytes=copied;
            handler.post(()->{
                if(error){
                    history.finish(id,DownloadRecord.State.FAILED,"保存失败，请检查目标位置",bytes);
                    Toast.makeText(this,"保存失败，请检查目标位置",Toast.LENGTH_SHORT).show();
                }else{
                    history.finish(id,DownloadRecord.State.COMPLETED,"",bytes);
                    Toast.makeText(this,"已保存，可在「下载」中查看",Toast.LENGTH_SHORT).show();
                }
            });
        });
    }
    private void showDownloads(){
        if(downloadManager!=null)downloadManager.close();
        downloadManager=new DownloadManagerDialog(this,DownloadHistory.shared(this),
            id->Toast.makeText(this,"下载任务请在 Agent 入口的下载管理里取消",Toast.LENGTH_SHORT).show(),
            this::openDownload,id->{});
        downloadManager.show();
    }
    private void openDownload(String id,boolean share){
        DownloadRecord record=DownloadHistory.shared(this).get(id);
        if(record==null||!record.canOpen()){Toast.makeText(this,"文件已移动或删除",Toast.LENGTH_SHORT).show();return;}
        Uri uri=Uri.parse(record.destination);
        String mime=record.mime;
        if("application/octet-stream".equals(mime))mime=fileMime(record.name);
        Intent action=(share?new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri)
            :new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime));
        action.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        action.setClipData(ClipData.newRawUri("下载文件",uri));
        try{startActivity(Intent.createChooser(action,share?"分享文件":"打开文件"));}
        catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"没有可用的应用打开这个文件",Toast.LENGTH_SHORT).show();}
    }
    private void questionCard(boolean ready){
        LinearLayout card=column();card.setBackground(surface(WARM,19,0));card.setPadding(dp(14),dp(13),dp(14),dp(12));pending.addView(card);
        int total=question.optInt("question_total");
        card.addView(text(total>0?"需要你确认  ·  "+question.optInt("question_index")+" / "+total:"需要你确认",12,TEAL,true));gap(card,5);
        String heading=question.optString("heading","");String detail=question.optString("question","");
        if(!heading.isEmpty())ChatMarkdownRenderer.render(this,card,heading,INK,MUTED,TEAL,chatContentWidth());
        if(!detail.isEmpty()&&!detail.equals(heading))ChatMarkdownRenderer.render(this,card,detail,INK,MUTED,TEAL,chatContentWidth());
        JSONArray options=question.optJSONArray("options");
        if(options!=null)for(int i=0;i<options.length();i++){
            JSONObject option=options.optJSONObject(i);if(option==null)continue;
            String index=option.optString("index");gap(card,5);
            Button b=button(index+"  ·  "+option.optString("label"),Color.WHITE,INK);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            b.setEnabled(ready);b.setAlpha(ready?1f:.6f);b.setOnClickListener(v->submit(index,true));card.addView(b,new LinearLayout.LayoutParams(-1,-2));
        }
        gap(card,8);card.addView(text("点选答案，或在下方输入文字。",12,MUTED,false));
    }
    private void waitingCard(boolean ready){
        LinearLayout r=row();
        String label="running".equals(phase)?"DSH 正在处理…":"send_uncertain".equals(phase)?"还未确认消息已送达":"还未确认答案已送达";
        r.addView(text(label,13,MUTED,true),new LinearLayout.LayoutParams(0,-2,1));
        Button stop=button("结束跟踪",Color.TRANSPARENT,TEAL);stop.setEnabled(ready);stop.setAlpha(ready?1f:.55f);
        String expectedTurn=turn, expectedPhase=phase;
        stop.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("结束跟踪这轮任务？")
            .setMessage("不会取消 DSH 正在执行的任务。请先在飞书核对结果；不确定是否已送达时，不要重复发送。")
            .setNegativeButton("继续等待",null).setPositiveButton("结束跟踪",(d,w)->{
                JSONObject body=object("turn",expectedTurn);put(body,"phase",expectedPhase);
                if(control!=null)control.write("abandon",body,new ArrayList<>(),(f,c)->{syncState();draw();});
            }).show());r.addView(stop);pending.addView(r);
    }
}
