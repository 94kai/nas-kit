#!/usr/bin/env node
// 通过 CDP 遥控 NAS 上的一个无头 Chrome，跑飞牛备份里百度网盘的重新授权。
// 零依赖：Node ≥ 22 自带 WebSocket 与 fetch。每次调用一条子命令，活动标签页记在 state.json，
// 截图写成 NAS 上的 PNG；可从远端用 nas.sh 一条一条发指令，也可用 reauth 一键跑完。
//
//   reauth [--notify]           一键：检测授权状态；失效才走授权；要扫码就截图(+SCMax 叫人)并等待；成败可通知
//   check                       只检测：打开备份 → 编辑器 → 看「备份目的地位置」是否显示授权失效 → 取消退出
//   ensure                      127.0.0.1:9333 没有 Chrome 就拉起一个（独立 profile，cookie 可跨周保留）
//   targets / nav <url> / use <url子串>
//   text [max] / find <文字> / clicktext <文字> / click <x> <y> / fill <placeholder> <值> / key <Enter|Tab|Escape>
//   waittext <文字> [ms] / waiturl <子串> [ms] / sleep <ms> / shot <png路径> / eval <js>
//   notify <文字>               用 ~/.scmax-key 发 Server酱 Max 消息
//
// 飞牛登录凭据（会话过期时自助登录）放 ~/.local/share/fnos-reauth/config.json：{"user":"...","pass":"..."}，0600。
// 环境变量可覆盖：REAUTH_PORT、REAUTH_CHROME、REAUTH_DIR。
import { spawn } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { homedir } from 'node:os';
import path from 'node:path';

const PORT = Number(process.env.REAUTH_PORT || 9333), BASE = `http://127.0.0.1:${PORT}`;
const CHROME = process.env.REAUTH_CHROME || '/home/xuekai/tools/visual-browser-chrome/opt/google/chrome/chrome';
const DIR = process.env.REAUTH_DIR || path.join(homedir(), '.local/share/fnos-reauth');
const PROFILE = path.join(DIR, 'chrome-profile'), STATE = path.join(DIR, 'state.json'), CONFIG = path.join(DIR, 'config.json');
const FNOS = 'https://nas.xuekai.top:8888/';

const sleep = ms => new Promise(r => setTimeout(r, ms));
const state = () => existsSync(STATE) ? JSON.parse(readFileSync(STATE, 'utf8')) : {};
const saveState = patch => { mkdirSync(DIR, { recursive: true, mode: 0o700 }); writeFileSync(STATE, JSON.stringify({ ...state(), ...patch })); };
const config = () => existsSync(CONFIG) ? JSON.parse(readFileSync(CONFIG, 'utf8')) : {};
const out = value => process.stdout.write(`${JSON.stringify(value)}\n`);

async function version() {
  try { const r = await fetch(`${BASE}/json/version`, { signal: AbortSignal.timeout(2000) }); return r.ok ? r.json() : null; } catch { return null; }
}
async function ensure() {
  let v = await version();
  if (!v) {
    mkdirSync(PROFILE, { recursive: true, mode: 0o700 });
    const child = spawn(CHROME, ['--headless', `--remote-debugging-port=${PORT}`, '--remote-debugging-address=127.0.0.1', `--user-data-dir=${PROFILE}`,
      '--no-first-run', '--no-default-browser-check', '--disable-gpu', '--disable-dev-shm-usage', '--window-size=1280,800', '--lang=zh-CN', 'about:blank'], { detached: true, stdio: 'ignore' });
    child.unref();
    for (let i = 0; i < 40 && !(v = await version()); i++) await sleep(250);
    if (!v) throw new Error('Chrome 没有在 10 秒内起来');
  }
  return v;
}
async function pages() { return (await (await fetch(`${BASE}/json/list`)).json()).filter(t => t.type === 'page'); }

