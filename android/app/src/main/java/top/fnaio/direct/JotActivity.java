package top.fnaio.direct;

/**
 * 「Jot」桌面入口：与工具箱同机制的另一套链接，独立保存、独立切换。
 * 不预置地址，首次进入由用户新增 Jot 的访问地址。
 */
public final class JotActivity extends MainActivity {
    @Override protected boolean linkedEntry() { return true; }
    @Override protected boolean jotEntry() { return true; }
    @Override protected String entryLabel() { return "Jot"; }
    @Override protected String entryKey() { return "jot_entry"; }
    @Override protected String entryUrlHint() { return "https://…/app"; }
}
