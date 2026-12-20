import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { nodeHandlerResponse, failure } from '../lib/http-adapter.mjs';

export const projectDir = fileURLToPath(new URL('../', import.meta.url));
export const dataDir = fileURLToPath(new URL('../.local/data/', import.meta.url));
export async function privateConfig() {
  try {
    const config = JSON.parse(await readFile(new URL('../.local/integrations.json',import.meta.url),'utf8'));
    if (!config || typeof config !== 'object' || !config.env || !Array.isArray(config.fileRoots)) throw new Error();
    return config;
  } catch (error) {
    if (error.code === 'ENOENT') return {env:{},fileRoots:[]};
    throw new Error('本地集成配置无效，请检查迁移记录；未覆盖原文件。');
  }
}

export class FeatureService {
  constructor(factory, prefixes) {
    this.prefixes = prefixes;
    this.closed = false;
    this.controllers = new Set();
    this.ready = Promise.resolve().then(factory).then(modules => { this.modules = modules; return modules; });
    this.ready.catch(()=>{});
  }
  async request(input, { signal, headers, audio = false } = {}) {
    const { module = Object.keys(this.prefixes)[0], path = '/status', method = 'GET', body } = input;
    if (this.closed) return failure(503,'功能正在卸载');
    if (!Object.hasOwn(this.prefixes,module) || !['GET','POST','PUT','DELETE'].includes(method) || typeof path !== 'string' || !path.startsWith('/') || path.startsWith('//') || /[\r\n\\]/.test(path)) return failure(400,'操作路径或方法不合法');
    const prefix = this.prefixes[module];
    const url = new URL(prefix + path,'http://pocket-kit.internal');
    if (!url.pathname.startsWith(prefix+'/') || (!audio && url.pathname === prefix+'/audio')) return failure(400,'操作路径不在功能范围内');
    if (audio && (method !== 'GET' || url.pathname !== prefix+'/audio')) return failure(400,'音频路径不合法');
    let modules;
    try { modules = await this.ready; } catch { return failure(503,'功能初始化失败，请检查本地配置与迁移记录。'); }
    if (this.closed) return failure(503,'功能正在卸载');
    const controller = new AbortController();
    this.controllers.add(controller);
    const combined = AbortSignal.any([controller.signal, ...(!audio ? [AbortSignal.timeout(600000)] : []), ...(signal ? [signal] : [])]);
    combined.addEventListener('abort', () => this.controllers.delete(controller), {once:true});
    const response = await nodeHandlerResponse(modules[module].handle.bind(modules[module]), {method,url,body,headers,signal:combined});
    // 包装响应以便音频取消/消费完成后释放控制器。
    if (!response.body) { this.controllers.delete(controller); return response; }
    const reader = response.body.getReader();
    const done = () => this.controllers.delete(controller);
    const stream = new ReadableStream({
      async pull(out) { try { const next = await reader.read(); if(next.done){done();out.close();}else out.enqueue(next.value); } catch(error){done();out.error(error);} },
      async cancel(reason) { controller.abort();done();await reader.cancel(reason).catch(()=>{}); }
    });
    return new Response(stream,{status:response.status,headers:response.headers});
  }
  async dispose() {
    this.closed = true;
    for (const controller of this.controllers) controller.abort();
    this.controllers.clear();
    const modules = await this.ready.catch(()=>null);
    if (modules) for (const module of new Set(Object.values(modules))) {
      if (module.dispose) await module.dispose();
      else if (module.shutdown) await module.shutdown();
    }
  }
}
