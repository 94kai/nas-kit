// Shared toolbox chrome, inlined into every client factory by scripts/build.mjs.
// Keep panel keys in sync with the registrations in features/*/client.js.
const KIT_HOME = 'pocket-kit.home';
const KIT_LAST_KEY = 'pocket-kit.last-panel.v1';
const KIT_TABS_KEY = 'pocket-kit.tabs.v1';
const KIT_TAB_LIMIT = 3;
const KIT_TAB_EVENT = 'pocket-kit:tabs-changed';
// Tab roots the first launch pins: 清单 · 小爱音乐 · 健康. Users edit this on the home page.
const KIT_DEFAULT_TABS = ['local.outing-checklist', 'pocket-kit.xiaoai', 'pocket-kit.health'];
const KIT_HOME_ACCENT = '#6f5cf0';
const KIT_PANELS = new Set([
  'pocket-kit.home',
  'pocket-kit.music',
  'pocket-kit.xiaoai',
  'pocket-kit.xiaoai-control',
  'pocket-kit.health',
  'pocket-kit.beijing-pass',
  'pocket-kit.bill-manager',
  'pocket-kit.cron',
  'shortcuts',
  'local.outing-checklist',
  // The native terminal entry is intentionally excluded: returning to it would
  // auto-open a terminal instead of restoring a normal toolbox page.
]);

function kitStorage() {
  try { return typeof window !== 'undefined' && window.localStorage ? window.localStorage : null; } catch { return null; }
}

function kitLastPanel() {
  try {
    const value = kitStorage()?.getItem(KIT_LAST_KEY);
    return typeof value === 'string' && KIT_PANELS.has(value) ? value : KIT_HOME;
  } catch { return KIT_HOME; }
}

function kitRememberPanel(id) {
  if (typeof id !== 'string' || !KIT_PANELS.has(id)) return;
  try { kitStorage()?.setItem(KIT_LAST_KEY, id); } catch {}
}

// The launcher opens the last normal toolbox page. A stale panel key (for
// example after unloading a feature) falls back to the toolbox home.
function kitOpenLast(ctx) {
  const target = kitLastPanel();
  try { ctx.layout.selectPanel(target); } catch { ctx.layout.selectPanel(KIT_HOME); }
}

// ---- Tool registry: metadata the tab bar needs without rendering the home slot ----
// Each factory gets its own copy of this file, so the registry lives on window.
const KIT_TOOLS = Symbol.for('pocket-kit.tools.v1');
function kitToolMap() {
  try {
    if (!window[KIT_TOOLS]) window[KIT_TOOLS] = new Map();
    return window[KIT_TOOLS];
  } catch { return new Map(); }
}
// meta: { card, title, accent, order, icon: () => svg }
function kitRegisterTool(panel, meta) { kitToolMap().set(panel, { panel, ...meta }); }
function kitTool(panel) { return kitToolMap().get(panel); }
function kitTools() { return [...kitToolMap().values()].sort((a, b) => (a.order || 0) - (b.order || 0)); }

// ---- Tab bar configuration ----
function kitTabs() {
  let list = null;
  try { const raw = kitStorage()?.getItem(KIT_TABS_KEY); if (raw) list = JSON.parse(raw); } catch {}
  if (!Array.isArray(list)) list = KIT_DEFAULT_TABS;
  return list.filter(id => typeof id === 'string' && KIT_PANELS.has(id)).slice(0, KIT_TAB_LIMIT);
}
function kitSaveTabs(list) {
  try { kitStorage()?.setItem(KIT_TABS_KEY, JSON.stringify(list.slice(0, KIT_TAB_LIMIT))); } catch {}
  try { window.dispatchEvent(new Event(KIT_TAB_EVENT)); } catch {}
}
function kitUseTabs() {
  const [tabs, setTabs] = React.useState(kitTabs);
  React.useEffect(() => {
    const reload = () => setTabs(kitTabs());
    window.addEventListener(KIT_TAB_EVENT, reload);
    window.addEventListener('storage', reload);
    return () => { window.removeEventListener(KIT_TAB_EVENT, reload); window.removeEventListener('storage', reload); };
  }, []);
  return tabs;
}

const KIT_HISTORY_KEY = Symbol.for('pocket-kit.history.v1');

function kitPanelDepth(id) {
  if (id === null || id === undefined) return 0;
  if (id === KIT_HOME) return 1;
  return KIT_PANELS.has(id) ? 2 : 0;
}

