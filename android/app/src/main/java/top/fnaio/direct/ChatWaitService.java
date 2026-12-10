package top.fnaio.direct;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.IBinder;

/**
 * 离开聊天入口、等待这一轮结果时短暂驻留，避免进程被系统冻结导致后台轮询停住。
 * 只显示一条低优先级「正在处理」通知；结果到达或回到 App 就停止。
 */
public final class ChatWaitService extends Service {
    private static final String CHANNEL="chat-wait";
    private static final int ID=6;

    static boolean start(Context context,String status){
        Context app=context.getApplicationContext();
        try{app.startForegroundService(new Intent(app,ChatWaitService.class).putExtra("status",status));return true;}
        catch(RuntimeException ignored){return false;}
    }
    static void stop(Context context){
        Context app=context.getApplicationContext();
        app.stopService(new Intent(app,ChatWaitService.class));
    }
    @SuppressLint({"MissingPermission","NotificationPermission"})
    static void update(Context context,String status){
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if(manager!=null)manager.notify(ID,notification(context,status));
    }
    static Bitmap largeIcon(Context context,int drawable,int color){
        int size=Math.max(96,Math.round(64*context.getResources().getDisplayMetrics().density));
        Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(color);
        canvas.drawCircle(size/2f,size/2f,size/2f,paint);
        Drawable icon=context.getDrawable(drawable);
        if(icon!=null){
            int inset=size/4;
            icon.setBounds(inset,inset,size-inset,size-inset);
            icon.draw(canvas);
        }
        return bitmap;
    }
    private static Notification notification(Context context,String status){
        PendingIntent open=PendingIntent.getActivity(context,0,new Intent(context,RelayChatActivity.class)
                .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(context,CHANNEL)
            .setSmallIcon(R.drawable.ic_notify_wait)
            .setLargeIcon(largeIcon(context,R.drawable.ic_notify_wait,0xFF08675A))
            .setContentTitle("DSH 正在处理")
            .setContentText(status==null||status.isEmpty()?"有结果会通知你":status)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0,0,true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setColor(0xFF08675A);
        // Android 12+ 默认会把「后台启动」的前台服务通知延迟约 10 秒，这里要求立即展示。
        if(android.os.Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }

    @Override public void onCreate(){
        super.onCreate();
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager!=null){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"聊天等待",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("离开聊天入口、等待 DSH 结果期间的常驻提示");
            channel.setShowBadge(false);
            manager.createNotificationChannel(channel);
        }
    }
    @SuppressLint({"MissingPermission","NotificationPermission"})
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        startForeground(ID,notification(this,intent==null?"":intent.getStringExtra("status")));
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
