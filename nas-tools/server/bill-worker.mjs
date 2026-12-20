// Isolated parser process: only the temporary input directory is used by BillManagerModule.
import path from 'node:path';
import {readFile,writeFile} from 'node:fs/promises';
import { BillManagerModule } from '../features/bill-manager/backend.mjs';
const dir=process.argv[2], {roles,only,notes}=JSON.parse(await readFile(path.join(dir,'options.json'),'utf8'));
const m=new BillManagerModule({dataDir:dir});
async function convert(){
  await m.initialize();
  await m.reload(); // Only this request’s temporary source directory.
  const byRole={};
  for(const role of roles){const s=m.sources.find(s=>s.name.split('.')[0]===role);if(s?.role!==role||!s.rows.length)return {error:`${role} 附件未识别为对应账单或没有明细`};byRole[role]=s;}
  m.sources.push({role:'bill-template',columns:['日期','收支类型','金额','类别','二级分类','所属账本','收支账户','备注'],rows:[]});m.ensureRules();
  for(const [id,text] of Object.entries(notes)){const rows=byRole.wechat.rows.filter(r=>r.values['交易单号']===id);if(rows.length!==1)return {error:'备注对应的微信交易单号不唯一或不存在'};rows[0].values['商品']=text;rows[0].values['交易对方']='';}
  const preview=m.buildExportPreview(),input={},output={};
  for(const [role,key] of Object.entries({wechat:'bills',alipay:'alipay',cmb:'cmb'})){
    input[role]=byRole[role]?.rows.length||0;if(only!=='all'&&only!==role)preview[key].rows=[];output[role]=preview[key].rows.length;
  }
  if(!Object.values(output).some(Boolean))return {error:'本次没有可导出的记录，请检查来源及过滤规则'};
  await writeFile(path.join(dir,'result.xlsx'),m.exportWorkbook(preview),{mode:0o600});return {input,output};
}
await writeFile(path.join(dir,'summary.json'),JSON.stringify(await convert()),{mode:0o600});
