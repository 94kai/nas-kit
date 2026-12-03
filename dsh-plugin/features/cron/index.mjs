import path from 'node:path';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { appendFile, mkdir, open, readFile, rename, unlink, writeFile } from 'node:fs/promises';
import { userInfo } from 'node:os';

// 定时任务：以运行 DSH 的用户身份管理 NAS 上的 crontab。
// .local/data/cron/jobs.json 是唯一事实来源；每次写入后整个覆盖 crontab，
// 覆盖前先检查 crontab 里是否有工具箱之外的外来条目，有则拒绝，除非显式 force。
const execFileAsync = promisify(execFile);
const ROOT = '/api/modules/cron';
const FIELDS = ['name', 'schedule', 'command', 'enabled', 'force'];
const NAME = /^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$/;
const FIELD = /^[\d*/,?-]+$/;
const HEADER = [
  '# Pocket Kit 定时任务 —— 由工具箱「定时任务」生成，别手改；要改任务请在工具箱里改',
  'SHELL=/bin/sh',
  'PATH=/usr/local/bin:/usr/bin:/bin',
  'LANG=C.UTF-8',
  'MAILTO=""',
].join('\n');
const fail = (message, status = 400) => Object.assign(new Error(message), { status });

export class CronModule {
  constructor({ dataDir }) {
    this.dir = path.join(dataDir, 'cron');
    this.file = path.join(this.dir, 'jobs.json');
    this.log = path.join(this.dir, 'cron.log');
    this.running = new Set();
    this.closed = false;
  }

  async initialize() {
    await mkdir(this.dir, { recursive: true, mode: 0o700 });
    try {
      this.store = JSON.parse(await readFile(this.file, 'utf8'));
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
      this.store = { version: 1, jobs: [] };
      await this.write();
    }
    if (this.store.version !== 1 || !Array.isArray(this.store.jobs)) throw fail('任务文件格式无效，请检查 .local/data/cron/jobs.json', 500);
  }

  async write() {
    const tmp = `${this.file}.tmp`;
    await writeFile(tmp, `${JSON.stringify(this.store, null, 2)}\n`, { mode: 0o600 });
    await rename(tmp, this.file);
  }

  async crontab(args) {
    try {
      const { stdout } = await execFileAsync('crontab', args, { timeout: 10000, maxBuffer: 1024 * 1024 });
      return stdout;
    } catch (error) {
      if (args[0] === '-l' && /no crontab for/i.test(`${error.stderr}${error.message}`)) return '';
      throw fail(`无法访问 crontab：${String(error.stderr || error.message).trim().slice(0, 200)}`, 500);
    }
  }

  line(job) { return `${job.schedule} ${job.command} >> "${this.log}" 2>&1`; }

  render() {
    return `${HEADER}\n${this.store.jobs.filter(job => job.enabled).map(job => `\n# ---- ${job.name} ----\n${this.line(job)}`).join('')}\n`;
  }

  async installed() { return (await this.crontab(['-l'])).trimEnd(); }

  // 外来条目：crontab 里有、但按当前任务列表不该有的非注释行。
  async snapshot() {
    const rendered = this.render().trimEnd(), installed = await this.installed();
    const want = new Set(rendered.split('\n'));
    const foreign = installed.split('\n').filter(line => line && !line.startsWith('#') && !want.has(line));
    return { rendered, installed, foreign };
  }

  async guard(force) {
    if (force) return;
    const { foreign } = await this.snapshot();
    if (foreign.length) throw fail(`crontab 里有 ${foreign.length} 条工具箱之外的任务，确认后请用「强制覆盖」`, 409);
  }

  async install() {
    const tmp = path.join(this.dir, '.crontab.tmp');
    await writeFile(tmp, this.render(), { mode: 0o600 });
    try { await this.crontab([tmp]); } finally { await unlink(tmp).catch(() => {}); }
  }

  validate(job) {
    if (!NAME.test(job.name)) throw fail('任务名只能用字母、数字和 . _ -，且以字母或数字开头');
    const fields = job.schedule.split(/\s+/);
    if (fields.length !== 5 || fields.some(field => !FIELD.test(field))) throw fail('时间要写成 5 段：分 时 日 月 周，例如 0 20 * * 1');
    if (!job.command || job.command.length > 1000 || /[%\r\n]/.test(job.command)) throw fail('命令不能为空、不能超过 1000 字，也不能包含 % 或换行');
  }

