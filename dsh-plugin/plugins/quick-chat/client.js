window.__ModuleLoader__.load({
  id: '@local/dsh-quick-chat',
  factory() {
    return {
      inject: ['workspaces', 'sessions', 'uiWorkspace'],
      apply(ctx) {
        ctx.effect(() => {
          let disposed = false;
          let pending = false;

          async function openQuickChat(path) {
            pending = true;
            try {
              // 登记已有目录是幂等操作。创建时不传 sessionId，不复用空白草稿。
              const { workspaceId } = await ctx.workspaces.create({ path });
              if (disposed) return;
              const sessionId = await ctx.sessions.create({ workspaceId });
              if (!disposed) ctx.uiWorkspace.openSession(sessionId);
            } catch (error) {
              if (!disposed) window.alert(`无法在「${path}」新建临时问答。请确认目录已在 DSH 宿主上创建，并检查工作区权限。\n${error?.message ?? error}`);
            } finally {
              pending = false;
            }
          }

          function openConfiguredChat() {
            if (pending) return;
            const path = window.__NAS_KIT_QUICK_CHAT_PATH__;
            if (path) void openQuickChat(path);
            else window.alert('尚未加载临时问答配置，请刷新 DSH 页面后重试。');
          }

          // 侧栏顶部和原生快捷键使用无目标入口；项目行和带选项的调用原样透传。
          const navigation = ctx.get('uiWorkspace');
          const originalStartSession = navigation.startSession;
          function startSession(workspaceId, options) {
            if (disposed || workspaceId !== undefined || options !== undefined) {
              return originalStartSession.call(this, workspaceId, options);
            }
            openConfiguredChat();
          }
          navigation.startSession = startSession;

          return () => {
            disposed = true;
            if (navigation.startSession === startSession) {
              navigation.startSession = originalStartSession;
            }
          };
        }, 'nas-kit: 临时问答默认工作区');
      },
    };
  },
});
