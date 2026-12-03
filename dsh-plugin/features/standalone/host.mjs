// Standalone /toolbox entry: same-origin static shell for the existing
// Pocket Kit client bundle. The DSH client plugin and its entry points stay
// untouched; this route only serves an alternate browser carrier.
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

const assetRoot = new URL('../../dist/standalone/', import.meta.url);
const rootPath = fileURLToPath(assetRoot);
const files = new Map([
  ['index.html', 'text/html; charset=utf-8'],
  ['shell.js', 'text/javascript; charset=utf-8'],
  ['theme.css', 'text/css; charset=utf-8'],
  ['react-runtime.js', 'text/javascript; charset=utf-8'],
  ['pocket-kit.js', 'text/javascript; charset=utf-8'],
]);
const securityHeaders = {
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'no-referrer',
  'X-Frame-Options': 'DENY',
  'Content-Security-Policy': "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; media-src 'self' blob:; font-src 'self' data:; connect-src 'self'; base-uri 'self'; frame-ancestors 'none'",
};

function send(res, status, headers, body) {
  res.writeHead(status, headers);
  if (body === undefined) res.end();
  else res.end(body);
}

export const inject = ['webServer'];

export function apply(ctx) {
  ctx.effect(() => ctx.webServer.register({
    kind: 'prefix',
    path: '/toolbox',
    auth: 'required',
    async handler(request, response) {
      const url = new URL(request.url ?? '/', 'http://dsh.invalid');
      if (url.pathname === '/toolbox') {
        send(response, 308, { Location: `/toolbox/${url.search}`, ...securityHeaders });
        return;
      }
      if (!url.pathname.startsWith('/toolbox/')) {
        send(response, 404, { 'Content-Type': 'text/plain; charset=utf-8', ...securityHeaders }, 'not found');
        return;
      }
      const name = url.pathname.slice('/toolbox/'.length) || 'index.html';
      if (!files.has(name)) {
        send(response, 404, { 'Content-Type': 'text/plain; charset=utf-8', ...securityHeaders }, 'not found');
        return;
      }
      if (request.method !== 'GET' && request.method !== 'HEAD') {
        send(response, 405, { Allow: 'GET, HEAD', ...securityHeaders });
        return;
      }
      let body;
      try {
        body = await readFile(new URL(name, assetRoot));
      } catch (error) {
        const message = error?.code === 'ENOENT'
          ? `迷你壳资源未构建。请在 ${rootPath} 所在的 dsh-plugin 目录运行 npm run build。`
          : '迷你壳资源读取失败。';
        console.error('[toolbox] static asset failed', name, error);
        send(response, error?.code === 'ENOENT' ? 503 : 500, { 'Content-Type': 'text/plain; charset=utf-8', ...securityHeaders }, message);
        return;
      }
      const immutable = name !== 'index.html' && url.searchParams.has('v');
      const headers = {
        'Content-Type': files.get(name),
        'Cache-Control': immutable ? 'public, max-age=31536000, immutable' : 'no-cache',
        ...securityHeaders,
      };
      if (request.method === 'HEAD') send(response, 200, headers);
      else send(response, 200, headers, body);
    },
  }));
}