  normalize(input, existing) {
    if (!input || typeof input !== 'object' || Array.isArray(input) || Object.keys(input).some(key => !FIELDS.includes(key))) throw fail('任务参数无效');
    return {
      name: existing ? existing.name : String(input.name ?? '').trim(),
      schedule: String(input.schedule ?? existing?.schedule ?? '').trim(),
      command: String(input.command ?? existing?.command ?? '').trim(),
      enabled: input.enabled === undefined ? (existing ? existing.enabled !== false : true) : input.enabled === true,
      createdAt: existing?.createdAt ?? new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
  }

  async save(input, name) {
    const existing = this.store.jobs.find(job => job.name === (name ?? input?.name));
    if (name && !existing) throw fail('任务不存在', 404);
    const job = this.normalize(input, existing);
    this.validate(job);
    if (!existing && this.store.jobs.some(item => item.name === job.name)) throw fail('已有同名任务', 409);
    await this.guard(input.force === true);
    this.store.jobs = existing ? this.store.jobs.map(item => (item === existing ? job : item)) : [...this.store.jobs, job];
    await this.write();
    await this.install();
    return this.list();
  }

  async remove(name, input = {}) {
    const existing = this.store.jobs.find(job => job.name === name);
    if (!existing) throw fail('任务不存在', 404);
    await this.guard(input.force === true);
    this.store.jobs = this.store.jobs.filter(job => job !== existing);
    await this.write();
    await this.install();
    return this.list();
  }

  async sync(force) {
    await this.guard(force);
    await this.install();
    return this.list();
  }

  async list() {
    const { rendered, installed, foreign } = await this.snapshot();
    const lines = new Set(rendered.split('\n'));
    return {
      user: userInfo().username,
      jobs: this.store.jobs.map(job => ({ ...job, installed: job.enabled && lines.has(this.line(job)) })),
      inSync: installed === rendered,
      foreign,
      crontab: installed,
      logFile: this.log,
    };
  }

  async status() {
    const { foreign } = await this.snapshot();
    return { ready: true, user: userInfo().username, jobs: this.store.jobs.length, enabled: this.store.jobs.filter(job => job.enabled).length, foreign: foreign.length, running: [...this.running] };
  }

  // 立即运行：以当前用户直接执行任务命令，输出同时追加到执行日志。
  async run(input) {
    const job = this.store.jobs.find(item => item.name === input?.name);
    if (!job) throw fail('任务不存在', 404);
    if (this.running.has(job.name)) throw fail('该任务正在运行，请等它结束', 409);
    const timeout = Math.min(Math.max(Number(input.timeout) || 120000, 1000), 540000);
    this.running.add(job.name);
    const started = Date.now();
    let output = '', code = 0;
    try {
      const result = await execFileAsync('/bin/sh', ['-c', job.command], { timeout, maxBuffer: 1024 * 1024, env: { HOME: process.env.HOME, PATH: '/usr/local/bin:/usr/bin:/bin', LANG: 'C.UTF-8' } });
      output = `${result.stdout || ''}${result.stderr || ''}`;
    } catch (error) {
      output = `${error.stdout || ''}${error.stderr || ''}${error.killed ? `\n（超过 ${timeout / 1000} 秒，已终止）` : ''}`;
      code = error.killed ? 'timeout' : Number.isInteger(error.code) ? error.code : 1;
    } finally {
      this.running.delete(job.name);
    }
    const durationMs = Date.now() - started;
    await appendFile(this.log, `[${new Date().toISOString()}] 手动运行 ${job.name}：退出码 ${code}，用时 ${(durationMs / 1000).toFixed(1)} 秒\n${output}\n`, { mode: 0o600 }).catch(() => {});
    return { name: job.name, exitCode: code, durationMs, output: output.slice(-8000) };
  }

  // 只读日志末尾最多 256 KB，再截取需要的行数，避免日志膨胀后整文件读入。
  async tail(lines) {
    const count = Math.min(Math.max(Number(lines) || 50, 1), 500);
    let text = '', size = 0;
    try {
      const handle = await open(this.log, 'r');
      try {
        size = (await handle.stat()).size;
        const length = Math.min(size, 256 * 1024), buffer = Buffer.alloc(length);
        await handle.read(buffer, 0, length, size - length);
        text = buffer.toString('utf8');
      } finally { await handle.close(); }
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
    return { file: this.log, lines: size === 0 ? [] : text.trimEnd().split('\n').slice(-count) };
  }

  async body(req) {
    const chunks = []; let size = 0;
    for await (const chunk of req) { size += chunk.length; if (size > 256 * 1024) throw fail('请求内容过大', 413); chunks.push(chunk); }
    let body;
    try { body = JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch { throw fail('请求内容不是有效 JSON'); }
    if (!body || typeof body !== 'object' || Array.isArray(body)) throw fail('请求内容无效');
    return body;
  }

  send(res, value, status = 200) {
    res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
    res.end(JSON.stringify(value)); return true;
  }

  async handle(req, res, url) {
    if (url.pathname !== ROOT && !url.pathname.startsWith(`${ROOT}/`)) return false;
    if (this.closed) throw fail('功能正在卸载', 503);
    const route = url.pathname.slice(ROOT.length);
    const optional = () => this.body(req).catch(() => ({}));
    if (route === '/status' && req.method === 'GET') return this.send(res, await this.status());
    if (route === '/jobs' && req.method === 'GET') return this.send(res, await this.list());
    if (route === '/jobs' && req.method === 'POST') return this.send(res, await this.save(await this.body(req)), 201);
    if (route === '/crontab' && req.method === 'GET') return this.send(res, { crontab: await this.installed() });
    if (route === '/log' && req.method === 'GET') return this.send(res, await this.tail(url.searchParams.get('lines')));
    if (route === '/sync' && req.method === 'POST') return this.send(res, await this.sync((await optional()).force === true));
    if (route === '/run' && req.method === 'POST') return this.send(res, await this.run(await this.body(req)));
    const match = /^\/jobs\/([A-Za-z0-9._-]+)$/.exec(route);
    if (match && req.method === 'PUT') return this.send(res, await this.save(await this.body(req), match[1]));
    if (match && req.method === 'DELETE') return this.send(res, await this.remove(match[1], await optional()));
    throw fail('定时任务接口不支持此操作', 405);
  }

  shutdown() { this.closed = true; }
}
