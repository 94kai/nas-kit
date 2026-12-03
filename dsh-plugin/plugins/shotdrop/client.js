// Client 半边：长轮询领取 Host 暂存的截图，把图片作为草稿附件放进当前主视图会话的输入框。
// 不自动发送；附件走 DSH 自己的图片上传链路，和手动选图完全一样。
window.__ModuleLoader__.load({
  id: '@local/shotdrop',
  factory(require) {
    const React = require('react');
    const HOLD_MS = 60_000, RETRY_MS = 3000, MISSING_MS = 12000;
    const IN_WEBVIEW = /;\s*wv\)/.test(navigator.userAgent);
    const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
    const onceVisible = () => document.visibilityState === 'visible' ? Promise.resolve()
      : new Promise(resolve => document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') resolve(); }, { once: true }));

    return {
      inject: ['slots'],
      apply(ctx) {
        let current = null;   // 当前主视图会话 id，由 shell.overlay 里的空组件持续发布
        let held = null;      // 领到了但当前没有输入框可放的图片
        let stopped = false, inFlight = null;

        function currentSession(useSessions) {
          const sessions = (useSessions || (fn => fn({})))(state => state);
          return Object.values(sessions?.byId || {}).find(session => (session.retainedBy?.mainView || 0) > 0);
        }

        function Anchor(props) {
          const sessionId = currentSession(props.useSessions)?.id;
          React.useEffect(() => {
            current = sessionId ? { sessionId } : null;
            if (current && held && Date.now() - held.at < HOLD_MS) { const payload = held; held = null; attach(sessionId, payload); }
            else if (held && Date.now() - held.at >= HOLD_MS) held = null;
            return () => { current = null; };
          }, [sessionId]);
          return null;
        }
        ctx.slots.inject('shell.overlay', () => ctx.slots.register({ name: 'shell.overlay', id: 'shotdrop.anchor', order: 90 }, Anchor));

        async function attach(sessionId, payload) {
          try {
            const conversation = ctx.get('conversation'), sessions = ctx.get('sessions');
            if (!conversation?.createDrafts || !sessions?.scope) throw new Error('conversation service unavailable');
            const binary = atob(payload.data), bytes = new Uint8Array(binary.length);
            for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
            const file = new File([bytes], payload.name || 'screenshot.png', { type: payload.mediaType });
            // 普通会话走图片上传收据；子会话续写则随消息内联，与手动选图的判定一致。
            const ordinary = sessions.binding(sessionId)?.session.getSnapshot().subagent === null;
            const drafts = conversation.createDrafts(sessionId, [file], ordinary);
            const shell = conversation.input.for(sessions.scope(sessionId));
            if (!shell?.addAttachments(drafts.map(draft => draft.id))) conversation.releaseDraftAttachments(drafts);
          } catch (error) { console.error('[shotdrop] 贴入附件失败', error); }
        }

        async function poll() {
          for (;;) {
            if (stopped) return;
            if (document.visibilityState !== 'visible') { await onceVisible(); continue; }
            inFlight = new AbortController();
            try {
              const url = new URL('api/shotdrop', document.baseURI);
              if (IN_WEBVIEW) url.searchParams.set('webview', '1');
              const response = await fetch(url, { method: 'GET', credentials: 'same-origin', cache: 'no-store', headers: { 'X-Shotdrop': '1' }, signal: inFlight.signal });
              if (response.status === 404) { await sleep(MISSING_MS); continue; }
              if (!response.ok) { await sleep(RETRY_MS); continue; }
              const payload = await response.json();
              if (payload?.data) {
                if (current) attach(current.sessionId, payload);
                else { held = { ...payload, at: Date.now() }; }
              }
            } catch (error) {
              if (stopped) return;
              await sleep(RETRY_MS);
            }
          }
        }

        ctx.effect(() => {
          poll();
          return () => { stopped = true; inFlight?.abort(); };
        });
      },
    };
  },
});
