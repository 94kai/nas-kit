import { createServer } from 'node:http';
import { createServer as createSecureServer } from 'node:https';
import { isIPv4 } from 'node:net';
import { authentication } from './auth.mjs';
import { readFile, access } from 'node:fs/promises';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { convertBills } from './bill-convert.mjs';
import { toolbox,callTool } from './tools.mjs';
import { failure } from '../lib/http-adapter.mjs';

process.umask(0o077);
const port=Number(process.env.NAS_TOOLS_PORT || 4180);
const host=process.env.NAS_TOOLS_HOST || '127.0.0.1';
if(!isIPv4(host) || host==='0.0.0.0') throw Error('请选择明确的本机 IPv4 地址');
const lan=host!=='127.0.0.1';
const origin=new URL(process.env.NAS_TOOLS_ORIGIN || `${lan?'https':'http'}://${host}:${port}`).origin;
const server=lan ? createSecureServer({
  cert:await readFile(new URL('../.local/lan.crt',import.meta.url)),
  key:await readFile(new URL('../.local/lan.key',import.meta.url)),
}) : createServer();
const dir=new URL('../dist/standalone/', import.meta.url);
const types=new Map(Object.entries({'index.html':'text/html; charset=utf-8','shell.js':'text/javascript','pocket-kit.js':'text/javascript','react-runtime.js':'text/javascript','theme.css':'text/css'}));
await access(new URL('index.html',dir)).catch(()=>{throw Error('请先 npm run build');});
async function secret(name) {
  const key=(await readFile(new URL('../.local/'+name,import.meta.url),'utf8').catch(()=>{throw Error('请先 npm run keys');})).trim();
  if (!/^[0-9a-f]{64}$/.test(key)) throw Error('无效的密钥文件：'+name);return key;
}
const auth=authentication(await secret('agent-token'),origin);
const bad=(status,message)=>Object.assign(Error(message),{status});
let kit;
const agentRoot='/api/v1/tools';
async function dispatch(req,signal,localSkill) {
  if (!req.url?.startsWith('/') || req.url.startsWith('//')) return failure(400,'请求路径无效');
  const url=new URL(req.url,origin), path=url.pathname, method=req.method;
  const agent=path===agentRoot || path.startsWith(agentRoot+'/');
  if (localSkill!==agent) return failure(404,'路由不存在');
  if (req.headers.origin && req.headers.origin!==origin || method!=='GET' && method!=='HEAD' && req.headers['sec-fetch-site']==='cross-site') return failure(403,'拒绝跨站请求');
  if(path==='/login'||path==='/logout')return auth.login(req,path);
  const bearer=localSkill && auth.bearer(req);
  if(!bearer && (agent || !auth.session(req))){
    if(method==='GET' && (path==='/'||path==='/toolbox'||path==='/toolbox/'))return new Response(null,{status:303,headers:{location:'/login'}});
    return failure(401,'请配置有效的管理 Token 或重新登录');
  }
  if(!bearer && !['GET','HEAD'].includes(method) && req.headers.origin!==origin)return failure(403,'缺少同源请求标识');
  if (!agent && (path==='/' || path==='/toolbox')) return new Response(null,{status:302,headers:{location:'/toolbox/'+url.search}});
  if (!agent && path.startsWith('/toolbox/')) {
    const asset=path.slice(9)||'index.html'; if (!types.has(asset)) return failure(404,'资源不存在');
    if (!['HEAD','GET'].includes(method)) return failure(405,'方法无效');
    return new Response(method==='HEAD'?null:await readFile(new URL(asset,dir)),{headers:{'content-type':types.get(asset),'content-security-policy':"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; media-src 'self' blob:; base-uri 'self'; frame-ancestors 'none'"}});
  }
  if(path===agentRoot+'/bill-manager/convert') return convertBills(req,signal,kit.getBill);
  const toolName=path.slice(agentRoot.length+1), tool=kit.catalog.get(toolName);
  if (agent && method==='GET' && path===agentRoot) return Response.json([...kit.catalog].map(([name,t])=>({name,title:t.title})));
  if (agent && !tool) return failure(404,'工具不存在');
  if (agent && method==='GET') return Response.json(tool.help);
  if (agent && method!=='POST') return failure(405,'仅支持 GET / POST');
  const handler=kit.routes.get(`${method} ${path}`);
  if (!agent && !handler) return failure(404,'路由或方法不存在');
  const streaming=path==='/api/network-speed/upload' || path==='/api/pocket-kit/bill-manager/upload';
  const init={method,headers:req.headers,signal};
  if (method!=='GET' && method!=='HEAD') {
    if (streaming) {init.body=Readable.toWeb(req);init.duplex='half';}
    else {
      const limit=2*1024*1024,parts=[];let size=0;
      if (Number(req.headers['content-length'])>limit) return failure(413,'请求过大');
      for await(const part of req){size+=part.length;if(size>limit) throw bad(413,'请求过大');parts.push(part);}
      if(size) init.body=Buffer.concat(parts);
    }
  }
  const request=new Request(url,init);
  if(!agent)return handler(request);
  if(request.headers.get('content-type')?.split(';')[0]!=='application/json')return failure(415,'需要 JSON 请求');
  let input;try{input=await request.json();}catch{return failure(400,'无效 JSON');}
  return callTool(tool,input,signal);
}
const handle=localSkill=>async(req,res)=>{
  const controller=new AbortController();res.on('close',()=>controller.abort());
  try {
    const response=await dispatch(req,controller.signal,localSkill);
    res.writeHead(response.status,{'cache-control':'no-store','referrer-policy':'no-referrer','x-content-type-options':'nosniff',...Object.fromEntries(response.headers)});
    if(response.body)await pipeline(Readable.fromWeb(response.body),res);else res.end();
  } catch(e){if(res.headersSent){res.destroy();return;}res.writeHead(e.status||500,{'content-type':'application/json','cache-control':'no-store'});res.end(JSON.stringify({error:e.status?e.message:'服务暂不可用，请检查功能配置'}));}
};
const skillServer=createServer(handle(true));
server.on('request',handle(false));
server.listen(port,host,()=>{
  kit=toolbox();
  skillServer.listen(4181,'127.0.0.1',()=>console.log(`NAS Tools: Web ${host}:${port}; Skill 127.0.0.1:4181`));
});
async function stop(){for(const s of [server,skillServer]){s.close();s.closeAllConnections();}await kit?.close();}
process.once('SIGINT',stop);process.once('SIGTERM',stop);
