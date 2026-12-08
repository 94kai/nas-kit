package top.fnaio.direct;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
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
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Personal capture inbox routed to a fixed DSH workspace through Feishu. */
public final class RelayChatActivity extends Activity {
    private static final int INK=0xFF182D28, MUTED=0xFF4F6860, TEAL=0xFF08675A, PAPER=0xFFF3F6F1;
    private static final int MINT=0xFFDFEEE6, WARM=0xFFFFF6E1, LINE=0xFFDCE6DF;
    private static final int PICK_IMAGES=84, TAKE_PHOTO=85, MAX_IMAGES=4, MAX_IMAGE_EDGE=2048;
    private static final int CAMERA_GRANTS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final int MAX_IMAGE_BYTES=6*1024*1024;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService previewIo=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable poll=()->request("state",null,false);
    private String phase="idle", turn="", error="", rendered="", renderedHistory="";
    private FeishuChat client;
    private FeishuChat.Config config;
    private JSONObject model, question;
    private boolean foreground, busy, writing, synced, newSessionOnce, configuring, importingImages;
    private boolean focusOnEntry=true;
    private boolean imeVisible, pinOnImeResize;
    private LinearLayout messages, pending, panel, sessionMode, thumbnails;
    private TextView workspace, status;
    private Button newSession, continueSession, send, settings, refresh, pickImages, takePhoto;
    private Uri cameraPhoto;
    private ScrollView scroll;
    private HorizontalScrollView imageDrafts;
    private EditText composer;
    private final List<ChatPhoto> photos=new ArrayList<>();

    private static final class ChatPhoto {
        final byte[] jpeg;
        final Bitmap preview;
        ChatPhoto(byte[] jpeg,Bitmap preview){this.jpeg=jpeg;this.preview=preview;}
    }

