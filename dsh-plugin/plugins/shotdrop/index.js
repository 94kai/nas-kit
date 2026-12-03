// Host 半边：接收 Android App 原生层发来的截图（POST），只在内存里保留最新一张待领，
// 由打开的 DSH 页面长轮询领走（GET）后贴进当前会话的输入框附件区。
// 不落盘、不进会话、不记日志；DSH 重启即清空。
export const inject = ['connection'];

const MAX_IMAGE_BYTES = 15 * 1024 * 1024;
const MAX_BODY = Math.ceil(MAX_IMAGE_BYTES * 4 / 3) + 4096;
const LONG_POLL_MS = 20_000;
const KEEP_MS = 10 * 60_000;
const MEDIA_TYPES = new Set(['image/png', 'image/jpeg', 'image/webp', 'image/gif']);
const headers = { 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' };
const json = (value, status = 200) => Response.json(value, { status, headers });

async function readJson(request) {
  const reader = request.body?.getReader();
  if (!reader) return null;
  const chunks = [];
  let size = 0;
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > MAX_BODY) { await reader.cancel(); return null; }
    chunks.push(Buffer.from(value));
  }
  try { return JSON.parse(Buffer.concat(chunks).toString('utf8')); }
  catch { return null; }
}

/** 显示名只留文件名部分，限制长度，不保留设备路径。 */
function displayName(value) {
  const name = String(value ?? '').split(/[\\/]/).pop().trim().slice(0, 80);
  return name || 'screenshot.png';
}

export function apply(ctx) {
  let pending = null;
  let seq = 0;
  /** 等待中的长轮询：resolve → 是否来自 App 内 WebView（优先领取）。 */
  const waiters = new Map();

  const due = after => (pending && pending.seq > after && Date.now() - pending.receivedAt < KEEP_MS ? pending : null);
  const wake = () => {
    if (waiters.size === 0) return;
    const preferred = [...waiters].filter(([, prefer]) => prefer);
    for (const [resolve] of preferred.length ? preferred : [...waiters]) { waiters.delete(resolve); resolve(); }
  };

  const handler = async request => {
    const url = new URL(request.url);
    if (request.method === 'GET') {
      if (request.headers.get('x-shotdrop') !== '1') return json({ message: '缺少来源标记' }, 403);
      const after = Number(url.searchParams.get('after')) || 0;
      let ready = due(after);
      if (!ready) {
        let timer;
        await new Promise(resolve => {
          waiters.set(resolve, url.searchParams.get('webview') === '1');
          timer = setTimeout(() => { waiters.delete(resolve); resolve(); }, LONG_POLL_MS);
        });
        clearTimeout(timer);
        ready = due(after);
      }
      if (!ready) return json({ seq: after, image: null });
      pending = null;
      return json(ready);
    }
    if (request.method !== 'POST') return json({ message: '仅支持 GET / POST' }, 405);
    const site = request.headers.get('sec-fetch-site');
    if (request.headers.get('x-shotdrop') !== '1' || (site && !['same-origin', 'none'].includes(site))) return json({ message: '请从 App 内操作' }, 403);
    if (request.headers.get('content-type')?.split(';')[0].trim().toLowerCase() !== 'application/json') return json({ message: '需要 JSON 请求' }, 415);
    const body = await readJson(request);
    if (!body || typeof body !== 'object') return json({ message: '请求不是有效的 JSON 或超过大小限制' }, 400);
    const mediaType = String(body.mediaType ?? '');
    const data = typeof body.data === 'string' ? body.data : '';
    if (!MEDIA_TYPES.has(mediaType) || !/^[A-Za-z0-9+/]+={0,2}$/.test(data)) return json({ message: '图片格式不受支持' }, 415);
    if (Math.floor(data.length * 3 / 4) > MAX_IMAGE_BYTES) return json({ message: '图片超过 15 MiB' }, 413);
    pending = { seq: ++seq, mediaType, data, name: displayName(body.name), takenAt: Number(body.takenAt) || undefined, receivedAt: Date.now() };
    wake();
    return json({ accepted: true });
  };

  ctx.effect(() => ctx.connection.fetch.register({ path: '/api/shotdrop', methods: ['GET', 'POST'], requestBody: 'buffered', fetch: handler }));
}