class CDP {
  constructor(url) { this.url = url; this.id = 0; this.pending = new Map(); this.handlers = new Map(); }
  async connect() {
    this.ws = new WebSocket(this.url);
    await new Promise((res, rej) => { this.ws.onopen = res; this.ws.onerror = () => rej(new Error('CDP WebSocket 连接失败')); });
    this.ws.onmessage = event => {
      const m = JSON.parse(event.data);
      if (m.id) { const p = this.pending.get(m.id); this.pending.delete(m.id); m.error ? p.rej(new Error(m.error.message)) : p.res(m.result); }
      else for (const h of this.handlers.get(m.method) || []) h(m.params, m.sessionId);
    };
  }
  send(method, params = {}, sessionId) {
    const id = ++this.id;
    return new Promise((res, rej) => { this.pending.set(id, { res, rej }); this.ws.send(JSON.stringify({ id, method, params, sessionId })); });
  }
  waitEvent(method, sessionId, timeout = 30000) {
    return new Promise((res, rej) => {
      const t = setTimeout(() => rej(new Error(`等待 ${method} 超时`)), timeout);
      this.handlers.set(method, [...(this.handlers.get(method) || []), (p, s) => { if (s === sessionId) { clearTimeout(t); res(p); } }]);
    });
  }
  close() { this.ws.close(); }
}

