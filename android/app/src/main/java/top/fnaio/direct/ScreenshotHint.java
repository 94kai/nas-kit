package top.fnaio.direct;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 顶部居中的截图提示卡：竖版缩略图 + 「添加到附件」「忽略」，底边进度线 10 秒流尽自动收起；
 * 与悬浮球无关，上滑可提前收起。点「添加到附件」进入上传中，成功后变成绿色成功态并自动淡出，
 * 失败保留卡片可重试。颜色跟随系统深色模式。
 */
final class ScreenshotHint extends FrameLayout {
    interface Listener {
        void onAdd(ScreenshotWatcher.Shot shot);
        void onIgnore(ScreenshotWatcher.Shot shot);
    }

    private static final long AUTO_DISMISS_MS = 10_000, DONE_DISMISS_MS = 1500;
    private static final int IDLE = 0, SHOWN = 1, ADDING = 2, DONE = 3;
    private static final int BLUE = Color.rgb(77, 107, 254);

    private final Listener listener;
    private final int surface, titleColor, subColor, pillColor, rippleColor, green, danger;
    private final float slop;
    private final FrameLayout card;
    private final LinearLayout body;
    private final View track, progress;
    private final Runnable autoDismiss = this::ignore, doneDismiss = () -> dismiss(false);
    private ScreenshotWatcher.Shot shot;
    private Bitmap bitmap;
    private TextView subtitle, addButton;
    private int state = IDLE;
    private float downY;
    private boolean dragging;

