window.__ModuleLoader__.load({
  id: '@local/dsh-deep-link',
  factory() {
    return {
      inject: ['sessions', 'uiWorkspace'],
      apply(ctx) {
        // App 已经停在目标 DSH 页面时直接调用它切换会话，避免整页刷新。
        const open = sessionId => {
          try {
            ctx.uiWorkspace.openSession(sessionId);
            return true;
          } catch {
            return false;
          }
        };
        window.__DSH_DEEP_LINK_OPEN__ = open;
        ctx.effect(() => {
          let session = null;
          try {
            session = new URL(window.location.href).searchParams.get('session');
          } catch {
            session = null;
          }
          let cancelled = false;
          const timers = [];
          if (session === null || !/^session-[A-Za-z0-9-]{8,80}$/.test(session)) {
            return () => {
              if (window.__DSH_DEEP_LINK_OPEN__ === open) delete window.__DSH_DEEP_LINK_OPEN__;
            };
          }
          const opened = () => {
            const row = ctx.sessions.list.getSnapshot()?.byId?.[session];
            return row !== undefined && (row.retainedBy?.mainView ?? 0) > 0;
          };
          const attempt = remaining => {
            if (cancelled || opened()) return;
            try {
              ctx.uiWorkspace.openSession(session);
            } catch {
              // 会话已被删除时保持当前页面，不打断用户。
            }
            if (remaining > 0) {
              timers.push(window.setTimeout(() => attempt(remaining - 1), 400));
            }
          };
          timers.push(window.setTimeout(() => attempt(5), 0));
          return () => {
            cancelled = true;
            for (const timer of timers) window.clearTimeout(timer);
            if (window.__DSH_DEEP_LINK_OPEN__ === open) delete window.__DSH_DEEP_LINK_OPEN__;
          };
        }, 'deep-link: 打开 ?session 指定的会话');
      },
    };
  },
});
