function createBillManagerView(React,{h,useApi,useTask,button,field,Status,Sheet}){
  const sources=[['wechat','微信','.xls,.xlsx'],['alipay','支付宝','.csv'],['cmb','招商银行','.pdf']];
  function RuleEditor({rules,setRules,filter=false}){
    return h('div',{className:'pk-u-form'},rules.map((rule,index)=>h('div',{key:index,className:'pk-bill-rule'},
      h('div',{className:'pk-u-row pk-u-between'},h('strong',null,'规则 '+(index+1)),button('移除',()=>setRules(rules.filter((_,i)=>i!==index)),false,'danger')),
      field(filter?'付款方式包含':'备注包含',rule.keyword,v=>setRules(rules.map((r,i)=>i===index?{...r,keyword:v}:r)),{required:true,maxLength:100}),
      !filter&&h('div',{className:'pk-bill-rule-categories'},field('一级分类',rule.primary,v=>setRules(rules.map((r,i)=>i===index?{...r,primary:v}:r)),{required:true,maxLength:100}),field('二级分类（可选）',rule.secondary,v=>setRules(rules.map((r,i)=>i===index?{...r,secondary:v}:r)),{maxLength:100})))),button('添加规则',()=>setRules([...rules,filter?{keyword:''}:{keyword:'',primary:'',secondary:''}])));
  }
  return function BillManagerView(){
    const api=useApi('bill-manager'),task=useTask();
    const [rules,setRules]=React.useState(null),[editing,setEditing]=React.useState(null),[files,setFiles]=React.useState({}),[version,resetInputs]=React.useState(0);
    const load=()=>task.run(async()=>setRules(await api('/rules')),'');React.useEffect(()=>{load();},[api]);
    const edit=filter=>setEditing({filter,rules:structuredClone(filter?rules.alipayFilterRules:rules.categoryRules)});
    const close=()=>{if(!task.busy&&window.confirm('放弃本次未保存的规则修改？'))setEditing(null);};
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
        h('section',{className:'pk-u-card'},h('h2',null,'账单规则'),h('p',{className:'pk-u-muted'},'保存的规则用于每次转换，不保存交易明细。'),
          h('div',{className:'pk-u-actions'},button('分类规则'+(rules?' · '+rules.categoryRules.length:''),()=>edit(false),!rules),button('支付宝过滤'+(rules?' · '+rules.alipayFilterRules.length:''),()=>edit(true),!rules),!rules&&!task.busy&&button('重新加载',load))),
        h('section',{className:'pk-u-card'},h('h2',null,'转换本次账单'),h('p',{className:'pk-u-muted'},'可同时选择多个来源，每种一个文件，单个不超过 20 MB。结果只包含本次明细。'),
          h('div',{key:version,className:'pk-u-form'},sources.map(([role,label,accept])=>h('label',{key:role},label+' · '+accept,h('input',{type:'file',accept,onChange:e=>{const file=e.target.files[0];if(file&&file.size>20*1024*1024){e.target.value='';setFiles(prev=>({...prev,[role]:null}));task.run(()=>{throw Error('单个账单文件不能超过 20 MB');});}else setFiles(prev=>({...prev,[role]:file}));}})))),
          h('p',null,button('转换并下载 Excel',convert,!Object.values(files).some(Boolean),'primary'))),
        !editing&&h(Status,{task})),
      editing&&h(Sheet,{title:editing.filter?'支付宝过滤规则':'分类规则',onClose:close,busy:task.busy},h(Status,{task}),h('fieldset',{className:'pk-u-fieldset',disabled:task.busy},h('form',{className:'pk-u-form',onSubmit:e=>{e.preventDefault();task.run(async()=>{setRules(await api(editing.filter?'/alipay-filter-rules':'/category-rules','PUT',{rules:editing.rules}));setEditing(null);},'规则已保存');}},h(RuleEditor,{rules:editing.rules,setRules:rules=>setEditing({...editing,rules}),filter:editing.filter}),h('div',{className:'pk-u-sheet-footer'},h('button',{type:'submit',className:'pk-u-primary'},'保存规则'),button('取消',close))))));
  };
}
