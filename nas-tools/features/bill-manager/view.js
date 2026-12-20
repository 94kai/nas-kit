function createBillManagerView(React,{h,useApi,useTask,button,field,Status}){
  const sources=[['wechat','微信','.xls,.xlsx'],['alipay','支付宝','.csv'],['cmb','招商银行','.pdf']];
  const css=`.pk-bill-workspace .bill-rule-list{display:grid;gap:8px;margin:12px 0}.pk-bill-workspace .bill-rule-line{display:grid;grid-template-columns:1.6em minmax(0,2fr) minmax(0,1fr) minmax(0,1fr) auto;align-items:end;gap:8px;padding:8px 0;border-bottom:1px solid var(--dsw-alias-border-l1)}.pk-bill-workspace .bill-filter-line{grid-template-columns:1.6em minmax(0,1fr) auto}.pk-bill-workspace .bill-rule-number{align-self:center;color:var(--dsw-alias-label-secondary)}.pk-bill-workspace .bill-rule-line input{width:100%;min-width:0}.pk-bill-workspace .bill-rule-footer{display:flex;align-items:center;gap:8px;flex-wrap:wrap}@media(max-width:600px){.pk-bill-workspace .bill-rule-line:not(.bill-filter-line){grid-template-columns:1.6em minmax(0,1fr) minmax(0,1fr) auto}.bill-rule-line:not(.bill-filter-line)>label:first-of-type{grid-column:2 / 4}.bill-rule-line:not(.bill-filter-line)>label:nth-of-type(2){grid-column:2;grid-row:2}.bill-rule-line:not(.bill-filter-line)>label:nth-of-type(3){grid-column:3;grid-row:2}.bill-rule-line:not(.bill-filter-line)>button{grid-column:4;grid-row:1}}`;
  function RuleSection({saved,filter=false,onSave}){
    const task=useTask(),[draft,setDraft]=React.useState(null),rules=draft??saved;
    const title=filter?'支付宝过滤':'分类规则';
    const change=(i,key,value)=>setDraft(rules.map((r,n)=>n===i?{...r,[key]:value}:r));
    return h('section',{className:'pk-u-card'},h('h2',null,title+' · '+rules.length),
      h('p',{className:'pk-u-muted'},filter?'按付款方式过滤支付宝明细，避免与银行卡账单重复记账。':'按列表顺序匹配备注，使用第一条命中的分类。'),
      h('form',{onSubmit:e=>{e.preventDefault();task.run(async()=>{await onSave(rules);setDraft(null);},title+'已保存');}},
        h('fieldset',{className:'pk-u-fieldset',disabled:task.busy},
          h('div',{className:'bill-rule-list'},rules.length?rules.map((r,i)=>h('div',{key:i,className:'bill-rule-line'+(filter?' bill-filter-line':'')},
            h('span',{className:'bill-rule-number'},i+1),field(filter?'付款方式包含':'备注包含',r.keyword,v=>change(i,'keyword',v),{required:true,maxLength:100}),
            !filter&&field('一级分类',r.primary,v=>change(i,'primary',v),{required:true,maxLength:100}),!filter&&field('二级分类（可选）',r.secondary,v=>change(i,'secondary',v),{maxLength:100}),
            button('移除',()=>setDraft(rules.filter((_,n)=>n!==i)),false,'danger'))):h('p',{className:'pk-u-muted'},'暂无规则。')),
          h('div',{className:'bill-rule-footer'},button('添加规则',()=>setDraft([...rules,filter?{keyword:''}:{keyword:'',primary:'',secondary:''}])),h('button',{type:'submit',className:'pk-u-primary',disabled:draft===null},'保存'+title),draft!==null&&button('撤销未保存修改',()=>setDraft(null))),
          draft!==null&&h('small',null,'尚未保存，当前转换仍使用已保存规则。'),h(Status,{task}) )));
  }
  return function BillManagerView(){
    const api=useApi('bill-manager'),task=useTask();
    const [rules,setRules]=React.useState(null),[files,setFiles]=React.useState({}),[version,resetInputs]=React.useState(0);
    const load=()=>task.run(async()=>setRules(await api('/rules')),'');React.useEffect(()=>{load();},[api]);
    function convert(){
      const form=new FormData();
      for(const [role,file] of Object.entries(files)){if(file)form.append(role,file);}
      if(files.cmb&&!files.alipay){if(!window.confirm('未选择支付宝明细，无法为招行流水补充对应商品。确认本期没有支付宝明细，仍继续？'))return;form.append('noAlipay','1');}
      task.run(async()=>{
        const response=await fetch('/api/pocket-kit/bill-manager/convert',{method:'POST',credentials:'same-origin',body:form});
        if(!response.ok){const v=await response.json().catch(()=>({}));throw new Error(v.error||'转换失败，请重试');}
        const url=URL.createObjectURL(await response.blob()),a=document.createElement('a');a.href=url;a.download='整理后的账单.xlsx';document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),60000);
        setFiles({});resetInputs(i=>i+1);
      },'Excel 已生成，已开始下载');
    }
    return h('div',{className:'pk-bill-workspace'},
      h('fieldset',{className:'pk-u-fieldset',disabled:task.busy},
        h('section',{className:'pk-u-card'},h('h2',null,'转换本次账单'),h('p',{className:'pk-u-muted'},'可同时选择多个来源，每种一个文件，单个不超过 20 MB。结果只包含本次明细。'),
          h('div',{key:version,className:'pk-u-form'},sources.map(([role,label,accept])=>h('label',{key:role},label+' · '+accept,h('input',{type:'file',accept,onChange:e=>{const file=e.target.files[0];if(file&&file.size>20*1024*1024){e.target.value='';setFiles(prev=>({...prev,[role]:null}));task.run(()=>{throw Error('单个账单文件不能超过 20 MB');});}else setFiles(prev=>({...prev,[role]:file}));}})))),
          h('p',null,button('转换并下载 Excel',convert,!Object.values(files).some(Boolean),'primary'))),
        h(Status,{task})),h('style',null,css),
      rules?['categoryRules','alipayFilterRules'].map((key,i)=>h(RuleSection,{key,saved:rules[key],filter:i===1,onSave:async next=>{
        const updated=await api(i?'/alipay-filter-rules':'/category-rules','PUT',{rules:next});
        setRules(prev=>({...prev,[key]:updated[key]}));
      }})):h('section',{className:'pk-u-card'},h('h2',null,'账单规则'),task.busy?'正在读取…':button('重新加载规则',load)));
  };
}
