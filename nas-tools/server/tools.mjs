import { FeatureService } from './service.mjs';
import { failure, readEnvelope } from '../lib/http-adapter.mjs';
import music from '../features/music/definition.mjs';
import xiaoai from '../features/xiaoai/definition.mjs';
import bill from '../features/bill-manager/definition.mjs';
import cron from '../features/cron/definition.mjs';
import pass from '../features/beijing-pass/definition.mjs';
import { createStore } from '../features/outing-checklist/store.js';
import { createHandler as checklistHandler } from '../features/outing-checklist/index.js';
import { createHandler as bookmarksHandler } from '../features/shortcuts/index.js';
import { createLocalPages, createLocalPagesHandler, createLocalPageContentHandler } from '../features/shortcuts/local-pages.js';
import { createSpeedTestServer } from '../features/network-speed/server.js';

export function toolbox() {
  let getBill;
  const routes = new Map(), catalog = new Map(), services = [];
  const route = (method,path,handler) => routes.set(`${method} ${path}`,handler);
  const speed = createSpeedTestServer();
  for (const r of speed.routes) route(r.methods[0],r.path,r.fetch);
  const pages = createLocalPages();
  const simple = [
    ['checklist','出门清单','/api/outing-checklist',checklistHandler(createStore()),'读取返回 revision；写入需 revision、action:add|update|move|delete|reset；add 用 text，update/move/delete 用 id，move 用 direction:up|down。'],
    ['bookmarks','快捷链接','/api/shortcuts/bookmarks',bookmarksHandler(),'写入带 revision、action:add|update、title,url,description,notes,color；update 还需 id。'],
    ['local-pages','本地页面','/api/shortcuts/local-pages',createLocalPagesHandler(pages),'列出已登记的页面；POST 使用 {path,title?} 登记本地 HTML，或 {action:remove,id} 移除。']
  ];
  for (const [name,title,path,handler,notes] of simple) {
    for (const method of ['GET','POST']) route(method,path,handler);
    const help={notes,routes:[['GET','/',title],['POST','/',notes]]};
    catalog.set(name,{title,help,run: ({method='GET',body},signal) => handler(new Request('http://nas-tools.local'+path,{method,signal,headers:{'content-type':'application/json','x-pocket-kit':'1','x-outing-checklist':'1'},body:method==='GET'?undefined:JSON.stringify(body)}))});
  }
  route('GET','/api/shortcuts/local-pages/content',createLocalPageContentHandler(pages));
  for (const def of [music,xiaoai,bill,cron,pass]) {
    const {name} = def, base = '/api/pocket-kit/'+name;
    const prefixes = def.prefixes ?? {[name]:'/api/modules/'+name};
    const service = new FeatureService(def.prefixes ? def.factory : async()=>({[name]:await def.factory()}),prefixes);
    services.push(service);
    if(name==='bill-manager'){getBill=async()=>(await service.ready)[name];def.help.attachments={command:'convert-bills',method:'POST',endpoint:'/api/v1/tools/bill-manager/convert',result:'Excel，仅转换本次附件；不读取正式账单流水或写入网页数据'};}
    route('POST',base,async req => service.request(await readEnvelope(req),{signal:req.signal,headers:{origin:new URL(req.url).origin}}));
    if (def.download) route('GET',base+'/download',async req=>def.download((await service.ready)[name],req));
    if (def.upload) route('POST',base+'/upload',async req=> req.headers.get('x-pocket-kit')==='1'?def.upload((await service.ready)[name],req):failure(403,'缺少上传标记'));
    if (name==='music') route('GET',base+'/audio', req=>service.request({path:'/audio'+new URL(req.url).search},{signal:req.signal,audio:true,headers:{range:req.headers.get('range')||''}}));
    if (name==='xiaoai') route('GET',base+'/fnos/callback',req=>service.request({module:'playback',path:'/fnos/callback'+new URL(req.url).search},{signal:req.signal,headers:{cookie:req.headers.get('cookie')||''}}));
    catalog.set(name,{title:def.title||({music:'音乐',xiaoai:'小爱音箱'})[name], help:def.help, feature:true, defaultModule:Object.keys(prefixes)[0], run:(input,signal)=>service.request(input,{signal})});
  }
  return {routes, catalog, getBill, async close(){speed.dispose();await Promise.all(services.map(s=>s.dispose()));}};
}

// Use the very same route templates for discovery and enforcement. IDs are a
// single segment; never forward a caller-supplied URL, prefix or auth headers.
function allowed(template,path) {
  const parts=template.split('?')[0].split('/'), args=path.split('/');
  return parts.length===args.length && parts.every((p,i)=>p.startsWith('<') ? /^[\w.-]+$/.test(args[i]) : p===args[i]);
}
export async function callTool(tool,input,signal) {
  if (!input || typeof input!=='object' || Array.isArray(input)) return failure(400,'需要 JSON 对象');
  const {module=tool.defaultModule,method='GET',path='/'}=input;
  if (typeof path!=='string' || !path.startsWith('/') || /[#\\\s]/.test(path) || typeof module!=='undefined' && typeof module!=='string') return failure(400,'参数无效');
  const group=tool.help.modules ? (Object.hasOwn(tool.help.modules,module)?tool.help.modules[module]:null) : (module===tool.defaultModule?tool.help:null);
  if (!group || (!tool.feature && !group.routes.some(([verb,pattern])=>verb===method && allowed(pattern,path.split('?')[0])))) return failure(403,'未向 Agent 开放此操作，请查看 help');
  const response=await tool.run({module,method,path,body:input.body},signal);
  if (!response.headers.get('content-type')?.includes('application/json')) {await response.body?.cancel();return failure(400,'此内容只能在网页查看');}
  const chunks=[]; let size=0;
  for await (const chunk of response.body) {size+=chunk.length;if(size>48000)return failure(413,'结果超过 48 KB，请缩小查询范围或使用网页');chunks.push(chunk);}
  return new Response(Buffer.concat(chunks),{status:response.status,headers:{'content-type':'application/json','cache-control':'no-store'}});
}
