package top.fnaio.direct;

/**
 * 「工具箱」桌面入口：复用 DSH 的 WebView 宿主、悬浮球与下载管理，
 * 但使用另一套保存的链接，在悬浮球里切换。
 */
public final class ToolboxActivity extends MainActivity {
    @Override protected boolean toolboxEntry() { return true; }
    @Override protected boolean linkedEntry() { return true; }
    @Override protected String entryLabel() { return "工具箱"; }
    @Override protected String entryKey() { return "toolbox_entry"; }
    @Override protected String entryUrlHint() { return "https://…/（可带 ?toolbox=1 与 token）"; }
}
