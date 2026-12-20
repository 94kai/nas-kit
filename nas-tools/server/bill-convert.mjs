import { mkdtemp, mkdir, copyFile, writeFile, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Readable } from 'node:stream';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { failure } from '../lib/http-adapter.mjs';

const run=promisify(execFile), worker=fileURLToPath(new URL('./bill-worker.mjs',import.meta.url));
const extensions={wechat:'.xlsx',alipay:'.csv',cmb:'.pdf'};
const MiB=1024*1024;
let busy=false;
export async function convertBills(req,signal,getBill) {
  if(req.method!=='POST') return failure(405,'需要 POST');
  if(!/^multipart\/form-data;/i.test(req.headers['content-type']||'')) return failure(415,'需要 multipart 表单');
  const size=Number(req.headers['content-length']);
  if(!Number.isSafeInteger(size)||size<=0||req.headers['transfer-encoding'])return failure(411,'需要 Content-Length');
  if(size>61*MiB)return failure(413,'附件合计过大');
  if(busy)return failure(429,'另一个转换正在进行，请稍后重试');
  busy=true; let dir;
  try {
    let form;try{form=await new Response(Readable.toWeb(req),{headers:{'content-type':req.headers['content-type']}}).formData();}catch{return failure(400,'无法读取附件表单');}
    const fields=[...form.keys()];
    if(new Set(fields).size!==fields.length || fields.some(k=>!Object.hasOwn(extensions,k)&&!['noAlipay','only','wechatNotes'].includes(k)))return failure(400,'未知或重复字段');
    const roles=Object.keys(extensions).filter(k=>form.has(k));
    const only=form.get('only')||'all';
    if(!roles.length||only!=='all'&&!roles.includes(only))return failure(400,'请选择本次提供的账单来源');
    if(roles.includes('cmb')&&!roles.includes('alipay')&&form.get('noAlipay')!=='1')return failure(422,'请补同期支付宝明细，或在用户确认没有明细后指定 --no-alipay');
    let notes={};if(form.has('wechatNotes')){
      const raw=form.get('wechatNotes');if(!roles.includes('wechat')||typeof raw!=='string'||Buffer.byteLength(raw)>64*1024)return failure(400,'微信备注字段无效');
      try{notes=JSON.parse(raw);}catch{return failure(400,'备注应为 JSON 对象');}
      if(!notes||typeof notes!=='object'||Array.isArray(notes)||Object.entries(notes).some(([k,v])=>!k||typeof v!=='string'||!v.trim()||v.length>500))return failure(400,'备注应为交易单号到备注文本的映射');
    }
    const live=await getBill(); const template=live.sources.find(s=>s.role==='bill-template');
    if(!template)return failure(409,'NAS 尚未配置账单模板');
    dir=await mkdtemp(path.join(tmpdir(),'nas-tools-bills-'));
    const root=path.join(dir,'bill-manager'), source=path.join(root,'source');await mkdir(source,{recursive:true,mode:0o700});
    for(const role of roles){const f=form.get(role);if(!(f instanceof File)||!f.size||f.size>20*MiB)return failure(400,'每个来源须提供一个不超过 20 MiB 的非空文件');await writeFile(path.join(source,role+extensions[role]),Buffer.from(await f.arrayBuffer()),{mode:0o600});}
    // Snapshot settings, never include rows from a live workbook (even the template).
    for(const name of ['config.json','accounts.json']){try{await copyFile(path.join(live.dir,name),path.join(root,name));}catch(e){if(e.code!=='ENOENT')throw e;}}
    await writeFile(path.join(dir,'options.json'),JSON.stringify({columns:template.columns,roles,only,notes}),{mode:0o600});
    try{await run(process.execPath,['--max-old-space-size=384',worker,dir],{timeout:90000,killSignal:'SIGKILL',signal,maxBuffer:65536});}catch{return failure(422,'账单解析未完成，请检查格式、大小或拆分账期');}
    const summary=JSON.parse(await readFile(path.join(dir,'summary.json'),'utf8'));
    if(summary.error)return failure(422,summary.error);
    return new Response(await readFile(path.join(dir,'result.xlsx')),{headers:{'content-type':'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet','content-disposition':'attachment; filename="bills.xlsx"','x-bill-counts':JSON.stringify(summary)}});
  }finally{try{if(dir && path.dirname(dir)===tmpdir() && path.basename(dir).startsWith('nas-tools-bills-'))await rm(dir,{recursive:true,force:true});}finally{busy=false;}}
}