// Browser/Android back has no history entry to move through while the toolbox
// swaps panels, so it leaves the whole app. Bookmark one entry whenever we go
// one level deeper, then treat back as "up one kit level".
function kitTrackHistory(ctx) {
  const store = ctx.layout?.panelInfo;
  const history = typeof window !== 'undefined' ? window.history : null;
  if (!store?.getSnapshot || !history?.pushState || typeof window.addEventListener !== 'function') return;
  window[KIT_HISTORY_KEY]?.stop?.();
  let last = store.getSnapshot()?.activePanelId ?? null;
  const push = () => { try { history.pushState({'pocket-kit': true}, ''); } catch {} };
  if (kitPanelDepth(last) > 1) push();
  const sync = () => {
    const id = store.getSnapshot()?.activePanelId ?? null;
    const before = kitPanelDepth(last), after = kitPanelDepth(id);
    last = id;
    if (after > before && after > 1) push();
  };
  const unsubscribe = typeof store.subscribe === 'function' ? store.subscribe(sync) : undefined;
  const onPop = () => {
    const depth = kitPanelDepth(store.getSnapshot()?.activePanelId ?? null);
    try {
      if (depth > 1) ctx.layout.selectPanel(KIT_HOME);
    } catch {}
  };
  window.addEventListener('popstate', onPop);
  const entry = {
    document: typeof document !== 'undefined' ? document : undefined,
    stop() { unsubscribe?.(); window.removeEventListener('popstate', onPop); },
  };
  try { window[KIT_HISTORY_KEY] = entry; } catch {}
  return () => {
    if (window[KIT_HISTORY_KEY] === entry) { try { delete window[KIT_HISTORY_KEY]; } catch {} }
    entry.stop();
  };
}

function kitTrackLastPanel(ctx) {
  const store = ctx.layout?.panelInfo;
  if (!store?.getSnapshot) return;
  const sync = () => {
    const id = store.getSnapshot()?.activePanelId;
    if (typeof id === 'string') kitRememberPanel(id);
  };
  sync();
  const unsubscribe = typeof store.subscribe === 'function' ? store.subscribe(sync) : undefined;
  const stopHistory = kitTrackHistory(ctx);
  return () => { unsubscribe?.(); stopHistory?.(); };
}

// ---- Icons ----
function KitChatIcon() {
  return h('svg', { viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 1.8, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true },
    h('path', { d: 'M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v7A2.5 2.5 0 0 1 17.5 15H9l-5 4V5.5z' }),
    h('path', { d: 'M8 8h8M8 11h5' }));
}
function KitHomeIcon() {
  return h('svg', { viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 1.8, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true },
    h('path', { d: 'M4 7h16v14H4z' }), h('path', { d: 'M9 7V3h6v4' }), h('path', { d: 'M4 12h16' }), h('path', { d: 'M10 12v3h4v-3' }));
}
function KitBackIcon() {
  return h('svg', { viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 2.2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }, h('path', { d: 'M15 5l-7 7 7 7' }));
}
function KitPencilIcon() {
  return h('svg', { viewBox: '0 0 24 24', width: 15, height: 15, fill: 'none', stroke: 'currentColor', strokeWidth: 1.8, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true },
    h('path', { d: 'M4 20h4l11-11-4-4L4 16z' }), h('path', { d: 'M13 7l4 4' }));
}

// ---- Tab bar: 首页 · (up to 3 pinned tools) ----
// Every rule is scoped under .kit-tabbar / .kit-fabwrap: page-level control
// resets (.pk-media button, ...) are more specific than a bare .kit-tab and
// would otherwise turn the tabs into bordered boxes.
const KIT_TABBAR_CSS = `.kit-tabbar{flex:none;box-sizing:border-box;display:grid;grid-auto-flow:column;grid-auto-columns:1fr;gap:2px;height:calc(58px + env(safe-area-inset-bottom,0px));padding:6px 6px calc(4px + env(safe-area-inset-bottom,0px));overflow:hidden;border-top:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 9%,transparent);background:color-mix(in srgb,var(--dsw-alias-bg-base) 92%,transparent);backdrop-filter:blur(16px);position:relative;z-index:4}
.kit-tabbar .kit-tab{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:3px;height:100%;min-width:0;min-height:0;padding:0;border:0;background:transparent;color:var(--dsw-alias-label-tertiary);font-family:inherit;font-size:10.5px;font-weight:500;line-height:1.15;cursor:pointer;text-decoration:none}
.kit-tabbar .kit-tab .kit-tab-pill{display:grid;place-items:center;flex:none;width:44px;height:29px;border-radius:15px;color:inherit;transition:background-color .15s,color .15s}
.kit-tabbar .kit-tab .kit-tab-pill svg{width:23px;height:23px}
.kit-tabbar .kit-tab .kit-tab-label{max-width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.kit-tabbar .kit-tab[aria-current=page]{color:var(--dsw-alias-label-primary);font-weight:650}
.kit-tabbar .kit-tab[aria-current=page] .kit-tab-pill{background:color-mix(in srgb,var(--kit-accent) 15%,var(--dsw-alias-bg-base));color:var(--kit-accent)}
.kit-tabbar .kit-tab:focus-visible{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:-2px;border-radius:12px}
@media(prefers-reduced-motion:reduce){.kit-tabbar .kit-tab .kit-tab-pill{transition:none}}
.kit-fabwrap{display:contents}
.kit-fabwrap .kit-fab{position:fixed;right:16px;bottom:calc(72px + env(safe-area-inset-bottom,0px));z-index:5;display:grid;place-items:center;width:46px;height:46px;min-width:0;min-height:0;padding:0;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 12%,transparent);border-radius:50%;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-secondary);box-shadow:0 6px 18px rgb(0 0 0 / .16);cursor:pointer;font-family:inherit}
.kit-fabwrap .kit-fab svg{width:22px;height:22px}
.kit-fabwrap .kit-fab:hover{background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-primary)}
.kit-fabwrap .kit-fab:focus-visible{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:2px}`;