async function attach(cdp, targetId) {
  const { sessionId } = await cdp.send('Target.attachToTarget', { targetId, flatten: true });
  await cdp.send('Page.enable', {}, sessionId); await cdp.send('Runtime.enable', {}, sessionId);
  return sessionId;
}
async function evaluate(cdp, s, expression) {
  const r = await cdp.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true }, s);
  if (r.exceptionDetails) throw new Error(`页面脚本出错：${r.exceptionDetails.exception?.description || r.exceptionDetails.text}`);
  return r.result.value;
}
const bodyText = (cdp, s) => evaluate(cdp, s, 'document.body ? document.body.innerText : ""');
async function activeTarget(cdp, create = true) {
  const s = state(), list = await pages();
  const target = list.find(t => t.id === s.targetId);
  if (target) return target;
  if (!create) return null;
  const { targetId } = await cdp.send('Target.createTarget', { url: 'about:blank' });
  saveState({ targetId });
  return (await pages()).find(t => t.id === targetId);
}
async function navigate(cdp, s, url) {
  const loaded = cdp.waitEvent('Page.loadEventFired', s, 30000);
  await cdp.send('Page.navigate', { url }, s); await loaded; await sleep(300);
}
// 页面侧：按「自身文字」找元素；只算可见、且中心点能被 elementFromPoint 命中的（排除被弹层盖住的）。
const pageQuery = (text, exact, scroll) => `(()=>{
  const want=${JSON.stringify(text)};
  const vis=e=>{const r=e.getBoundingClientRect();return r.width>0&&r.height>0};
  const own=e=>[...e.childNodes].filter(n=>n.nodeType===3).map(n=>n.textContent).join('').trim();
  const match=e=>${exact ? 'own(e)===want' : '(own(e).includes(want)||e.textContent.trim()===want)'};
  const hit=e=>{const r=e.getBoundingClientRect();const t=document.elementFromPoint(r.x+r.width/2,r.y+r.height/2);return !!t&&(t===e||e.contains(t))};
  const all=[...document.querySelectorAll('body *')].filter(e=>vis(e)&&match(e));
  ${scroll ? `let e=null;for(const c of all){c.scrollIntoView({block:'center',inline:'center'});if(hit(c)){e=c;break;}}if(!e)return null;const r=e.getBoundingClientRect();return {tag:e.tagName,text:own(e).slice(0,40),x:Math.round(r.x+r.width/2),y:Math.round(r.y+r.height/2)};`
             : `return all.filter(hit).slice(0,5).map(e=>{const r=e.getBoundingClientRect();return {tag:e.tagName,text:own(e).slice(0,40),x:Math.round(r.x+r.width/2),y:Math.round(r.y+r.height/2),w:Math.round(r.width),h:Math.round(r.height)}});`}
})()`;
async function clickAt(cdp, s, x, y) {
  await cdp.send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y }, s);
  await cdp.send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 }, s);
  await cdp.send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 }, s);
}
async function clickText(cdp, s, text, exactOnly = false) {
  const p = await evaluate(cdp, s, pageQuery(text, true, true)) || (exactOnly ? null : await evaluate(cdp, s, pageQuery(text, false, true)));
  if (!p) throw new Error(`没找到可点中的「${text}」`);
  await clickAt(cdp, s, p.x, p.y);
  return p;
}
async function waitFor(pred, timeout = 3000, step = 200) { const until = Date.now() + timeout; while (Date.now() < until) { if (await pred()) return true; await sleep(step); } return false; }
async function fill(cdp, s, placeholder, value) {
  const ok = await evaluate(cdp, s, `(()=>{const i=[...document.querySelectorAll('input,textarea')].find(i=>i.placeholder===${JSON.stringify(placeholder)}&&i.offsetParent!==null);if(!i)return false;i.focus();i.select&&i.select();return true;})()`);
  if (!ok) throw new Error(`没找到输入框「${placeholder}」`);
  await cdp.send('Input.insertText', { text: value }, s);
}
async function waitText(cdp, s, text, timeout = 15000) {
  const until = Date.now() + timeout;
  while (Date.now() < until) { if ((await bodyText(cdp, s)).includes(text)) return true; await sleep(400); }
  throw new Error(`等文字「${text}」超时`);
}
async function shot(cdp, s, file) { const { data } = await cdp.send('Page.captureScreenshot', { format: 'png' }, s); writeFileSync(file, Buffer.from(data, 'base64')); return file; }
async function notifyUser(text) {
  const key = readFileSync(path.join(homedir(), '.scmax-key'), 'utf8').trim();
  const match = /^scx-(\d+)-[A-Za-z0-9]{20,}$/.exec(key);
  if (!match) throw new Error('~/.scmax-key 无效');
  const short = text.length <= 200 ? text : `${text.slice(0, 199)}…`;
  const r = await fetch(`https://${match[1]}.max.ft07.com/v1/send`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${key}` },
    body: JSON.stringify({ title: '飞牛 · 百度网盘重新授权', short, desp: text, tags: ['家庭', '飞牛', '提醒'] }),
    signal: AbortSignal.timeout(10000),
  });
  const body = await r.json().catch(() => ({}));
  if (!r.ok || !body.pushid) throw new Error(`SCMax 返回 HTTP ${r.status}`);
}
const KEYS = { Enter: [13, 'Enter'], Tab: [9, 'Tab'], Escape: [27, 'Escape'] };

// ---- 飞牛侧流程 ----
async function fnosSession(cdp) {
  // 活动页若不是飞牛就新开/导航到飞牛；返回 sessionId
  const list = await pages();
  let target = list.find(t => t.id === state().targetId && t.url.includes('nas.xuekai.top')) || list.find(t => t.url.includes('nas.xuekai.top'));
  if (!target) { const { targetId } = await cdp.send('Target.createTarget', { url: 'about:blank' }); target = (await pages()).find(t => t.id === targetId); }
  saveState({ targetId: target.id });
  const s = await attach(cdp, target.id);
  if (!(await evaluate(cdp, s, 'location.href')).startsWith(FNOS)) await navigate(cdp, s, FNOS); else await navigate(cdp, s, FNOS);
  if ((await evaluate(cdp, s, 'location.href')).includes('/login')) {
    const { user, pass } = config();
    if (!user || !pass) throw new Error('飞牛处于登录页，且 ~/.local/share/fnos-reauth/config.json 没有 user/pass');
    await fill(cdp, s, '用户名', user); await fill(cdp, s, '密码', pass);
    await clickText(cdp, s, '保持登录'); await clickText(cdp, s, '登录');
    await waitText(cdp, s, '文件管理', 20000); await sleep(800);
  }
  return s;
}
async function openBackup(cdp, s) {
  if (!(await bodyText(cdp, s)).includes('备份飞牛任务')) { await clickText(cdp, s, '备份'); await waitText(cdp, s, '备份飞牛任务', 15000); await sleep(500); }
  if (!(await bodyText(cdp, s)).includes('备份百度网盘')) throw new Error('备份列表里没有「备份百度网盘」任务');
}
async function openBaiduEditor(cdp, s) {
  // 失效态：卡片上的「重新授权」直接打开编辑器。成功态（上次运行成功）卡片没有链接，走 ⋯ 菜单的「设置」；
  // 页面加载后卡片会重绘一次，坐标可能失效，所以等菜单真正出现再点，整段最多重试 3 次、每次重取坐标。
  for (let attempt = 0; attempt < 3; attempt++) {
    try { await clickText(cdp, s, '重新授权', true); }
    catch {
      const menu = await evaluate(cdp, s, `(()=>{const strong=[...document.querySelectorAll('strong')].find(x=>x.textContent.trim()==='备份百度网盘');if(!strong)return null;let c=strong;for(let i=0;i<6&&c&&c.querySelectorAll('button').length<2;i++)c=c.parentElement;const b=c?[...c.querySelectorAll('button')]:[];if(b.length<2)return null;const r=b[1].getBoundingClientRect();return {x:Math.round(r.x+r.width/2),y:Math.round(r.y+r.height/2)}})()`);
      if (!menu) throw new Error('没找到「备份百度网盘」卡片的 ⋯ 菜单按钮');
      await clickAt(cdp, s, menu.x, menu.y);
      if (!(await waitFor(async () => (await evaluate(cdp, s, pageQuery('设置', true, false))).length > 0, 3000))) continue;
      await clickText(cdp, s, '设置', true);   // 菜单项：设置 | 执行记录 | 禁用 | 删除
    }
    try { await waitText(cdp, s, '备份目的地位置', 8000); await sleep(300); return; } catch { await sleep(500); }
  }
  throw new Error('打不开「备份百度网盘」的编辑器（⋯ → 设置 重试 3 次未成功）');
}
async function destinationStatus(cdp, s) {
  return evaluate(cdp, s, `(()=>{const leaf=[...document.querySelectorAll('body *')].find(e=>e.children.length===0&&e.textContent.trim()==='备份目的地位置');if(!leaf)return {state:'unknown'};let p=leaf;for(let i=0;i<4&&p;i++)p=p.parentElement;const t=p.innerText;if(t.includes('第三方授权信息失效'))return {state:'expired'};return {state:'ok',detail:t.replace(/\\s+/g,' ').slice(0,80)}})()`);
}
async function closeEditor(cdp, s, button) { try { await clickText(cdp, s, button); await sleep(600); } catch {} }

async function runReauth(cdp, { notify, qrWaitMs = 15 * 60000 } = {}) {
  const s = await fnosSession(cdp);
  await openBackup(cdp, s);
  await openBaiduEditor(cdp, s);
  let status = await destinationStatus(cdp, s);
  if (status.state === 'ok') {
    await closeEditor(cdp, s, '取消');
    const result = { result: 'ok', detail: status.detail };
    if (notify) await notifyUser(`百度网盘授权正常：${status.detail}。今天 16:00 的备份不用管。`);
    return result;
  }
  if (status.state !== 'expired') throw new Error('无法判断授权状态（没找到备份目的地位置）');

  // 失效 → 点编辑器里红字「重新授权」（卡片的被弹层盖住，hit-test 会排除）
  await clickText(cdp, s, '重新授权');
  let baidu = null;
  for (let i = 0; i < 30 && !baidu; i++) { await sleep(500); baidu = (await pages()).find(t => t.url.includes('openapi.baidu.com')); }
  if (!baidu) throw new Error('点「重新授权」后没有打开百度授权页');
  const bs = await attach(cdp, baidu.id);
  saveState({ targetId: baidu.id });
  await sleep(2000);
  let qr = null;
  if (/扫码登录/.test(await bodyText(cdp, bs))) {
    qr = `/tmp/fnos-reauth-qr-${Date.now()}.png`;
    await shot(cdp, bs, qr);
    if (notify) await notifyUser(`百度网盘授权需要你扫码：二维码已截到 NAS 的 ${qr}，请 10 分钟内用百度 App 扫一下（本机 DSH 会话里也会显示）。`);
  }
  const until = Date.now() + qrWaitMs;
  while (Date.now() < until) {
    await sleep(3000);
    const cur = (await pages()).find(t => t.id === baidu.id);
    if (!cur || cur.url.includes('oauth.html') || cur.url.includes('nas.xuekai.top')) break;
    const t = await bodyText(cdp, bs).catch(() => '');
    if (/同意|授权/.test(t) && (await evaluate(cdp, bs, pageQuery('同意', true, false))).length) { await clickText(cdp, bs, '同意').catch(() => {}); }
  }
  saveState({ targetId: (await pages()).find(t => t.url.includes('nas.xuekai.top'))?.id || state().targetId });
  await sleep(1500);
  status = await destinationStatus(cdp, s);
  if (status.state !== 'ok') throw new Error(`授权后目的地仍显示：${JSON.stringify(status)}`);
  await closeEditor(cdp, s, '确认');
  const result = { result: 'reauthorized', detail: status.detail, qr };
  if (notify) await notifyUser(`百度网盘授权已恢复：${status.detail}。`);
  return result;
}

async function main() {
  const [cmd, ...args] = process.argv.slice(2);
  if (!cmd || cmd === 'help') { console.log(readFileSync(new URL(import.meta.url), 'utf8').split('\n').slice(2, 17).map(l => l.replace(/^\/\/ ?/, '')).join('\n')); return; }
  if (cmd === 'notify') { await notifyUser(args.join(' ')); return out({ ok: true, sent: true }); }
  const v = await ensure();
  const cdp = new CDP(v.webSocketDebuggerUrl);
  await cdp.connect();
  try {
    if (cmd === 'reauth' || cmd === 'check') {
      const result = cmd === 'check' ? await (async () => { const s = await fnosSession(cdp); await openBackup(cdp, s); await openBaiduEditor(cdp, s); const st = await destinationStatus(cdp, s); await closeEditor(cdp, s, '取消'); return st; })() : await runReauth(cdp, { notify: args.includes('--notify') });
      return out({ ok: true, ...result });
    }
    if (cmd === 'ensure') return out({ ok: true, browser: v.Browser, port: PORT });
    if (cmd === 'targets') return out({ ok: true, active: state().targetId || null, pages: (await pages()).map(t => ({ id: t.id, url: t.url.slice(0, 120), title: t.title })) });
    if (cmd === 'use') { const t = (await pages()).find(x => x.url.includes(args[0]) || x.title.includes(args[0])); if (!t) throw new Error(`没有 URL/标题含「${args[0]}」的页面`); saveState({ targetId: t.id }); return out({ ok: true, url: t.url.slice(0, 160), title: t.title }); }
    if (cmd === 'nav') { const target = await activeTarget(cdp), s = await attach(cdp, target.id); await navigate(cdp, s, args[0]); return out({ ok: true, title: await evaluate(cdp, s, 'document.title'), url: await evaluate(cdp, s, 'location.href') }); }
    const target = await activeTarget(cdp, false);
    if (!target) throw new Error('没有活动页，先 nav <url>');
    const s = await attach(cdp, target.id);
    switch (cmd) {
      case 'text': return out({ ok: true, text: (await bodyText(cdp, s)).slice(0, Number(args[0]) || 3000) });
      case 'find': return out({ ok: true, found: await evaluate(cdp, s, pageQuery(args[0], true, false)) });
      case 'clicktext': return out({ ok: true, clicked: await clickText(cdp, s, args[0]) });
      case 'click': return out({ ok: true }, await clickAt(cdp, s, Number(args[0]), Number(args[1])));
      case 'fill': await fill(cdp, s, args[0], args[1]); return out({ ok: true });
      case 'key': { const [vk, code] = KEYS[args[0]] || []; if (!vk) throw new Error('不支持的按键'); await cdp.send('Input.dispatchKeyEvent', { type: 'keyDown', key: args[0], code, windowsVirtualKeyCode: vk }, s); await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', key: args[0], code, windowsVirtualKeyCode: vk }, s); return out({ ok: true }); }
      case 'waittext': await waitText(cdp, s, args[0], Number(args[1]) || 60000); return out({ ok: true, url: await evaluate(cdp, s, 'location.href') });
      case 'waiturl': { const until = Date.now() + (Number(args[1]) || 60000); while (Date.now() < until) { const url = await evaluate(cdp, s, 'location.href'); if (url.includes(args[0])) return out({ ok: true, url }); await sleep(500); } throw new Error(`等 URL「${args[0]}」超时`); }
      case 'sleep': await sleep(Number(args[0]) || 0); return out({ ok: true });
      case 'shot': return out({ ok: true, file: await shot(cdp, s, args[0]) });
      case 'eval': return out({ ok: true, value: await evaluate(cdp, s, args.join(' ')) });
      default: throw new Error(`不认识的命令：${cmd}`);
    }
  } finally { cdp.close(); }
}

main().catch(async error => {
  if (process.argv.includes('--notify')) { try { await notifyUser(`百度网盘授权巡检失败：${error.message}`); } catch {} }
  out({ ok: false, error: error.message }); process.exit(1);
});
