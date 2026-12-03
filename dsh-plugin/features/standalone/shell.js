// Minimal standalone host for the Pocket Kit client bundle.
// The bundle is the same dist/client.js that DSH loads; this file only
// implements the small ctx surface it uses (slots, layout, locale, effect).
(function () {
  'use strict';

  var React = window.React;
  var ReactDOM = window.ReactDOM;
  var rootElement = document.getElementById('root');

  function fatal(message) {
    console.error('[toolbox]', message);
    if (!rootElement) return;
    rootElement.textContent = '';
    var box = document.createElement('section');
    box.className = 'pk-standalone-external';
    var title = document.createElement('h1');
    title.textContent = '工具箱暂时无法打开';
    var text = document.createElement('p');
    text.textContent = String(message);
    var link = document.createElement('a');
    link.className = 'pk-standalone-button';
    link.href = new URL('../', window.location.href).href;
    link.textContent = '打开完整 DSH';
    box.append(title, text, link);
    rootElement.append(box);
  }

  if (!React || !ReactDOM || typeof ReactDOM.createRoot !== 'function') {
    fatal('React 运行时没有加载。');
    return;
  }

  var h = React.createElement;
  var registrations = new Map();
  var panels = new Map();
  var cards = [];
  var overlays = [];
  var cleanups = [];
  var dictionaries = new Map();
  var localeSnapshot = { active: 'zh' };

  var activePanelId = null;
  var externalPage = null;
  var panelSnapshot = { activePanelId: null };
  var panelListeners = new Set();

  window.__ModuleLoader__ = {
    load: function (registration) {
      if (registration && typeof registration.id === 'string') registrations.set(registration.id, registration);
    }
  };

  function requireModule(specifier) {
    if (specifier === 'react') return React;
    throw new Error('standalone: unknown module ' + specifier);
  }

  function notifyPanels() {
    panelListeners.forEach(function (listener) {
      try { listener(); } catch (error) { console.error('[toolbox] panel listener failed', error); }
    });
  }

  function updatePanel(id) {
    activePanelId = id;
    window.__pkStandalonePanel = activePanelId;
    panelSnapshot = { activePanelId: activePanelId };
    notifyPanels();
  }

  function dshUrl(query) {
    var url = new URL('../', window.location.href);
    if (query) url.search = query;
    return url.href;
  }

  function openDsh() {
    window.location.assign(dshUrl());
  }

  function selectPanel(id) {
    if (id === null || id === undefined) {
      openDsh();
      return;
    }
    if (id === 'pocket-kit.native-terminal') {
      externalPage = 'terminal';
      try { history.pushState({ 'pocket-kit-standalone': 'terminal' }, ''); } catch (error) {}
      updatePanel(id);
      return;
    }
    externalPage = null;
    if (!panels.has(id)) id = 'pocket-kit.home';
    updatePanel(id);
  }

  window.__pkStandalone = true;
  window.__pkStandalonePanel = activePanelId;
  window.__pkStandaloneHome = function () { selectPanel('pocket-kit.home'); };

  function localeFor(namespace) {
    var bag = dictionaries.get(namespace) || {};
    var dictionary = bag[localeSnapshot.active] || bag.zh || bag.en || {};
    return function translate(key) {
      return Object.prototype.hasOwnProperty.call(dictionary, key) ? dictionary[key] : key;
    };
  }

  var locale = {
    register: function (namespace, first, second) {
      var bag = dictionaries.get(namespace) || {};
      if (typeof first === 'string') bag[first] = second || {};
      else if (first && typeof first === 'object') Object.assign(bag, first);
      dictionaries.set(namespace, bag);
    },
    bind: function (namespace) { return localeFor(namespace); },
    subscribe: function () { return function () {}; },
    getSnapshot: function () { return localeSnapshot; }
  };

  function disposeEntry(entry) {
    if (typeof entry === 'function') cleanups.push(entry);
  }

  var slots = {
    inject: function (name, callback) {
      var dispose;
      try { dispose = callback(); } catch (error) {
        console.error('[toolbox] slot inject failed: ' + name, error);
      }
      disposeEntry(dispose);
      return dispose || function () {};
    },
    register: function (desc, component) {
      if (!desc || typeof desc.name !== 'string' || typeof component !== 'function') return function () {};
      if (desc.name === 'main' && typeof desc.key === 'string') {
        panels.set(desc.key, { component: component, locale: desc.locale });
      } else if (desc.name === 'local.pocket-kit.home.tool') {
        cards.push({ id: desc.id || desc.key || String(cards.length), order: Number(desc.order) || 0, component: component, locale: desc.locale });
      } else if (desc.name === 'shell.overlay') {
        overlays.push({ id: desc.id || desc.key || String(overlays.length), order: Number(desc.order) || 0, component: component, locale: desc.locale });
      }
      return function () {
        if (desc.name === 'main' && panels.get(desc.key) && panels.get(desc.key).component === component) panels.delete(desc.key);
        else if (desc.name === 'local.pocket-kit.home.tool') {
          var cardIndex = cards.findIndex(function (card) { return card.component === component; });
          if (cardIndex !== -1) cards.splice(cardIndex, 1);
        } else if (desc.name === 'shell.overlay') {
          var overlayIndex = overlays.findIndex(function (overlay) { return overlay.component === component; });
          if (overlayIndex !== -1) overlays.splice(overlayIndex, 1);
        }
      };
    }
  };

  var layout = {
    panelInfo: {
      getSnapshot: function () { return panelSnapshot; },
      subscribe: function (listener) {
        panelListeners.add(listener);
        return function () { panelListeners.delete(listener); };
      }
    },
    selectPanel: selectPanel,
    beginNavigation: function () { return new AbortController().signal; }
  };

  var ctx = {
    slots: slots,
    layout: layout,
    locale: locale,
    effect: function (callback) {
      try { disposeEntry(callback()); } catch (error) { console.error('[toolbox] effect failed', error); }
    }
  };

  function renderSlot(name, extra) {
    if (name !== 'local.pocket-kit.home.tool') return [];
    return cards.slice().sort(function (a, b) { return a.order - b.order; }).map(function (card) {
      return h(card.component, Object.assign({}, extra, { key: card.id, t: localeFor(card.locale) }));
    });
  }

  function ExternalPage() {
    return h('section', { className: 'pk-standalone-external' },
      h('h1', null, '终端'),
      h('p', null, '终端依赖 DSH 的原生侧栏，迷你壳里不直接运行。'),
      h('div', { className: 'pk-standalone-actions' },
        h('a', { className: 'pk-standalone-button', href: dshUrl('?toolbox=1') }, '在 DSH 中打开工具箱'),
        h('button', { className: 'pk-standalone-button', type: 'button', onClick: function () { externalPage = null; selectPanel('pocket-kit.home'); } }, '返回工具箱首页')
      ));
  }

  function ErrorPanel(props) {
    return h('section', { className: 'pk-standalone-external' },
      h('h1', null, '工具箱暂时无法打开'),
      h('p', null, String(props.message || '未知错误')),
      h('div', { className: 'pk-standalone-actions' },
        h('a', { className: 'pk-standalone-button', href: dshUrl('?toolbox=1') }, '打开完整 DSH')
      ));
  }

  class ErrorBoundary extends React.Component {
    constructor(props) {
      super(props);
      this.state = { error: null };
    }
    static getDerivedStateFromError(error) {
      return { error: error };
    }
    componentDidCatch(error, info) {
      console.error('[toolbox] render failed', error, info);
    }
    render() {
      return this.state.error
        ? h(ErrorPanel, { message: this.state.error && this.state.error.message ? this.state.error.message : String(this.state.error) })
        : this.props.children;
    }
  }

  function Shell() {
    var snapshot = React.useSyncExternalStore(
      layout.panelInfo.subscribe,
      layout.panelInfo.getSnapshot
    );
    var panel = snapshot.activePanelId ? panels.get(snapshot.activePanelId) : null;
    var content;
    if (externalPage === 'terminal') content = h(ExternalPage);
    else if (panel) content = h(panel.component, {
      t: localeFor(panel.locale),
      renderSlot: renderSlot,
      open: selectPanel,
      chat: openDsh
    });
    else content = h(ErrorPanel, { message: '没有可显示的面板。' });
    var overlayNodes = overlays.slice().sort(function (a, b) { return a.order - b.order; }).map(function (entry) {
      return h(entry.component, { key: entry.id, t: localeFor(entry.locale) });
    });
    return h(React.Fragment, null, content, overlayNodes);
  }

  function boot() {
    if (!rootElement) return;
    var registration = registrations.get('@local/pocket-kit');
    if (!registration) {
      fatal('工具箱 bundle 没有注册。请确认 /toolbox/pocket-kit.js 已构建。');
      return;
    }
    var root = ReactDOM.createRoot(rootElement);
    var plugin;
    try {
      plugin = registration.factory(requireModule);
      plugin.apply(ctx);
    } catch (error) {
      root.render(h(ErrorPanel, { message: error && error.message ? error.message : String(error) }));
      console.error('[toolbox] boot failed', error);
      return;
    }
    var requestedPanel = new URLSearchParams(window.location.search).get('panel');
    if (requestedPanel && (panels.has(requestedPanel) || requestedPanel === 'pocket-kit.native-terminal')) selectPanel(requestedPanel);
    else if (!activePanelId) selectPanel('pocket-kit.home');
    if (!panels.has('pocket-kit.home') && !externalPage) {
      root.render(h(ErrorPanel, { message: '首页面板没有注册。' }));
      return;
    }
    root.render(h(ErrorBoundary, null, h(Shell)));
  }

  window.addEventListener('popstate', function () {
    if (externalPage === 'terminal') {
      externalPage = null;
      selectPanel('pocket-kit.home');
    }
  });

  if (document.readyState === 'complete') boot();
  else document.addEventListener('DOMContentLoaded', boot, { once: true });
})();