    @Override public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        String capture=bundle==null?null:bundle.getString("camera_photo");
        if(capture!=null)cameraPhoto=Uri.parse(capture);
        try{
            config=FeishuChat.loadConfig(this);
            if(config!=null){client=new FeishuChat(this,config);model=client.snapshot();}
        }catch(Exception e){error="无法读取飞书配置，请重新填写 App Secret。";}
        build();
        draw();
    }
    @Override protected void onResume(){super.onResume();foreground=true;request("state",null,false);}
    @Override protected void onPause(){foreground=false;handler.removeCallbacks(poll);super.onPause();}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(Intent.ACTION_MAIN.equals(intent.getAction())){focusOnEntry=true;focusComposerOnEntry();}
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
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);io.shutdown();previewIo.shutdownNow();super.onDestroy();}

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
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
    private Button sessionOption(String label,boolean reuseThread){
        Button option=button(label,Color.TRANSPARENT,MUTED);
        option.setTextSize(13);option.setSingleLine(true);option.setMinimumWidth(dp(68));
        option.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        option.setPadding(dp(9),0,dp(9),0);
        StateListDrawable fill=new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_selected},surface(MINT,16,0));
        fill.addState(new int[0],surface(Color.TRANSPARENT,16,0));
        option.setBackground(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(0x2208675A),fill,surface(Color.WHITE,16,0)),0,dp(9),0,dp(9)));
        option.setOnClickListener(v->{newSessionOnce=!reuseThread;draw();});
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
        gap(titles,5);workspace=text("随手记录",22,INK,true);workspace.setMaxLines(2);
        workspace.setEllipsize(android.text.TextUtils.TruncateAt.END);titles.addView(workspace);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        refresh=button("补收",Color.TRANSPARENT,TEAL);refresh.setOnClickListener(v->request("state",null,true));header.addView(refresh);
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
        scroll.addView(timeline);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));gap(root,6);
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
        newSession=sessionOption("新会话",false);continueSession=sessionOption("续上次",true);
        sessionMode.addView(newSession,new LinearLayout.LayoutParams(-2,dp(48)));
        sessionMode.addView(continueSession,new LinearLayout.LayoutParams(-2,dp(48)));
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
        if(busy||configuring||importingImages)return;
        configuring=true;
        handler.removeCallbacks(poll);
        LinearLayout form=column();form.setPadding(dp(22),dp(8),dp(22),0);
        form.addView(text("手机直接连接飞书公网，不需要中转地址。App Secret 仅在本机加密保存。",14,MUTED,false));
        FeishuChat.Config old=config;
        EditText app=setting(form,"传话机器人 App ID",old==null?"":old.app,false);app.setHint("cli_…");
        EditText secret=setting(form,"传话机器人 App Secret","",true);secret.setHint(old==null?"填写 App Secret":"App ID 不变时可留空沿用");
        EditText chat=setting(form,"专用群 Chat ID",old==null?"":old.chat,false);chat.setHint("oc_…");
        EditText target=setting(form,"DSH 机器人 App ID",old==null?"":old.target,false);target.setHint("cli_…");
        EditText open=setting(form,"DSH 机器人 Open ID（传话机器人视角）",old==null?"":old.open,false);open.setHint("ou_…");
        EditText name=setting(form,"DSH 机器人名称",old==null?"":old.name,false);
        EditText title=setting(form,"工作区显示名称（可选）",old==null?"":old.workspace,false);
        ScrollView fields=new ScrollView(this);fields.addView(form);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("配置飞书直连").setView(fields)
            .setNegativeButton("取消",null)
            .setPositiveButton("保存并连接",null).create();
        d.setOnDismissListener(di->{configuring=false;schedule();});
        d.setOnShowListener(di->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String entered=value(secret);
            if(entered.isEmpty()&&old!=null&&value(app).equals(old.app))entered=old.secret;
            if(entered.isEmpty()){secret.setError("请填写传话机器人 App Secret");return;}
            try{
                FeishuChat.Config next=new FeishuChat.Config(value(app),entered,value(chat),value(target),value(open),value(name),value(title));
                FeishuChat nextClient=new FeishuChat(this,next);FeishuChat.saveConfig(this,next);
                if(old==null||!old.identity().equals(next.identity())){newSessionOnce=false;composer.setText("");photos.clear();drawPhotos();}
                client=nextClient;config=next;model=client.snapshot();synced=false;error="";
            }catch(IllegalArgumentException e){android.widget.Toast.makeText(this,e.getMessage(),android.widget.Toast.LENGTH_LONG).show();return;}
            catch(Exception e){secret.setError("无法保存加密配置，请检查设备并重试");return;}
            configuring=false;d.dismiss();draw();request("state",null,true);
        }));
        d.show();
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
        io.execute(()->{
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
        if(busy||importingImages||!synced||(value.isEmpty()&&(question!=null||photos.isEmpty()))||(!"idle".equals(phase)&&question==null))return;
        JSONObject body=object("text",value);
        if(question!=null){
            put(body,"revision",question.optString("revision"));
            if(option)put(body,"display","option");
            request("answer",body,true);
        }else{
            put(body,"reuse",reuseSelected());request("ask",body,true);
        }
    }
    private JSONObject object(String name,Object value){JSONObject o=new JSONObject();put(o,name,value);return o;}
    private void put(JSONObject o,String name,Object value){try{o.put(name,value);}catch(org.json.JSONException e){throw new IllegalArgumentException(e);}}

    private void schedule(){
        handler.removeCallbacks(poll);
        if(foreground&&!isDestroyed()&&client!=null&&!configuring&&!busy&&(error.isEmpty()&&!synced||!"idle".equals(phase)&&!"send_uncertain".equals(phase)))
            handler.postDelayed(poll,dpoll());
    }
    private long dpoll(){return error.isEmpty()?3500:7000;}
    private void request(String action,JSONObject payload,boolean manual){
        if(client==null||isDestroyed()||busy||configuring)return;
        boolean write=payload!=null;
        final FeishuChat current=client;
        final String before=history();
        final String draft=composer.getText().toString();
        final List<byte[]> imageParts=new ArrayList<>();
        if("ask".equals(action))for(ChatPhoto photo:photos)imageParts.add(photo.jpeg);
        handler.removeCallbacks(poll);busy=true;
        if(write)writing=true;
        if(manual)error="";
        draw();
        io.execute(()->{
            String problem="";
            try{
                current.run(action,payload,imageParts);
            }catch(FeishuChat.Problem e){problem=e.getMessage();}
            catch(javax.net.ssl.SSLException e){problem="飞书 HTTPS 证书校验失败。";}
            catch(Exception e){problem="未能完成飞书请求，请检查网络或稍后补收。";}
            final JSONObject response=current.snapshot();final String failure=problem;
            handler.post(()->{
                if(isDestroyed())return;
                busy=false;writing=false;model=response;error=failure;
                if(!write)synced=failure.isEmpty();
                if(write&&!"abandon".equals(action)&&(failure.isEmpty()||!before.equals(history()))){
                    if("ask".equals(action))newSessionOnce=false;
                    if(composer.getText().toString().equals(draft))composer.setText("");
                    if(!imageParts.isEmpty()){photos.clear();drawPhotos();}
                }
                draw();schedule();
            });
        });
    }

    private String history(){JSONArray h=model==null?null:model.optJSONArray("history");return h==null?"[]":h.toString();}
    private boolean reuseSelected(){return !newSessionOnce&&model!=null&&model.optBoolean("can_reuse");}
    private void draw(){
        phase=model==null?"idle":model.optString("phase","idle");
        turn=model==null?"":model.optString("turn","");question=model==null?null:model.optJSONObject("question");
        workspace.setText(model==null?"随手记录":model.optString("workspace","随手记录"));
        boolean configured=client!=null;
        boolean ready=configured&&synced&&!busy;
        refresh.setVisibility(configured?View.VISIBLE:View.GONE);settings.setVisibility(configured?View.VISIBLE:View.GONE);
        settings.setEnabled(!busy&&!importingImages);refresh.setEnabled(!busy);
        settings.setAlpha(busy?.5f:1f);refresh.setAlpha(busy?.5f:1f);
        String hint;
        if(importingImages)hint="正在读取图片草稿…";
        else if(writing)hint=photos.isEmpty()?"正在提交到飞书…":"正在上传图片并发送…";
        else if(!error.isEmpty())hint=error;
        else if(client==null)hint="未配置  ·  填写飞书机器人信息后使用";
        else if(!synced)hint="正在连接飞书 OpenAPI…";
        else if("needs_input".equals(phase))hint="等待你补充信息";
        else if("send_uncertain".equals(phase))hint="发送未确认  ·  请先检查飞书";
        else if("answer_uncertain".equals(phase))hint="答案未确认  ·  正在补收原任务";
        else if("running".equals(phase))hint="已交给 DSH  ·  等待结果";
        else hint="已连接  ·  飞书 → DSH";
        status.setText(hint);
        panel.setVisibility(model==null?View.GONE:View.VISIBLE);
        boolean canReuse=model!=null&&model.optBoolean("can_reuse");
        boolean canChoose=ready&&"idle".equals(phase);
        boolean reuse=reuseSelected();
        sessionMode.setVisibility(question==null?View.VISIBLE:View.GONE);
        newSession.setSelected(!reuse);newSession.setEnabled(canChoose);newSession.setTextColor(!reuse?TEAL:MUTED);
        continueSession.setSelected(reuse);continueSession.setEnabled(canChoose&&canReuse);
        continueSession.setTextColor(reuse?TEAL:canReuse?MUTED:0xFF778680);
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
        String historyKey=(config==null?"":config.identity())+"\n"+history();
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
        if(model==null){gap(card,12);Button b=button("配置飞书直连",TEAL,Color.WHITE);b.setOnClickListener(v->configure());card.addView(b);}
        messages.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(messages,13);
    }
    private void bubble(JSONObject item){
        String role=item.optString("role"),value=item.optString("text");
        if("mode".equals(role)){
            TextView marker=text(value,11,MUTED,true);marker.setGravity(Gravity.CENTER);marker.setPadding(0,dp(8),0,dp(8));messages.addView(marker);return;
        }
        boolean inquiry="question".equals(role), mine=!inquiry&&!"assistant".equals(role);
        LinearLayout card=column();card.setBackground(surface(mine?MINT:Color.WHITE,18,mine?0:LINE));
        card.setPadding(dp(13),dp(10),dp(13),dp(10));card.addView(text(mine?("answer".equals(role)?"你的补充":"你的记录"):inquiry?"DSH 追问":"DSH",11,TEAL,true));gap(card,5);
        if(mine){
            if(!value.isEmpty()){TextView b=text(value,16,INK,false);b.setTextIsSelectable(true);card.addView(b);}
            if(item.optInt("images")>0){if(!value.isEmpty())gap(card,8);sentPhotos(card,item);}
        }
        else ChatMarkdownRenderer.render(this,card,value,INK,MUTED,TEAL,Math.max(dp(180),getResources().getDisplayMetrics().widthPixels-dp(70)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);
        if(mine)lp.leftMargin=dp(42);else lp.rightMargin=dp(16);messages.addView(card,lp);
    }
    private void sentPhotos(LinearLayout card,JSONObject item){
        JSONArray names=item.optJSONArray("photos");
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout images=row();strip.addView(images);
        for(int i=0;client!=null&&names!=null&&i<names.length();i++){
            File file=client.photoFile(names.optString(i));if(file==null||!file.isFile())continue;
            ImageView preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.setBackground(surface(PAPER,12,LINE));preview.setClipToOutline(true);
            preview.setImageResource(android.R.drawable.ic_menu_gallery);
            preview.setContentDescription("查看已发送的第 "+(i+1)+" 张图片");
            preview.setOnClickListener(v->openPhoto(file));preview.setFocusable(true);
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
        if(images.getChildCount()<item.optInt("images"))
            card.addView(text(images.getChildCount()==0?"图片 × "+item.optInt("images"):"部分图片未保存在本机",13,MUTED,false));
    }
    private void openPhoto(File file){
        Dialog viewer=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout frame=column();frame.setBackgroundColor(0xFF101914);
        LinearLayout bar=row();bar.setPadding(dp(16),0,dp(8),0);
        bar.addView(text("发送的图片",15,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        Button close=button("关闭",Color.TRANSPARENT,Color.WHITE);close.setOnClickListener(v->viewer.dismiss());bar.addView(close);frame.addView(bar);
        ImageView photo=new ImageView(this);photo.setContentDescription("已发送图片预览");photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(photo,new LinearLayout.LayoutParams(-1,0,1));viewer.setContentView(frame);viewer.show();
        previewIo.execute(()->{
            Bitmap bitmap=BitmapFactory.decodeFile(file.getPath());
            handler.post(()->{
                if(isDestroyed()||!viewer.isShowing())return;
                if(bitmap!=null)photo.setImageBitmap(bitmap);
                else{viewer.dismiss();Toast.makeText(this,"本机图片无法打开",Toast.LENGTH_SHORT).show();}
            });
        });
    }
    private void questionCard(boolean ready){
        LinearLayout card=column();card.setBackground(surface(WARM,19,0));card.setPadding(dp(14),dp(13),dp(14),dp(12));pending.addView(card);
        int total=question.optInt("question_total");
        card.addView(text(total>0?"需要你确认  ·  "+question.optInt("question_index")+" / "+total:"需要你确认",12,TEAL,true));gap(card,5);
        String heading=question.optString("heading","");String detail=question.optString("question","");
        if(!heading.isEmpty())ChatMarkdownRenderer.render(this,card,heading,INK,MUTED,TEAL,dp(500));
        if(!detail.isEmpty()&&!detail.equals(heading))ChatMarkdownRenderer.render(this,card,detail,INK,MUTED,TEAL,dp(500));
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
                JSONObject body=object("turn",expectedTurn);put(body,"phase",expectedPhase);request("abandon",body,true);
            }).show());r.addView(stop);pending.addView(r);
    }
}
