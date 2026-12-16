window.__ModuleLoader__.load({
  id: '@local/dsh-session-workspace-label',
  factory(require) {
    const { createElement: h, useSyncExternalStore } = require('react');
    const id = 'session-workspace-label';
    const slot = 'sidebar.session.row.trailing';
    const badge = `nas-kit-${id}`;

    return {
      inject: ['slots', 'locale', 'workspaces'],
      apply(ctx) {
        const t = ctx.locale.bind(id);
        const subscribe = (fn) => ctx.locale.subscribe(fn);
        const localeSnapshot = () => ctx.locale.getSnapshot();
        const workspaces = ctx.workspaces.list;
        const subscribeWorkspaces = (fn) => workspaces.subscribe(fn);
        ctx.effect(() => ctx.locale.register(id, {
          en: { defaultWorkspace: 'Default workspace', workspace: 'Workspace: {name}' },
          zh: { defaultWorkspace: '默认工作区', workspace: '工作区：{name}' },
        }));

        ctx.effect(() => {
          const style = document.createElement('style');
          // The slot also renders in grouped mode. Only flat sessions are top-level
          // rows of the native sidebar tree; grouped sessions sit in a group body.
          style.textContent = `
            .${badge} { display: none; }
            [data-sidebar-list-area] [role="tree"] > span > [data-row-key^="session:"] .${badge} {
              display: inline-block;
              max-inline-size: 88px;
              overflow: hidden;
              text-overflow: ellipsis;
              white-space: nowrap;
              padding: 1px 5px;
              border-radius: 4px;
              color: var(--dsw-alias-label-secondary);
              background-color: color-mix(in srgb, currentColor 9%, transparent);
              font-size: 11px;
              line-height: 1.35;
            }
          `;
          document.head.append(style);
          return () => style.remove();
        });

        function WorkspaceBadge({ sessionId }) {
          const title = useSyncExternalStore(subscribeWorkspaces, () =>
            workspaces.getSnapshot().items.find((workspace) => workspace.sessionIds.includes(sessionId))?.title);
          useSyncExternalStore(subscribe, localeSnapshot);
          if (!title) return null;
          const name = title === 'default-workspace' ? t('defaultWorkspace') : title;
          const label = t('workspace', { name });
          return h('span', { className: badge, title: label, 'aria-label': label }, name);
        }

        ctx.slots.inject(slot, () => ctx.slots.register({ name: slot, id }, WorkspaceBadge));
      },
    };
  },
});
