package top.fnaio.direct;

import java.net.URI;
import java.util.Locale;

/** 入口网址决定哪些链接留在 App 内、哪些交给系统浏览器，以及返回键行为。 */
public final class AccessRoute {
    public enum Navigation { IN_APP, EXTERNAL, BLOCKED }
    public enum BackAction { CLOSE_MENU, GO_BACK, CONFIRM_EXIT }
    private final String entry;
    private final String origin;

    public AccessRoute(String url) {
        if (url == null || url.isEmpty()) throw new IllegalArgumentException("尚未配置网址");
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if ((!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                    || uri.getRawPath() == null || uri.getRawPath().contains("\\") || !uri.normalize().equals(uri)
                    || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getPort() < -1) {
                throw new IllegalArgumentException();
            }
            this.entry = url;
            this.origin = scheme.toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority().toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            throw new IllegalArgumentException("网址必须是无凭据、无片段的 HTTP(S) 地址");
        }
    }

    public String entry() { return entry; }

    /** 同一 Origin 内的页面留在 App 内；保留查询参数，但从不带凭据。 */
    public boolean allows(String url) {
        try {
            URI b = new URI(url);
            return b.getRawUserInfo() == null
                    && (b.getScheme() + "://" + b.getRawAuthority()).equalsIgnoreCase(origin);
        } catch (Exception e) { return false; }
    }

    public Navigation navigation(String url) {
        if (allows(url)) return Navigation.IN_APP;
        return safeExternal(url) ? Navigation.EXTERNAL : Navigation.BLOCKED;
    }

    public static boolean safeExternal(String url) {
        try {
            URI uri = new URI(url);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null
                    && uri.getPort() != 0 && uri.getPort() <= 65535 && uri.getPort() >= -1;
        } catch (Exception e) { return false; }
    }

    public static BackAction backAction(boolean menuExpanded, boolean hasHistory) {
        if (menuExpanded) return BackAction.CLOSE_MENU;
        return hasHistory ? BackAction.GO_BACK : BackAction.CONFIRM_EXIT;
    }
}