    ScreenshotHint(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        boolean night = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        surface = night ? Color.rgb(31, 32, 38) : Color.WHITE;
        titleColor = night ? Color.rgb(236, 232, 237) : Color.rgb(28, 27, 31);
        subColor = night ? Color.rgb(179, 173, 185) : Color.rgb(95, 90, 102);
        pillColor = night ? Color.rgb(43, 46, 54) : Color.rgb(236, 238, 242);
        rippleColor = Color.argb(28, 77, 107, 254);
        green = night ? Color.rgb(61, 190, 122) : Color.rgb(23, 138, 76);
        danger = night ? Color.rgb(255, 138, 128) : Color.rgb(200, 56, 44);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClipChildren(false);
        setVisibility(GONE);
        card = new FrameLayout(context);
        card.setClipToOutline(true);
        card.setElevation(dp(6));
        card.setBackground(rounded(surface, 20));
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(14), dp(14), dp(12));
        card.addView(body, new LayoutParams(-1, -2));
        track = new View(context);
        track.setBackground(rounded(pillColor, 1));
        card.addView(track, new LayoutParams(-1, dp(2), Gravity.BOTTOM));
        progress = new View(context);
        progress.setBackgroundColor(BLUE);
        card.addView(progress, new LayoutParams(-1, dp(2), Gravity.BOTTOM));
        addView(card, new LayoutParams(dp(300), -2));
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private float dpf(float value) { return value * getResources().getDisplayMetrics().density; }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(color); drawable.setCornerRadius(dp(radius)); return drawable;
    }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(getContext()); view.setText(value); view.setTextSize(sp); view.setTextColor(color);
        view.setTypeface(android.graphics.Typeface.DEFAULT, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        view.setSingleLine(true); view.setEllipsize(android.text.TextUtils.TruncateAt.END); view.setIncludeFontPadding(false);
        return view;
    }

    boolean isShowing(long id) { return state != IDLE && shot != null && shot.id == id; }

    /** 显示一张截图的提示；若已有卡片在显示则替换内容并重新滑入。 */
    void show(ScreenshotWatcher.Shot shot, Bitmap thumbnail) {
        this.shot = shot; this.bitmap = thumbnail;
        state = SHOWN;
        renderHint();
        stopProgress(); removeCallbacks(doneDismiss);
        card.animate().cancel();
        setVisibility(VISIBLE);
        card.setAlpha(0f); card.setTranslationY(-dp(160));
        card.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        track.setVisibility(VISIBLE); progress.setVisibility(VISIBLE);
        progress.setPivotX(0f); progress.setScaleX(1f); progress.setAlpha(0.9f);
        progress.animate().scaleX(0f).setDuration(AUTO_DISMISS_MS).setInterpolator(new LinearInterpolator()).start();
        postDelayed(autoDismiss, AUTO_DISMISS_MS);
    }

    private void stopProgress() {
        progress.animate().cancel();
        removeCallbacks(autoDismiss);
    }

    private View thumbnail() {
        FrameLayout wrap = new FrameLayout(getContext());
        ImageView image = new ImageView(getContext());
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageBitmap(bitmap);
        image.setBackground(rounded(pillColor, 8));
        image.setClipToOutline(true);
        wrap.addView(image, new LayoutParams(-1, -1));
        return wrap;
    }

    private void renderHint() {
        body.removeAllViews();
        LinearLayout row = new LinearLayout(getContext()); row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(thumbnail(), new LinearLayout.LayoutParams(dp(40), dp(56)));
        LinearLayout text = new LinearLayout(getContext()); text.setOrientation(LinearLayout.VERTICAL); text.setPadding(dp(12), 0, dp(8), 0);
        text.addView(text("检测到新截图", 15, titleColor, true), new LinearLayout.LayoutParams(-2, -2));
        subtitle = text(relativeTime(), 12, subColor, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-2, -2); subParams.topMargin = dp(3);
        text.addView(subtitle, subParams);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ignore = text("忽略", 12, subColor, false); ignore.setGravity(Gravity.CENTER); ignore.setPadding(dp(10), 0, dp(10), 0);
        ignore.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), rounded(pillColor, 11), rounded(Color.WHITE, 11)));
        ignore.setOnClickListener(v -> ignore());
        row.addView(ignore, new LinearLayout.LayoutParams(-2, dp(22)));
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(getContext()); actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, dp(34)); actionParams.topMargin = dp(10);
        addButton = text("添加到附件", 13, Color.WHITE, true); addButton.setGravity(Gravity.CENTER);
        addButton.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), rounded(BLUE, 17), rounded(Color.WHITE, 17)));
        addButton.setOnClickListener(v -> add());
        actions.addView(addButton, new LinearLayout.LayoutParams(dp(120), -1));
        body.addView(actions, actionParams);
    }

    private String relativeTime() {
        long seconds = Math.max(0, (System.currentTimeMillis() - shot.takenAt) / 1000);
        String when = seconds < 5 ? "刚刚" : seconds < 60 ? seconds + " 秒前" : "1 分钟前";
        return when + " · 添加到当前会话的附件区";
    }

    private void add() {
        if (state != SHOWN) return;
        state = ADDING;
        stopProgress();
        addButton.setText("添加中…"); addButton.setEnabled(false); addButton.setAlpha(0.75f);
        listener.onAdd(shot);
    }

    /** 上传成功：变成绿色成功态，1.5 秒后自动淡出。 */
    void success() {
        if (state != ADDING) return;
        state = DONE;
        stopProgress();
        track.setVisibility(GONE); progress.setVisibility(GONE);
        renderDone();
        removeCallbacks(doneDismiss); postDelayed(doneDismiss, DONE_DISMISS_MS);
    }

    /** 上传失败：恢复按钮，可重试；不再自动收起，交给用户决定。 */
    void failure() {
        if (state != ADDING) return;
        state = SHOWN;
        addButton.setText("添加到附件"); addButton.setEnabled(true); addButton.setAlpha(1f);
        subtitle.setText("发送失败，点「添加到附件」重试"); subtitle.setTextColor(danger);
    }

    private void renderDone() {
        body.removeAllViews();
        LinearLayout row = new LinearLayout(getContext()); row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout wrap = (FrameLayout) thumbnail();
        wrap.addView(new CheckBadge(), new LayoutParams(dp(16), dp(16), Gravity.END | Gravity.BOTTOM));
        row.addView(wrap, new LinearLayout.LayoutParams(dp(40), dp(56)));
        LinearLayout text = new LinearLayout(getContext()); text.setOrientation(LinearLayout.VERTICAL); text.setPadding(dp(12), 0, dp(4), 0);
        text.addView(text("已添加到附件区", 15, green, true), new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-2, -2); subParams.topMargin = dp(3);
        text.addView(text("随下一条消息一起发送，可在输入框中移除", 12, subColor, false), subParams);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** 忽略：收起并通知调用方记为已处理。 */
    void ignore() { dismiss(true); }
    /** 收起但不记为已处理（离开页面时用）。 */
    void dismiss() { dismiss(false); }

    private void dismiss(boolean notify) {
        if (state == IDLE) return;
        ScreenshotWatcher.Shot current = shot;
        state = IDLE;
        stopProgress(); removeCallbacks(doneDismiss);
        card.animate().cancel();
        card.animate().alpha(0f).translationY(-dp(40)).setDuration(160)
            .withEndAction(() -> { if (state == IDLE) setVisibility(GONE); card.setTranslationY(0f); }).start();
        if (notify && current != null) listener.onIgnore(current);
    }

    /** 上滑提前收起：超过触摸阈值即拦截，不再交给按钮。 */
    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: downY = event.getRawY(); dragging = false; return false;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && event.getRawY() - downY < -slop) { dragging = true; card.getParent().requestDisallowInterceptTouchEvent(true); }
                return dragging;
            default: return false;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: return true;
            case MotionEvent.ACTION_MOVE:
                float dy = event.getRawY() - downY;
                card.setTranslationY(Math.min(0f, dy * 0.8f));
                card.setAlpha(Math.max(0.3f, 1f + dy / dp(160)));
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging && card.getTranslationY() < -dp(28)) ignore();
                else card.animate().translationY(0f).alpha(1f).setDuration(180).start();
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                card.animate().translationY(0f).alpha(1f).setDuration(180).start();
                return true;
            default: return false;
        }
    }

    /** 缩略图右下角的绿色对勾徽标。 */
    private final class CheckBadge extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        CheckBadge() { super(ScreenshotHint.this.getContext()); }
        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - dp(1);
            paint.setStyle(Paint.Style.FILL); paint.setColor(surface); canvas.drawCircle(cx, cy, r, paint);
            paint.setColor(green); canvas.drawCircle(cx, cy, r - dpf(1.2f), paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dpf(1.6f)); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); paint.setColor(Color.WHITE);
            Path path = new Path(); path.moveTo(cx - dpf(3.2f), cy); path.lineTo(cx - dpf(0.8f), cy + dpf(2.4f)); path.lineTo(cx + dpf(3.6f), cy - dpf(2.6f));
            canvas.drawPath(path, paint);
        }
    }
}