// Pages render this at the bottom of their root section. Tab roots highlight
// themselves; pages opened from the home grid highlight 首页. 会话 is the round
// chat button floating above the bar, so the bar only carries 首页 + pinned tools.
function KitTabBar({ active, open, chat }) {
  const tabs = kitUseTabs();
  const items = [{ id: KIT_HOME, label: '首页', accent: KIT_HOME_ACCENT, icon: KitHomeIcon }];
  for (const id of tabs) {
    const meta = kitTool(id);
    if (meta) items.push({ id, label: meta.title, accent: meta.accent, icon: meta.icon });
  }
  const current = items.some(item => item.id === active) ? active : KIT_HOME;
  const tab = (item, onClick) => h('button', { key: item.id, type: 'button', className: 'kit-tab', style: { '--kit-accent': item.accent },
    'aria-current': current === item.id ? 'page' : undefined, onClick },
    h('span', { className: 'kit-tab-pill' }, h(item.icon)), h('span', { className: 'kit-tab-label' }, item.label));
  return h(React.Fragment, null, h('style', null, KIT_TABBAR_CSS),
    h('div', { className: 'kit-fabwrap' },
      chat ? h('button', { type: 'button', className: 'kit-fab', title: '返回会话', 'aria-label': '返回会话', onClick: chat }, h(KitChatIcon)) : null),
    h('nav', { className: 'kit-tabbar', role: 'navigation', 'aria-label': '工具箱导航' },
      ...items.map(item => tab(item, () => open(item.id)))));
}

// ---- App bar: pinned pages show their icon chip; pages opened from home show a back arrow ----
const KIT_APPBAR_CSS = `.kit-appbar{flex:none;display:flex;align-items:center;gap:2px;height:52px;padding:0 2px;min-width:0}
.kit-appbar .kit-appbar-icon{display:grid;place-items:center;width:28px;height:28px;border-radius:9px;flex:none;margin-left:6px;background:color-mix(in srgb,var(--kit-accent) 14%,var(--dsw-alias-bg-base));color:var(--kit-accent)}
.kit-appbar .kit-appbar-icon svg{width:16px;height:16px}
.kit-appbar .kit-appbar-back{display:grid;place-items:center;width:44px;height:44px;margin-left:-6px;border:0;border-radius:12px;background:transparent;color:var(--dsw-alias-label-primary);cursor:pointer}
.kit-appbar .kit-appbar-back svg{width:24px;height:24px}
.kit-appbar .kit-appbar-back:hover{background:var(--dsw-alias-interactive-bg-hover)}
.kit-appbar h1{flex:1;min-width:0;margin:0 0 0 8px;font-size:17px;font-weight:650;letter-spacing:-.2px;line-height:1.3;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.kit-appbar .kit-appbar-actions{display:flex;align-items:center;gap:2px;margin-left:auto;flex:none}
.kit-appbar .kit-appbar-btn{display:inline-flex;align-items:center;justify-content:center;gap:5px;min-width:36px;height:36px;padding:0 8px;border:0;border-radius:10px;background:transparent;color:var(--kit-accent,var(--dsw-alias-label-primary));font-family:inherit;font-size:14px;font-weight:600;line-height:1;cursor:pointer;white-space:nowrap}
.kit-appbar .kit-appbar-btn svg{width:20px;height:20px}
.kit-appbar .kit-appbar-btn:hover{background:var(--dsw-alias-interactive-bg-hover)}
.kit-appbar .kit-appbar-btn:disabled{opacity:.5;cursor:default}
.kit-appbar :is(button):focus-visible{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:-2px}`;

function KitAppBar({ panel, title, accent, icon, actions, open }) {
  const tabs = kitUseTabs();
  const root = panel === KIT_HOME || tabs.includes(panel);
  return h(React.Fragment, null, h('style', null, KIT_APPBAR_CSS),
    h('header', { className: 'kit-appbar', style: accent ? { '--kit-accent': accent } : undefined },
      root ? (icon ? h('span', { className: 'kit-appbar-icon' }, h(icon)) : null)
        : h('button', { type: 'button', className: 'kit-appbar-back', onClick: () => open(KIT_HOME), 'aria-label': '返回首页', title: '返回首页' }, h(KitBackIcon)),
      h('h1', null, title),
      h('div', { className: 'kit-appbar-actions' }, actions || null)));
}
function KitAppBarButton({ onClick, children, label, disabled }) {
  return h('button', { type: 'button', className: 'kit-appbar-btn', onClick, disabled, 'aria-label': label, title: label }, children, label ? h('span', null, label) : null);
}
