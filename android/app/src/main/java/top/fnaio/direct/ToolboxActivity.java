package top.fnaio.direct;

/**
 * 「工具箱」桌面入口：与 Agent 共用 WebView 宿主、悬浮球、下载管理和登录 Cookie，
 * 但使用另一套保存的链接，在悬浮球里切换。
 */
public final class ToolboxActivity extends MainActivity {
    @Override protected boolean toolboxEntry() { return true; }
}
