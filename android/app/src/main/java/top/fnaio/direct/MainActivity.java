package top.fnaio.direct;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<WebView> popups = new ArrayList<>();
    /** 每个入口链接一个常驻 WebView，按最近使用排序，切换回来时直接复用已加载的页面。 */
    private final java.util.LinkedHashMap<String, WebView> pages = new java.util.LinkedHashMap<>(4, 0.75f, true);
    private final java.util.IdentityHashMap<WebView, String> pageEntries = new java.util.IdentityHashMap<>();
    private WebView web;
    private String quoteScript = "";
    private String shiftScript = "";
    private WebDownloads downloads;
    private FrameLayout content;
    private FloatingBall ball;
    private LinearLayout dropdown;
    private AccessRoute route;
    private SharedPreferences preferences;
    private boolean active, destroyed;
    /** 已经上报过「前台」的服务根地址；切换、离开时对它补一次「后台」。 */
    private String presenceBase;
    /** Agent 入口的截图提示卡与监听；按 MediaStore id 记住已处理（添加/忽略/超时）的截图。 */
    private ScreenshotHint shotHint;
    private ScreenshotWatcher shotWatcher;
    private Runnable stopShotWatcher;
    private final java.util.Set<Long> handledShots = new java.util.HashSet<>();
    private long loadingShotId;
    private boolean shotPermissionAsked;
    private boolean menuExpanded, positionReady;
    private long dragGuardUntil;
    private ValueCallback<Uri[]> fileCallback;
    private AlertDialog externalDialog, exitDialog;
    private android.window.OnBackInvokedCallback backCallback;
    private static final int FILE_PICKER = 41;
    private static final int MEDIA_PERMISSION = 43;
    private static final int BALL_DP = 44;
    /** 页面池上限：超出后销毁最久未用的后台页面，切回它时重新加载。 */
    private static final int MAX_PAGES = 3;
    /** Activity 因折叠屏换形态或系统回收而重建时，WebView 历史与当前页面的保存键。 */
    private static final String STATE_WEB = "dsh.web";
    /** 推送/外部链接协议：dshagent://open?session=<会话 ID>[&base=<DSH 地址>]。 */
    private static final String DEEP_LINK_SCHEME = "dshagent";
    private static final Pattern DEEP_LINK_SESSION = Pattern.compile("session-[A-Za-z0-9-]{8,80}");
    /** Jot 提醒深链：jot=1[&jotItem=<条目 ID>]，由 Server酱 的 scopen 按钮传入。 */
    private static final Pattern JOT_ITEM = Pattern.compile("\\d{1,16}");

    // DSH requires JavaScript; no native JS bridge or TLS exceptions.
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        TaskCards.apply(this);
        preferences = getSharedPreferences("endpoint", MODE_PRIVATE);
        FrameLayout root = new FrameLayout(this);
        int blank = jotEntry() ? jotPaper() : Color.WHITE;
        root.setBackgroundColor(blank);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(blank));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        quoteScript = readAsset("dsh-quote.js");
        shiftScript = readAsset("dsh-shift.js");
        web = createPage();
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        createFloatingMenu();
        createScreenshotHint();
        setContentView(root);
        WebView.setWebContentsDebuggingEnabled(false);
        CookieManager.getInstance().setAcceptCookie(true);
        downloads = new WebDownloads(this, web, () -> route, this::notice);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            backCallback = this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
        try {
            initializeRoute();
            updateBallDots();
            if (!handleDeepLink(getIntent()) && !restoreTarget(saved)) openTarget();
        } catch (IllegalArgumentException e) {
            if (!handleDeepLink(getIntent())) showEntryList();
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleDeepLink(intent);
    }

    /**
     * 处理 dshagent://open?session=<会话 ID>[&base=<DSH 地址>]。
     * 不带 base 时用当前选中的 Agent 链接；会话由 DSH 页面的 deep-link 客户端插件打开。
     * 识别到该协议就返回 true，调用方不再走默认入口。
     */
    private boolean handleDeepLink(Intent intent) {
        if (intent == null) return false;
        Uri data = intent.getData();
        boolean fromData = data != null && DEEP_LINK_SCHEME.equals(data.getScheme()) && "open".equals(data.getHost());
        String jot = data != null ? data.getQueryParameter("jot") : null;
        String jotItem = data != null ? data.getQueryParameter("jotItem") : null;
        if (jot == null) jot = intent.getStringExtra("jot");
        if (jotItem == null) jotItem = intent.getStringExtra("jotItem");
        if (jotItem != null || "1".equals(jot)) {
            if (jotItem != null && !JOT_ITEM.matcher(jotItem).matches()) {
                notice("链接里的 Jot 条目编号无效");
                return true;
            }
            if (jotEntry()) {
                if (jotItem == null) openJotEntry(); else openJotItem(jotItem);
            } else {
                Intent target = new Intent(this, JotActivity.class);
                target.putExtra("jot", "1");
                if (jotItem != null) target.putExtra("jotItem", jotItem);
                target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(target);
            }
            return true;
        }
        String session = fromData ? data.getQueryParameter("session") : intent.getStringExtra("session");
        String base = fromData ? data.getQueryParameter("base") : decodeBase(intent.getStringExtra("base"));
        if (session == null || !DEEP_LINK_SESSION.matcher(session).matches()) {
            if (fromData) {
                notice("链接里的会话地址无效");
                return true;
            }
            return false;
        }
        if (base == null || base.isEmpty()) base = activeEntryUrl();
        if (base == null || base.isEmpty()) {
            notice("还没有配置 DSH 地址，无法打开会话");
            return true;
        }
        try {
            AccessRoute target = new AccessRoute(base);
            route = target;
            String url = deepLinkUrl(target.entry(), session);
            WebView page = pages.get(target.entry());
            if (page == null) {
                page = createPage();
                pages.put(target.entry(), page);
                pageEntries.put(page, target.entry());
                attachPage(page, target.entry());
                page.loadUrl(url);
            } else {
                attachPage(page, target.entry());
                openSessionInPage(page, session, url);
            }
            updateBallDots();
        } catch (IllegalArgumentException e) {
            notice("链接里的 DSH 地址无效");
        }
        return true;
    }

    /** 打开 Jot 入口保存的当前链接；还没配置地址时回到链接列表。 */
    private void openJotEntry() {
        if (route != null) { openTarget(); return; }
        notice("还没有配置 Jot 地址，请先在 Jot 入口新增");
        showEntryList();
    }

    /** 在 Jot 入口保存的地址上附加 item 参数，打开提醒对应的条目。 */
    private void openJotItem(String item) {
        String entry = activeEntryUrl();
        if (entry == null || entry.isEmpty()) {
            notice("还没有配置 Jot 地址，无法打开条目");
            showEntryList();
            return;
        }
        try {
            String url = jotItemUrl(entry, item);
            route = new AccessRoute(entry);
            WebView page = pages.get(entry);
            if (page == null) {
                openPage(entry, url);
            } else {
                attachPage(page, entry);
                if (!url.equals(page.getUrl())) page.loadUrl(url);
            }
            updateBallDots();
        } catch (IllegalArgumentException e) {
            notice(e.getMessage());
        }
    }

    /** 保留 Jot 入口地址的查询参数，去掉旧 item，再追加本次条目。 */
    private static String jotItemUrl(String url, String item) {
        Uri uri = Uri.parse(url);
        Uri.Builder builder = new Uri.Builder()
            .scheme(uri.getScheme())
            .encodedAuthority(uri.getEncodedAuthority())
            .encodedPath(uri.getEncodedPath());
        for (String name : uri.getQueryParameterNames()) {
            if ("item".equalsIgnoreCase(name)) continue;
            for (String value : uri.getQueryParameters(name)) builder.appendQueryParameter(name, value);
        }
        builder.appendQueryParameter("item", item);
        return builder.build().toString();
    }

    /** scopen 链接可能把 base 作为已编码的 extra 传进来，两种形式都接受。 */
    private static String decodeBase(String value) {
        if (value == null) return null;
        return value.startsWith("http%3A") || value.startsWith("https%3A") ? Uri.decode(value) : value;
    }

    /**
     * 保留入口地址的其他查询参数，去掉 token 和旧 session，再追加本次会话。
     * DSH 带 token 的地址会 303 到 ./ 并丢掉全部查询参数，session 必须在登录后另行附加。
     */
    private static String deepLinkUrl(String url, String session) {
        Uri uri = Uri.parse(url);
        Uri.Builder builder = new Uri.Builder()
            .scheme(uri.getScheme())
            .encodedAuthority(uri.getEncodedAuthority())
            .encodedPath(uri.getEncodedPath());
        for (String name : uri.getQueryParameterNames()) {
            if ("token".equalsIgnoreCase(name) || "session".equalsIgnoreCase(name)) continue;
            for (String value : uri.getQueryParameters(name)) builder.appendQueryParameter(name, value);
        }
        builder.appendQueryParameter("session", session);
        return builder.build().toString();
    }

    /**
     * 目标 DSH 的页面已经加载过时，优先用页面里的插件切换会话，避免整页刷新；
     * 插件不在（旧页面或不是 DSH）时再走加载 URL 的兜底。
     */
    private void openSessionInPage(WebView page, String session, String url) {
        String js = "(function(){try{return window.__DSH_DEEP_LINK_OPEN__"
            + " ? String(window.__DSH_DEEP_LINK_OPEN__(" + JSONObject.quote(session) + ")) : 'missing';}"
            + "catch(e){return 'error';}})()";
        page.evaluateJavascript(js, value -> {
            if (!"\"true\"".equals(value)) page.loadUrl(url);
        });
    }

    /**
     * 新建一个承载入口链接的 WebView。每个链接一个常驻实例：切走时只暂停、不销毁，
     * 切回来直接显示原页面，不再从零加载。
     */
    private WebView createPage() {
        WebView page = new WebView(this);
        // 页面首帧之前先铺 Jot 自己的纸色，避免白屏一跳。
        if (jotEntry()) page.setBackgroundColor(jotPaper());
        // 长按按钮/文字时 WebView 默认会做一次系统触感反馈，DSH 自身并不需要。
        page.setHapticFeedbackEnabled(false);
        WebSettings settings = page.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSafeBrowsingEnabled(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page, false);
        page.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message result) {
                if (!userGesture) { notice("已阻止非用户触发的新窗口"); return false; }
                return capturePopup(result);
            }
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                List<String> types = new ArrayList<>();
                for (String type : params.getAcceptTypes()) if (type.contains("/")) types.add(type);
                if (!types.isEmpty()) intent.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try { startActivityForResult(intent, FILE_PICKER); }
                catch (ActivityNotFoundException e) { fileCallback.onReceiveValue(null); fileCallback = null; notice("设备没有可用的文件选择器"); }
                return true;
            }
        });
        page.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                if (view == web && downloads != null) downloads.pageStarted();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                return interceptNavigation(request.getUrl(), request.hasGesture(), routeFor(view));
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (!quoteScript.isEmpty()) view.evaluateJavascript(quoteScript, null);
                if (!shiftScript.isEmpty()) view.evaluateJavascript(shiftScript, null);
                CookieManager.getInstance().flush();
                if (view != web || downloads == null) return;
                if (route == null || !route.allows(url)) return;
                downloads.pageFinished(url);
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && view == web) notice("页面加载失败，请检查网络后用悬浮球刷新");
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler ssl, SslError error) {
                ssl.cancel();
                if (view == web) notice("证书校验失败，已阻止连接；请检查设备时间和证书");
            }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                replacePage(view);
                return true;
            }
        });
        return page;
    }

    /**
     * 渲染进程被系统回收后 WebView 已经不能再用。框架默认不处理就等于杀掉整个 App（回来就是冷启动），
     * 这里换一个新的 WebView 回到原地址：DOM 在渲染进程里拿不回来，整页仍会重新加载，
     * 但不会丢入口列表、会话地址和正在跑的页面栈。
     */
    private void replacePage(WebView dead) {
        String entry = pageEntries.remove(dead);
        if (entry == null) return;
        String url = dead.getUrl();
        boolean current = dead == web;
        if (current) content.removeView(dead);
        pages.values().remove(dead);
        dead.stopLoading();
        dead.destroy();
        if (destroyed) return;
        WebView page = createPage();
        pages.put(entry, page);
        pageEntries.put(page, entry);
        if (current) {
            web = page;
            content.addView(page, 0, new FrameLayout.LayoutParams(-1, -1));
            downloads.bind(page);
            if (active) resumeCurrentPage();
            notice("网页进程被系统回收，已重新加载当前页面");
        }
        if (url != null && !url.isEmpty()) page.loadUrl(url);
        trimPages();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private String readAsset(String name) {
        try (InputStream input = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }
    private void notice(String message) { if (!destroyed) Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(color); drawable.setCornerRadius(dp(radius)); return drawable;
    }
    private View menuAction(String symbol, String title, Runnable action) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(48)));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(24, 63, 94, 151)), background(Color.TRANSPARENT, 10), null));
        TextView icon = new TextView(this); icon.setText(symbol); icon.setTextSize(22); icon.setTextColor(Color.rgb(94, 111, 144)); icon.setGravity(Gravity.CENTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(dp(38), -1));
        TextView label = new TextView(this); label.setText(title); label.setTextSize(14); label.setTextColor(Color.rgb(45, 57, 79)); row.addView(label);
        row.setContentDescription(title); row.setFocusable(true); row.setOnClickListener(v -> action.run()); return row;
    }
    /** 悬浮球菜单：各入口分别维护自己的链接，第一项都在这里切换。 */
    private void populateMenu() {
        dropdown.addView(menuAction("⇄", linkedEntry() ? "切换链接" : "切换导航", () -> { setMenuExpanded(false); showEntryList(); }));
        dropdown.addView(menuAction("↻", "刷新当前页面", () -> { setMenuExpanded(false); refreshCurrentPage(); }));
        if (jotEntry()) dropdown.addView(menuAction("◷", "同步与日历", () -> { setMenuExpanded(false); startActivity(new Intent(this, JotSyncActivity.class)); }));
        dropdown.addView(menuAction("↓", "下载管理", () -> { setMenuExpanded(false); downloads.showManager(); }));
    }
    private int menuHeightDp() { return dropdown.getChildCount() * 48 + 12; }
    private void createFloatingMenu() {
        dropdown = new LinearLayout(this);
        dropdown.setOrientation(LinearLayout.VERTICAL);
        dropdown.setPadding(dp(6), dp(6), dp(6), dp(6));
        GradientDrawable panelBackground = background(Color.argb(248, 252, 253, 255), 16);
        panelBackground.setStroke(dp(1), Color.argb(120, 216, 225, 240));
        dropdown.setBackground(panelBackground);
        dropdown.setElevation(dp(6));
        dropdown.setVisibility(View.GONE);
        populateMenu();
        content.addView(dropdown, new FrameLayout.LayoutParams(dp(208), dp(menuHeightDp())));
        ball = new FloatingBall(this);
        ball.setContentDescription("打开悬浮菜单，可拖动调整位置");
        content.addView(ball, new FrameLayout.LayoutParams(dp(BALL_DP), dp(BALL_DP)));
        ball.setOnClickListener(v -> setMenuExpanded(!menuExpanded));
        ball.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY, startX, startY;
            private boolean dragging;
            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        ball.setInteracting(true);
                        downX = event.getRawX(); downY = event.getRawY(); startX = ball.getX(); startY = ball.getY(); dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                        if (Math.hypot(dx, dy) > ViewConfiguration.get(MainActivity.this).getScaledTouchSlop()) dragging = true;
                        if (dragging) {
                            view.getParent().requestDisallowInterceptTouchEvent(true);
                            positionBall(startX + dx, startY + dy);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (dragging) saveBallPosition(); else view.performClick();
                        ball.setInteracting(false);
                        view.getParent().requestDisallowInterceptTouchEvent(false);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        ball.setInteracting(false);
                        if (dragging) saveBallPosition();
                        view.getParent().requestDisallowInterceptTouchEvent(false);
                        return true;
                    default: return true;
                }
            }
        });
        content.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l <= 0 || b - t <= 0) return;
            if (!positionReady || r - l != oldR - oldL || b - t != oldB - oldT) {
                positionReady = true;
                float x = preferences.getFloat("ballX", 1f) * Math.max(0, content.getWidth() - dp(BALL_DP));
                float y = preferences.getFloat("ballY", 0.16f) * Math.max(0, content.getHeight() - dp(BALL_DP));
                positionBall(x, y);
            }
        });
    }
    private void positionBall(float x, float y) {
        int width = content.getWidth(), height = content.getHeight(), size = dp(BALL_DP);
        ball.setX(FloatingPosition.ballX(x, width, size));
        ball.setY(FloatingPosition.ballY(y, height, size, menuExpanded ? dp(menuHeightDp() + 6) : 0));
        // Shrink in exceptionally small windows; dropdown always opens below the ball.
        int menuWidth = Math.min(dp(208), width);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) dropdown.getLayoutParams();
        if (params.width != menuWidth) { params.width = menuWidth; dropdown.setLayoutParams(params); }
        dropdown.setX(FloatingPosition.panelX(ball.getX(), width, size, menuWidth));
        dropdown.setY(ball.getY() + size + dp(6));
    }
    private void saveBallPosition() {
        preferences.edit().putFloat("ballX", FloatingPosition.fraction(ball.getX(), content.getWidth() - dp(BALL_DP)))
            .putFloat("ballY", FloatingPosition.fraction(ball.getY(), content.getHeight() - dp(BALL_DP))).apply();
    }
    private void setMenuExpanded(boolean expanded) {
        menuExpanded = expanded;
        dropdown.animate().cancel();
        if (expanded) {
            dropdown.setAlpha(0f); dropdown.setVisibility(View.VISIBLE); dropdown.animate().alpha(1f).setDuration(140).start();
        } else dropdown.animate().alpha(0f).setDuration(100).withEndAction(() -> { if (!menuExpanded) dropdown.setVisibility(View.GONE); }).start();
        ball.setExpanded(expanded);
        ball.setContentDescription(expanded ? "收起悬浮菜单，可拖动调整位置" : "打开悬浮菜单，可拖动调整位置");
        positionBall(ball.getX(), ball.getY());
    }
    private void refreshCurrentPage() {
        if (route == null) { showEntryList(); return; }
        if (web.getUrl() != null && route.allows(web.getUrl())) web.reload(); else openTarget();
    }

    /** Agent 入口：顶部居中的截图提示卡，与悬浮球无关；监听器只在有权限后启动。 */
    private void createScreenshotHint() {
        if (!webEntry()) return;
        shotHint = new ScreenshotHint(this, new ScreenshotHint.Listener() {
            @Override public void onAdd(ScreenshotWatcher.Shot shot) { addScreenshot(shot); }
            @Override public void onIgnore(ScreenshotWatcher.Shot shot) { handledShots.add(shot.id); }
        });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(300), -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = dp(12);
        content.addView(shotHint, params);
        shotWatcher = new ScreenshotWatcher(this, this::onScreenshot);
    }

    private static String[] mediaPermission() {
        return android.os.Build.VERSION.SDK_INT >= 33
            ? new String[] { "android.permission.READ_MEDIA_IMAGES" }
            : new String[] { "android.permission.READ_EXTERNAL_STORAGE" };
    }

    /** 页面可见时启动截图提示：没权限只在首次申请一次；有权限则查最近 20 秒并监听新增。 */
    private void startShotHints() {
        if (shotHint == null || route == null) return;
        if (checkSelfPermission(mediaPermission()[0]) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if (!shotPermissionAsked) { shotPermissionAsked = true; requestPermissions(mediaPermission(), MEDIA_PERMISSION); }
            return;
        }
        if (stopShotWatcher == null) stopShotWatcher = shotWatcher.start();
        String url = web.getUrl();
        ScreenshotWatcher.latest(getContentResolver(), shot -> { if (shot != null) onScreenshot(shot); });
    }

    private void stopShotHints() {
        if (stopShotWatcher != null) { stopShotWatcher.run(); stopShotWatcher = null; }
        if (shotHint != null) shotHint.dismiss();
    }

    private void onScreenshot(ScreenshotWatcher.Shot shot) {
        if (destroyed || !active || route == null) return;
        if (handledShots.contains(shot.id) || loadingShotId == shot.id || shotHint.isShowing(shot.id)) return;
        loadingShotId = shot.id;
        ScreenshotWatcher.thumbnail(getContentResolver(), shot, bitmap -> {
            if (loadingShotId == shot.id) loadingShotId = 0;
            if (destroyed || !active || handledShots.contains(shot.id)) return;
            shotHint.show(shot, bitmap);
        });
    }

    /** 「添加到附件」：把这张截图发给当前页面对应的 DSH，由网页端放进输入框附件区。 */
    private void addScreenshot(ScreenshotWatcher.Shot shot) {
        String base = Presence.baseUrl(web.getUrl() != null ? web.getUrl() : route.entry());
        String cookie = base == null ? null : CookieManager.getInstance().getCookie(base);
        ShotDrop.send(getContentResolver(), base, cookie, shot, ok -> {
            if (destroyed) return;
            if (ok) { handledShots.add(shot.id); shotHint.success(); } else shotHint.failure();
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MEDIA_PERMISSION && grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) startShotHints();
    }

    /** 工具箱桌面入口：与 Agent 同机制的第二套链接，各自保存、互不覆盖。 */
    protected boolean toolboxEntry() { return false; }

    /** 链接式入口（工具箱 / Jot）：与 Agent 共用宿主，但使用独立的一套链接。 */
    protected boolean linkedEntry() { return false; }

    /** Jot 入口：接收提醒深链并打开对应条目。 */
    protected boolean jotEntry() { return false; }

    /** Jot 的纸色（--paper），窗口、WebView 与网页首帧都用它，避免中间闪一下别的颜色。 */
    private int jotPaper() { return getColor(R.color.widget_paper); }

    /** 链接列表标题与编辑提示里显示的入口名。 */
    protected String entryLabel() { return "DSH"; }

    /** 新建链接时的地址占位提示。 */
    protected String entryUrlHint() { return "https://example.com/dsh?token=…"; }

    /** 本入口保存链接用的偏好文件。 */
    protected String entryKey() { return "web_entry"; }

    /** 「Agent」桌面入口：保存多个网址并一键切换。 */
    protected boolean webEntry() { return false; }

    /** 按入口构造访问路由：使用当前选中链接；没有链接时抛出异常，由调用方引导新增。 */
    private void initializeRoute() {
        String url = activeEntryUrl();
        if (url == null || url.isEmpty()) throw new IllegalArgumentException("尚未配置网址");
        route = new AccessRoute(url);
    }

    /** 每个入口一套链接列表：Agent / 工具箱 / Jot 各用一个偏好文件，互不覆盖。 */
    private SharedPreferences entryPrefs() { return getSharedPreferences(entryKey(), MODE_PRIVATE); }

    /** 工具箱入口固定进入工具箱页面：网址没带 toolbox 参数时追加 ?toolbox=1；Agent 按保存的网址原样加载。 */
    private String entryUrl() {
        String url = route.entry();
        return toolboxEntry() ? toolboxParam(url, "1") : url;
    }

    private String toolboxParam(String url, String value) {
        if (url.contains("toolbox=")) return url;
        return url + (url.indexOf('?') < 0 ? "?" : "&") + "toolbox=" + value;
    }

    private void openTarget() {
        openPage(route.entry(), entryUrl());
    }

    /** 取回入口已加载的页面；没有才新建并加载。 */
    private void openPage(String entry, String url) {
        WebView page = pages.get(entry);
        if (page != null) { attachPage(page, entry); return; }
        // 首次打开时复用 onCreate 里的空 WebView，避免多留一个没人用的页面。
        page = web != null && !pageEntries.containsKey(web) ? web : createPage();
        pages.put(entry, page);
        pageEntries.put(page, entry);
        attachPage(page, entry);
        page.loadUrl(url);
    }

    /** 把页面切到前台；旧页面暂停但保留，切回来直接复用。 */
    private void attachPage(WebView page, String entry) {
        if (web == page) { trimPages(); return; }
        if (web != null) { pauseCurrentPage(); content.removeView(web); }
        content.addView(page, 0, new FrameLayout.LayoutParams(-1, -1));
        web = page;
        downloads.bind(page);
        resumeCurrentPage();
        if (page.getUrl() != null) downloads.pageFinished(page.getUrl());
        syncPresence();
        trimPages();
    }

    /** 超过上限时销毁最久未用的后台页面；当前页永远保留。 */
    private void trimPages() {
        java.util.Iterator<java.util.Map.Entry<String, WebView>> it = pages.entrySet().iterator();
        while (pages.size() > MAX_PAGES && it.hasNext()) {
            WebView page = it.next().getValue();
            if (page == web) continue;
            it.remove();
            pageEntries.remove(page);
            page.stopLoading();
            page.destroy();
        }
    }

    /** 后台页面按自己的入口 Origin 判断导航，避免被当前入口的规则误伤。 */
    private AccessRoute routeFor(WebView page) {
        String entry = pageEntries.get(page);
        if (entry == null) return route;
        if (route != null && route.entry().equals(entry)) return route;
        try { return new AccessRoute(entry); } catch (IllegalArgumentException e) { return route; }
    }

    /**
     * 重建 Activity 时优先回到被回收前的那一页，而不是入口 URL。
     * WebView 仍要重新加载网络页面（进程回收后没有 DOM 快照），但用户停留的会话和位置不会丢。
     */
    private boolean restoreTarget(Bundle saved) {
        if (saved == null) return false;
        Bundle state = saved.getBundle(STATE_WEB);
        if (state == null) return false;
        WebBackForwardList history = web.restoreState(state);
        if (history == null || history.getCurrentItem() == null) return false;
        String url = history.getCurrentItem().getUrl();
        if (url == null || url.isEmpty() || "about:blank".equals(url) || route == null || !route.allows(url)) return false;
        pages.put(route.entry(), web);
        pageEntries.put(web, route.entry());
        downloads.bind(web);
        syncPresence();
        return true;
    }

    /** 前后台切换或切导航后，把当前导航对应的 DSH 的前台状态同步一次。 */
    private void syncPresence() {
        if (!active || route == null) return;
        String next = Presence.baseUrl(route.entry());
        if (next == null || next.equals(presenceBase)) return;
        if (presenceBase != null) Presence.report(presenceBase, false);
        presenceBase = next;
        Presence.report(next, true);
    }

    /** 离开 App：对当前 DSH 上报后台，之后的重启或补报由下一次切换负责。 */
    private void dropPresence() {
        if (presenceBase != null) Presence.report(presenceBase, false);
        presenceBase = null;
    }
    /** Agent / 工具箱入口：列出本入口保存的链接，点按切换，左侧手柄拖动排序，铅笔或长按修改。 */
    private void showEntryList() {
        JSONArray items = entryItems();
        int active = entryPrefs().getInt("active", 0);
        updateBallDots();
        LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        if (items.length() == 0) {
            TextView empty = new TextView(this); empty.setText("还没有保存的网址，点「新增」添加第一个");
            empty.setTextSize(15); empty.setTextColor(Color.rgb(117, 130, 127)); empty.setPadding(dp(14), dp(16), dp(14), dp(16));
            body.addView(empty);
        } else {
            TextView hint = new TextView(this); hint.setText("点按切换；右侧铅笔或长按修改；长按左侧手柄拖动排序");
            hint.setTextSize(12); hint.setTextColor(Color.rgb(117, 130, 127)); hint.setPadding(dp(14), dp(6), dp(14), dp(6));
            body.addView(hint);
        }
        final AlertDialog[] ref = new AlertDialog[1];
        for (int i = 0; i < items.length(); i++) {
            final int index = i;
            JSONObject item = items.optJSONObject(i);
            String name = item.optString("name", ""), url = item.optString("url", "");
            String label = name.isEmpty() ? url : name;
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(2), dp(8), dp(4), dp(8));
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(24, 63, 94, 151)), background(Color.TRANSPARENT, 10), null));
            ImageView drag = new ImageView(this); drag.setImageResource(R.drawable.ic_drag_handle);
            drag.setContentDescription("拖动排序 " + label); drag.setFocusable(true); drag.setPadding(dp(10), dp(10), dp(10), dp(10));
            drag.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(24, 63, 94, 151)), background(Color.TRANSPARENT, 22), null));
            drag.setOnClickListener(v -> { }); // 短按手柄不切换网址，长按开始拖动
            row.addView(drag, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout text = new LinearLayout(this); text.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(this); title.setText((index == active ? "● " : "○ ") + label);
            title.setTextSize(16); title.setTextColor(Color.rgb(45, 57, 79));
            title.setTypeface(null, index == active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END); text.addView(title);
            TextView sub = new TextView(this); sub.setText(url); sub.setTextSize(12); sub.setTextColor(Color.rgb(117, 130, 127));
            sub.setSingleLine(true); sub.setEllipsize(android.text.TextUtils.TruncateAt.END); text.addView(sub);
            row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
            ImageButton edit = new ImageButton(this); edit.setImageResource(R.drawable.ic_edit);
            edit.setContentDescription("修改 " + label);
            edit.setPadding(dp(10), dp(10), dp(10), dp(10));
            edit.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(24, 63, 94, 151)), background(Color.TRANSPARENT, 22), null));
            row.addView(edit, new LinearLayout.LayoutParams(dp(44), dp(44)));
            drag.setOnLongClickListener(v -> {
                dragGuardUntil = SystemClock.elapsedRealtime() + 700;
                ClipData clip = ClipData.newPlainText("导航排序", String.valueOf(index));
                row.startDragAndDrop(clip, new View.DragShadowBuilder(row), index, 0);
                return true;
            });
            row.setOnDragListener((view, event) -> {
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_STARTED:
                        dragGuardUntil = Math.max(dragGuardUntil, SystemClock.elapsedRealtime() + 700);
                        return true;
                    case DragEvent.ACTION_DRAG_LOCATION:
                        dragGuardUntil = Math.max(dragGuardUntil, SystemClock.elapsedRealtime() + 500);
                        return true;
                    case DragEvent.ACTION_DRAG_ENTERED: view.setAlpha(0.62f); return true;
                    case DragEvent.ACTION_DRAG_EXITED: view.setAlpha(1f); return true;
                    case DragEvent.ACTION_DROP:
                        view.setAlpha(1f);
                        dragGuardUntil = Math.max(dragGuardUntil, SystemClock.elapsedRealtime() + 500);
                        Object state = event.getLocalState();
                        if (state instanceof Integer) reorderEntryItems((Integer) state, index, ref[0]);
                        return true;
                    case DragEvent.ACTION_DRAG_ENDED:
                        view.setAlpha(1f);
                        dragGuardUntil = Math.max(dragGuardUntil, SystemClock.elapsedRealtime() + 500);
                        return true;
                    default: return true;
                }
            });
            row.setOnClickListener(v -> {
                if (SystemClock.elapsedRealtime() < dragGuardUntil) return;
                entryPrefs().edit().putInt("active", index).apply();
                if (ref[0] != null) ref[0].dismiss();
                openEntryAt(index);
            });
            row.setOnLongClickListener(v -> {
                if (SystemClock.elapsedRealtime() < dragGuardUntil) return true;
                if (ref[0] != null) ref[0].dismiss();
                showEntryEditor(items, index);
                return true;
            });
            edit.setOnClickListener(v -> {
                if (SystemClock.elapsedRealtime() < dragGuardUntil) return;
                if (ref[0] != null) ref[0].dismiss();
                showEntryEditor(items, index);
            });
            body.addView(row);
        }
        body.setOnDragListener((view, event) -> true);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this); scroll.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(linkedEntry() ? entryLabel() + "链接" : "切换导航").setView(scroll)
            .setNegativeButton("取消", null).setNeutralButton("新增", (d, w) -> showEntryEditor(items, -1)).create();
        ref[0] = dialog; dialog.show();
    }

    /** 拖动排序只改列表顺序和当前下标，不刷新正在显示的网页。 */
    private void reorderEntryItems(int from, int to, AlertDialog dialog) {
        if (from == to) return;
        JSONArray items = entryItems();
        if (from < 0 || from >= items.length() || to < 0 || to >= items.length()) return;
        JSONObject moved = items.optJSONObject(from);
        if (moved == null) return;
        // 按目标位置重建数组，避免 remove/put 之后索引偏移或异常造成条目丢失。
        JSONArray reordered = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            if (i == from) continue;
            if (i == to && from > to) reordered.put(moved);
            reordered.put(items.opt(i));
            if (i == to && from < to) reordered.put(moved);
        }
        if (reordered.length() != items.length()) { notice("排序失败，已保留原列表"); return; }
        int active = entryPrefs().getInt("active", 0), nextActive = active;
        if (active == from) nextActive = to;
        else if (from < active && to >= active) nextActive = active - 1;
        else if (from > active && to <= active) nextActive = active + 1;
        persistEntryItems(reordered, nextActive);
        updateBallDots();
        if (dialog != null) handler.post(() -> { dialog.dismiss(); showEntryList(); });
    }

    /** 悬浮球内的点数 = 本入口当前链接的索引（1 起）。 */
    private void updateBallDots() {
        if (ball == null) return;
        JSONArray items = entryItems();
        int active = entryPrefs().getInt("active", 0);
        ball.setDotCount(active >= 0 && active < items.length() ? active + 1 : 1);
    }

    /** 新增（index < 0）或修改已保存网址；删除也在修改页里完成。 */
    private void showEntryEditor(JSONArray items, int index) {
        boolean editing = index >= 0 && index < items.length();
        JSONObject existing = editing ? items.optJSONObject(index) : null;
        int active = entryPrefs().getInt("active", 0);
        LinearLayout form = new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL); form.setPadding(dp(16), dp(4), dp(16), dp(4));
        EditText name = new EditText(this); name.setSingleLine(true);
        name.setHint(linkedEntry() ? "名称（可选），如：" + entryLabel() + " 首页" : "名称（可选），如：DSH 会话"); form.addView(name);
        EditText url = new EditText(this); url.setSingleLine(true);
        url.setHint(entryUrlHint());
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); form.addView(url);
        if (existing != null) { name.setText(existing.optString("name", "")); url.setText(existing.optString("url", "")); }
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle(editing ? "修改网址" : "新增网址").setView(form)
            .setNegativeButton("取消", null).setPositiveButton("保存", null)
            .setNeutralButton(editing ? "删除" : null, null).create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String urlText = url.getText().toString().trim();
                if (urlText.isEmpty()) { url.setError("请输入 HTTP(S) 地址"); return; }
                try { new AccessRoute(urlText); }
                catch (IllegalArgumentException e) { url.setError(e.getMessage()); return; }
                String previousUrl = existing == null ? "" : existing.optString("url", "");
                JSONArray current = entryItems();
                JSONObject obj;
                if (editing) {
                    if (index < 0 || index >= current.length()) { dialog.dismiss(); return; }
                    obj = current.optJSONObject(index);
                    if (obj == null) { dialog.dismiss(); return; }
                } else {
                    obj = new JSONObject(); current.put(obj);
                }
                try { obj.put("name", name.getText().toString().trim()).put("url", urlText); } catch (Exception ignored) {}
                int target = editing ? index : current.length() - 1;
                persistEntryItems(current, editing ? active : target);
                dialog.dismiss();
                if (!editing || !urlText.equals(previousUrl)) openEntryAt(target);
            });
            if (editing) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                String label = existing.optString("name", "");
                if (label.isEmpty()) label = existing.optString("url", "");
                new AlertDialog.Builder(this).setTitle("删除网址").setMessage("删除「" + label + "」？")
                    .setNegativeButton("取消", null).setPositiveButton("删除", (dd, w) -> {
                        JSONArray current = entryItems();
                        if (index < 0 || index >= current.length()) { dialog.dismiss(); return; }
                        current.remove(index);
                        int next;
                        if (current.length() == 0) next = -1;
                        else if (index < active) next = active - 1;
                        else if (index == active) next = Math.min(index, current.length() - 1);
                        else next = active;
                        persistEntryItems(current, next);
                        updateBallDots();
                        dialog.dismiss();
                        if (index == active && next >= 0) openEntryAt(next);
                    }).show();
            });
        });
        dialog.show();
    }

    /** 切到列表中的第 index 个网址并刷新页面。 */
    private void openEntryAt(int index) {
        JSONArray items = entryItems();
        if (index < 0 || index >= items.length()) return;
        String url = items.optJSONObject(index).optString("url", "");
        if (url.isEmpty()) return;
        try {
            route = new AccessRoute(url);
            openTarget();
            updateBallDots();
        } catch (IllegalArgumentException e) { notice(e.getMessage()); }
    }

    /** 读取当前入口保存的链接；旧版本的单条网址在首次读取时转成列表。 */
    private JSONArray entryItems() {
        SharedPreferences prefs = entryPrefs();
        String stored = prefs.getString("items", null);
        if (stored != null) {
            try { return new JSONArray(stored); } catch (Exception ignored) { return new JSONArray(); }
        }
        JSONArray items = new JSONArray();
        String legacy = prefs.getString("url", "");
        if (!legacy.isEmpty()) {
            try { items.put(new JSONObject().put("name", "").put("url", legacy)); } catch (Exception ignored) {}
            prefs.edit().remove("url").apply();
        }
        return items;
    }

    /** 当前选中的网址，无则返回 null。 */
    private String activeEntryUrl() {
        JSONArray items = entryItems();
        int active = entryPrefs().getInt("active", 0);
        if (active < 0 || active >= items.length()) return null;
        return items.optJSONObject(active).optString("url", "");
    }

    private void persistEntryItems(JSONArray items, int active) {
        entryPrefs().edit().putString("items", items.toString()).putInt("active", active).apply();
    }

    /** Internal links stay in WebView; external user links open the system browser. */
    private boolean interceptNavigation(Uri uri, boolean userGesture, AccessRoute current) {
        if (current == null) return true;
        if (downloads.localNavigation(uri.toString(), "下载文件.bin")) return true;
        AccessRoute.Navigation destination = current.navigation(uri.toString());
        if (destination == AccessRoute.Navigation.IN_APP) return false;
        if (destination == AccessRoute.Navigation.BLOCKED) { notice("已阻止不支持或含凭据的链接"); return true; }
        if (userGesture) openExternal(uri); else confirmExternal(uri);
        return true;
    }
    private void openExternal(Uri uri) {
        if (!AccessRoute.safeExternal(uri.toString())) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (ActivityNotFoundException e) { notice("未找到外部浏览器"); }
    }
    private void confirmExternal(Uri uri) {
        if (externalDialog != null && externalDialog.isShowing()) return;
        externalDialog = new AlertDialog.Builder(this).setMessage("页面请求跳转其他网站，是否使用外部浏览器打开？")
            .setNegativeButton("取消", null).setPositiveButton("打开浏览器", (d, w) -> openExternal(uri)).create();
        externalDialog.show();
    }
    /** Capture target=_blank/window.open without allowing a second authenticated browsing surface. */
    private boolean capturePopup(Message result) {
        if (popups.size() >= 3) return false;
        WebView popup = new WebView(this);
        popup.getSettings().setAllowFileAccess(false);
        popup.getSettings().setAllowContentAccess(false);
        popup.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(popup, false);
        popups.add(popup);
        final boolean[] handled = {false};
        AccessRoute popupRoute = route;
        Runnable close = () -> { if (popups.remove(popup)) { popup.stopLoading(); popup.destroy(); } };
        java.util.function.Consumer<Uri> navigate = uri -> {
            if (destroyed || route != popupRoute || !popups.contains(popup)) { handler.post(close); return; }
            if (handled[0] || "about:blank".equals(uri.toString())) return;
            handled[0] = true;
            if (!interceptNavigation(uri, true, popupRoute)) web.loadUrl(uri.toString());
            handler.post(close);
        };
        popup.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                navigate.accept(request.getUrl()); return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                // Also catch form POSTs, which do not invoke shouldOverrideUrlLoading. Never send a hidden popup request.
                if (request.isForMainFrame() && !"about:blank".equals(request.getUrl().toString())) {
                    handler.post(() -> {
                        if ("GET".equals(request.getMethod())) navigate.accept(request.getUrl());
                        else { notice("暂不支持新窗口表单提交，请在当前页面打开"); close.run(); }
                    });
                }
                // No hidden popup documents, iframes or subresources reach the network.
                return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler ssl, SslError error) { ssl.cancel(); handler.post(close); }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                handler.post(close);
                return true;
            }
        });
        ((WebView.WebViewTransport) result.obj).setWebView(popup); result.sendToTarget();
        handler.postDelayed(close, 15_000);
        return true;
    }
    private void handleBack() {
        if (downloads.dismissManager()) return;
        switch (AccessRoute.backAction(menuExpanded, web.canGoBack())) {
            case CLOSE_MENU: setMenuExpanded(false); break;
            case GO_BACK: web.goBack(); break;
            case CONFIRM_EXIT:
                if (exitDialog != null && exitDialog.isShowing()) return;
                exitDialog = new AlertDialog.Builder(this).setMessage("已经是第一页，是否退出应用？")
                    .setNegativeButton("留在应用", null).setPositiveButton("退出", (d, w) -> finish()).create();
                exitDialog.show(); break;
        }
    }
    @Override public void onBackPressed() { handleBack(); }
    /**
     * 自己解析选择器结果，不用 WebChromeClient.FileChooserParams.parseResult：
     * Chromium 的实现只读取 Intent.getData()，而 DocumentsUI 多选时把全部 URI 放在
     * ClipData 里、getData() 为空，parseResult 会返回 null，页面收到的是“取消”，
     * 表现就是多选点确定没反应（单选 getData() 有值，所以正常）。
     */
    private static Uri[] pickedFiles(int result, Intent data) {
        if (result != Activity.RESULT_OK || data == null) return null;
        ClipData clip = data.getClipData();
        if (clip != null) {
            Uri[] uris = new Uri[clip.getItemCount()];
            int count = 0;
            for (int i = 0; i < uris.length; i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null) uris[count++] = uri;
            }
            if (count > 0) {
                Uri[] picked = new Uri[count];
                System.arraycopy(uris, 0, picked, 0, count);
                return picked;
            }
        }
        Uri single = data.getData();
        return single == null ? null : new Uri[] { single };
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (downloads.activityResult(request, result, data)) return;
        if (request == FILE_PICKER && fileCallback != null) {
            fileCallback.onReceiveValue(pickedFiles(result, data)); fileCallback = null;
        }
    }
    private void notifyJotVisibility(boolean foreground) {
        if (active && jotEntry()) {
            String event = foreground ? "jot:foreground" : "jot:background";
            web.evaluateJavascript("if (document.documentElement && document.documentElement.hasAttribute('data-jot-server')) "
                    + "window.dispatchEvent(new Event('" + event + "'));", null);
        }
    }

    private void pauseCurrentPage() {
        notifyJotVisibility(false);
        web.onPause();
    }

    private void resumeCurrentPage() {
        web.onResume();
        notifyJotVisibility(true);
    }

    @Override protected void onResume() {
        super.onResume(); active = true; resumeCurrentPage(); downloads.resume(); syncPresence(); startShotHints();
        if (jotEntry()) AgendaWidgetProvider.refreshAll(this, "app-open");
    }
    @Override protected void onPause() {
        stopShotHints(); dropPresence(); pauseCurrentPage(); active = false;
        CookieManager.getInstance().flush(); downloads.pause(); super.onPause();
        if (jotEntry()) AgendaWidgetProvider.refreshAll(this, "app-close");
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        Bundle state = new Bundle();
        web.saveState(state);
        out.putBundle(STATE_WEB, state);
    }
    @Override protected void onDestroy() {
        destroyed = true; stopShotHints(); handler.removeCallbacksAndMessages(null); downloads.close();
        if (android.os.Build.VERSION.SDK_INT >= 33 && backCallback != null) getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        for (WebView popup : popups) { popup.stopLoading(); popup.destroy(); } popups.clear();
        if (externalDialog != null) externalDialog.dismiss();
        if (exitDialog != null) exitDialog.dismiss();
        java.util.Set<WebView> all = new java.util.HashSet<>(pages.values());
        if (web != null) all.add(web);
        for (WebView page : all) { page.stopLoading(); page.destroy(); }
        pages.clear(); pageEntries.clear(); web = null;
        super.onDestroy();
    }
}
