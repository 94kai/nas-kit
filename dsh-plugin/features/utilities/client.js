window.__ModuleLoader__.load({
  id:'@local/pocket-kit-utilities',
  factory(require){
    const React=require('react'),h=React.createElement;
    /* KIT_CHROME */
    /* BEIJING_PASS_VIEW */
    /* BILL_MANAGER_VIEW */
    /* CRON_VIEW */
    const NS='pocket-kit-utilities';
    const messages={/* UTILITY_MESSAGES */};
    let translate=value=>value;
    const entries=[['beijing-pass','进京证','证件状态与办理提醒','M5 3h14v18H5z M8 7h8 M8 11h8 M8 15h5',40,'#7c5cd6'],['bill-manager','记账单','导入、归类与统一导出','M5 3h14v18l-3-2-4 2-4-2-3 2z M8 7h8 M8 11h8 M8 15h5',70,'#b4895b'],['cron','定时任务','管理 NAS 上的 crontab 定时任务','M12 3a9 9 0 1 0 9 9 M12 7v5l3 2 M9 2h6',80,'#4a7fd6']];
    const css=`
.pk-util{height:100%;min-width:0;display:flex;flex-direction:column;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);font:14px/1.55 system-ui,sans-serif;box-sizing:border-box}
.pk-util *{box-sizing:border-box}
.pk-util .pk-u-fieldset{border:0;margin:0;padding:0;min-width:0}
.pk-u-inner{flex:1;min-height:0;overflow:auto;width:100%;max-width:1060px;margin:0 auto;padding:0 24px max(28px,env(safe-area-inset-bottom));box-sizing:border-box}
.pk-util h1{font-size:24px;letter-spacing:-.5px;margin:0}
.pk-util h2{font-size:17px;margin:0 0 12px}
.pk-util h3{font-size:15px;margin:0}
.pk-u-sub,.pk-u-muted{color:var(--dsw-alias-label-secondary);font-size:13px}
.pk-u-sub{margin:4px 0 0}
.pk-u-card{min-width:0;padding:20px;border:1px solid var(--dsw-alias-border-l1);border-radius:16px;background:var(--dsw-alias-bg-layer-1);margin:14px 0}
.pk-u-row{display:flex;align-items:center;gap:10px;flex-wrap:wrap;min-width:0}
.pk-u-between{justify-content:space-between}
.pk-u-grow{flex:1;min-width:0}
.pk-u-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}
.pk-u-grid .pk-u-card{margin:0}
.pk-u-actions{display:flex;gap:8px;flex-wrap:wrap;align-items:center}
.pk-util button,.pk-util .pk-u-link,.pk-util input,.pk-util select,.pk-util textarea,.pk-util summary{font:inherit;color:inherit;border:1px solid var(--dsw-alias-border-l2);border-radius:10px;min-height:44px;padding:10px 13px;max-width:100%;background:var(--dsw-alias-bg-layer-1)}
.pk-util button,.pk-util .pk-u-link{cursor:pointer;min-width:44px;text-decoration:none;display:inline-flex;align-items:center;justify-content:center;gap:6px;overflow-wrap:anywhere}
.pk-util button:disabled{opacity:.5;cursor:not-allowed}
.pk-util .pk-u-primary{border-color:var(--dsw-alias-brand-primary);color:var(--dsw-alias-brand-primary);font-weight:600;background:var(--dsw-alias-bg-layer-2)}
.pk-util .pk-u-danger{color:var(--dsw-alias-state-error-primary)}
.pk-util label{display:flex;flex-direction:column;gap:6px;min-width:0;font-size:13px}
.pk-util input,.pk-util select,.pk-util textarea{font-size:16px;min-width:0;width:100%}
.pk-util textarea{resize:vertical;min-height:100px}
.pk-util label.pk-u-check{flex-direction:row;align-items:center;min-height:44px}
.pk-util .pk-u-check input{width:20px;min-height:20px;flex:none}
.pk-util :is(button,a,input,select,textarea,summary):focus-visible{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:3px}
.pk-u-list>article{padding:16px 0;border-bottom:1px solid var(--dsw-alias-border-l1);overflow-wrap:anywhere}
.pk-u-list>article:last-child{border-bottom:0}
.pk-u-badge{display:inline-block;padding:3px 9px;border-radius:6px;background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-secondary);font-size:12px}
.pk-u-empty{padding:30px 14px;text-align:center;color:var(--dsw-alias-label-secondary);border:1px dashed var(--dsw-alias-border-l2);border-radius:14px;margin:14px 0}
.pk-u-error{padding:12px 16px;border:1px solid var(--dsw-alias-state-error-primary);border-radius:10px;color:var(--dsw-alias-state-error-primary);overflow-wrap:anywhere}
.pk-u-status{min-height:26px;color:var(--dsw-alias-label-secondary);margin:10px 0}
.pk-u-wrap{overflow-wrap:anywhere;white-space:pre-wrap}
.pk-u-scroll{overflow:auto;max-width:100%;max-height:65dvh}
.pk-util table{border-collapse:collapse;width:100%;font-size:13px}
.pk-util th,.pk-util td{padding:10px 12px;text-align:left;border-bottom:1px solid var(--dsw-alias-border-l1);min-width:110px;max-width:320px;overflow-wrap:anywhere;vertical-align:top}
.pk-util th{position:sticky;top:0;background:var(--dsw-alias-bg-layer-2)}
.pk-u-form{display:grid;gap:14px}
.pk-util details{margin:12px 0}
.pk-util summary{cursor:pointer;font-weight:600}
.pk-u-metrics{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px;margin:14px 0}
.pk-u-metric{padding:16px;border-radius:14px;background:var(--dsw-alias-bg-layer-2);overflow-wrap:anywhere}
.pk-u-metric strong{font-size:23px;display:block}
.pk-u-terminal{font:13px/1.55 ui-monospace,monospace;white-space:pre;overflow:auto;padding:16px;border:1px solid var(--dsw-alias-border-l2);border-radius:12px;background:var(--dsw-alias-bg-layer-2);min-height:260px;max-height:55dvh;tab-size:4}
.pk-u-sticky{position:sticky;bottom:0;background:var(--dsw-alias-bg-base);padding:12px 0 max(12px,env(safe-area-inset-bottom));border-top:1px solid var(--dsw-alias-border-l1)}
.pk-records-page .pk-u-status:empty{display:none}
.pk-records-page .pk-u-status{margin:8px 0}
.pk-record-toolbar{display:flex;gap:8px;align-items:end;margin-bottom:12px}
.pk-record-toolbar>label{flex:1;min-width:0}
.pk-record-tools{display:flex;gap:10px;align-items:end;flex-wrap:wrap}
.pk-record-tools>label{flex:1;min-width:160px}
.pk-record-count{margin:10px 0}
.pk-record-tabs{display:flex;gap:6px;margin:0 0 14px}
.pk-record-tabs>button{flex:1;padding:10px 6px}
.pk-source-tabs>button{flex-wrap:wrap}
.pk-records-page .pk-u-primary{background:var(--dsw-alias-brand-primary);color:var(--dsw-alias-bg-base)}
.pk-records-page .pk-u-scroll{border:1px solid var(--dsw-alias-border-l1);border-radius:12px;max-height:60dvh}
.pk-bill-table table{border-collapse:separate;border-spacing:0}
.pk-bill-table th{position:sticky;top:0;z-index:2;background:var(--dsw-alias-bg-layer-2)}
.pk-util .pk-date-button{padding:6px 0;border:0;background:transparent;text-decoration:underline;text-underline-offset:4px;justify-content:flex-start;text-align:left}
.pk-util .pk-u-sheet{position:fixed;inset:0;width:min(720px,calc(100% - 24px));max-width:none;max-height:calc(100dvh - 24px);padding:0;border:1px solid var(--dsw-alias-border-l2);border-radius:18px;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);overflow:auto;overscroll-behavior:contain}
.pk-u-sheet::backdrop{background:rgb(0 0 0 / .45)}
.pk-u-sheet-head{position:sticky;top:0;z-index:5;display:flex;align-items:center;justify-content:space-between;gap:12px;padding:12px 16px;border-bottom:1px solid var(--dsw-alias-border-l1);background:var(--dsw-alias-bg-base)}
.pk-u-sheet-head h2{margin:0}
.pk-u-sheet-body{padding:16px}
.pk-u-sheet-footer{position:sticky;bottom:-16px;display:flex;flex-wrap:wrap;gap:8px;padding:12px 0 max(12px,env(safe-area-inset-bottom));background:var(--dsw-alias-bg-base);border-top:1px solid var(--dsw-alias-border-l1);z-index:4}
.pk-u-sheet-footer>button{flex:1}
.pk-util .pk-upload-button{position:relative;display:inline-flex;align-items:center;justify-content:center;min-height:44px;padding:10px 16px;border:1px solid var(--dsw-alias-border-l2);border-radius:10px;cursor:pointer}
.pk-upload-button input[type=file]{position:absolute;inset:0;width:100%;height:100%;opacity:0;cursor:pointer}
.pk-upload-button:focus-within{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:2px}
.pk-records-page .pk-u-card{margin:8px 0}
.pk-records-page .pk-u-card h2{margin-bottom:0}
@media(max-width:640px){.pk-u-inner{padding:0 12px}
.pk-u-card{padding:14px;border-radius:13px}
.pk-u-grid{grid-template-columns:1fr}
.pk-u-head{margin-bottom:18px;align-items:flex-start}
.pk-util h1{font-size:22px}
.pk-u-metrics{gap:7px}
.pk-u-metric{padding:11px}
.pk-u-metric strong{font-size:20px}
.pk-u-list .pk-u-actions{width:100%;margin-top:8px}
.pk-u-list .pk-u-actions>*{flex:1}
.pk-u-scroll{max-height:60dvh}}
.pk-util.pk-dense-page{overflow:hidden;font-size:13px}
.pk-dense-page .pk-u-inner{max-width:none;padding:4px 8px env(safe-area-inset-bottom);display:flex;flex-direction:column}
.pk-compact-content,.pk-compact-main{display:flex;flex-direction:column;flex:1;min-height:0;min-width:0}
.pk-dense-page button,.pk-dense-page .pk-u-link,.pk-dense-page select,.pk-dense-page input,.pk-dense-page summary,.pk-dense-page .pk-upload-button{min-height:34px;padding:5px 9px;border-radius:6px;font-size:13px;line-height:1.4}
.pk-dense-page input,.pk-dense-page select{font-size:16px}
.pk-compact-toolbar{display:flex;align-items:center;gap:6px;flex:none}
.pk-compact-toolbar>select{flex:1;width:0;min-width:70px}
.pk-compact-toolbar>button,.pk-compact-toolbar>.pk-u-link,.pk-compact-more>button{white-space:nowrap;flex-shrink:0}
.pk-util .pk-u-nav-icon{width:34px;min-width:34px;padding:0;display:inline-grid;place-items:center}
.pk-util .pk-u-nav-icon svg{width:17px;height:17px}
.pk-compact-more{position:relative}
.pk-compact-menu{position:absolute;right:0;top:calc(100% + 5px);z-index:10;width:190px;padding:5px;background:var(--dsw-alias-bg-layer-1);border:1px solid var(--dsw-alias-border-l2);border-radius:8px;box-shadow:0 4px 18px rgb(0 0 0 / .15)}
.pk-compact-menu>button{display:flex;width:100%;justify-content:flex-start;min-height:36px;border:0}
.pk-compact-menu p{font-size:12px;color:var(--dsw-alias-label-secondary);margin:5px;padding:5px 0;border-top:1px solid var(--dsw-alias-border-l1)}
.pk-compact-search{display:flex;align-items:center;gap:8px;margin:6px 0;flex:none}
.pk-compact-search input{flex:1;width:0;min-width:0}
.pk-compact-search>span{white-space:nowrap;font-size:12px}
.pk-dense-page .pk-u-scroll.pk-bill-table{flex:1;min-height:0;max-height:none;border-radius:5px}
.pk-dense-page .pk-bill-table table{font-size:12px;width:max-content;min-width:100%;line-height:1.4}
.pk-dense-page .pk-bill-table th,.pk-dense-page .pk-bill-table td{padding:6px 8px;min-width:68px;max-width:none;white-space:nowrap;height:30px;vertical-align:middle}
.pk-dense-page .pk-bill-table tbody tr:nth-child(even){background:var(--dsw-alias-bg-layer-1)}
.pk-dense-page .pk-bill-table th:first-child,.pk-dense-page .pk-bill-table td:first-child{position:sticky;left:0;background:var(--dsw-alias-bg-layer-1);z-index:1;border-right:1px solid var(--dsw-alias-border-l1)}
.pk-dense-page .pk-bill-table th:first-child{z-index:3}
.pk-dense-page .pk-u-status{font-size:12px;min-height:0;padding:0;margin:3px 0}
.pk-dense-page .pk-u-sheet{width:min(620px,calc(100% - 16px));max-height:calc(100dvh - 16px);border-radius:10px}
.pk-dense-page .pk-u-sheet-head{padding:8px 10px}
.pk-dense-page .pk-u-sheet-head h2{font-size:16px}
.pk-dense-page .pk-u-sheet-body{padding:10px}
.pk-dense-page .pk-u-form{gap:8px}
.pk-bill-rule{display:grid;gap:6px;padding:8px 0;border-bottom:1px solid var(--dsw-alias-border-l1)}
.pk-dense-page label{gap:3px;font-size:12px}
.pk-bill-rule-categories{display:grid;grid-template-columns:1fr 1fr;gap:8px}
.pk-bill-rule-categories>label{min-width:0}
.pk-dense-page .pk-u-sheet-footer{bottom:-10px;padding:8px 0 max(8px,env(safe-area-inset-bottom))}
.pk-bill-import-row{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 0;border-bottom:1px solid var(--dsw-alias-border-l1)}
.pk-bill-import-row small{display:block;color:var(--dsw-alias-label-secondary);font-size:12px}
.pk-bill-source{padding:8px 0;border-bottom:1px solid var(--dsw-alias-border-l1)}
.pk-cron-cmd{font:12px/1.5 ui-monospace,monospace;white-space:pre-wrap;overflow-wrap:anywhere;padding:8px 10px;margin:8px 0;border:1px solid var(--dsw-alias-border-l1);border-radius:8px;background:var(--dsw-alias-bg-layer-2)}
`;
    function useApi(feature){
      const controllers=React.useRef(new Set());
      React.useEffect(()=>()=>{for(const c of controllers.current)c.abort();controllers.current.clear();},[]);
      return React.useCallback(async(path,method='GET',body,options={})=>{
        const c=new AbortController();controllers.current.add(c);
        try{const url=new URL(`api/pocket-kit/${feature}${options.upload?'/upload'+path:''}`,document.baseURI);const response=await fetch(url,{method:'POST',credentials:'same-origin',cache:'no-store',signal:c.signal,headers:options.upload?{'X-Pocket-Kit':'1'}:{'Content-Type':'application/json','X-Pocket-Kit':'1'},body:options.upload?body:JSON.stringify({path,method,body})});
          if(!response.ok){let data;try{data=await response.json();}catch{}throw new Error(data?.error||`请求失败（${response.status}），请刷新后重试`);}
          return options.blob?await response.blob():await response.json();
        }finally{controllers.current.delete(c);}
      },[feature]);
    }
    function useTask(){const [busy,setBusy]=React.useState(false),[error,setError]=React.useState(''),[notice,setNotice]=React.useState('');const locked=React.useRef(false),alive=React.useRef(true);React.useEffect(()=>{alive.current=true;return()=>{alive.current=false;};},[]);const run=async(fn,message='已更新')=>{if(locked.current)return;locked.current=true;setBusy(true);setError('');setNotice('');try{const result=await fn();if(alive.current)setNotice(message);return result;}catch(e){if(alive.current&&e.name!=='AbortError')setError(e.message);}finally{locked.current=false;if(alive.current)setBusy(false);}};return {busy,error,notice,run};}
    const button=(label,onClick,disabled=false,kind='')=>{
      const icon=typeof window!=='undefined'&&window.__pkStandalone===true&&(label==='首页'||label==='会话')?(label==='首页'?KitHomeIcon:KitChatIcon):null;
      return h('button',{type:'button',onClick,disabled,className:(kind?'pk-u-'+kind:'')+(icon?' pk-u-nav-icon':''),'aria-label':icon?label:undefined,title:icon?label:undefined},icon?h(icon):label);
    };
    const field=(label,value,set,options={})=>h('label',null,label,h('input',{value:value??'',onChange:e=>set(e.target.value),...options}));
    const select=(label,value,set,items)=>h('label',null,label,h('select',{value,onChange:e=>set(e.target.value)},items.map(([id,label])=>h('option',{key:id,value:id},label))));
    const check=(label,value,set)=>h('label',{className:'pk-u-check'},h('input',{type:'checkbox',checked:value,onChange:e=>set(e.target.checked)}),label);
    const card=(title,...children)=>h('section',{className:'pk-u-card'},title&&h('h2',null,title),...children);
    const empty=text=>h('div',{className:'pk-u-empty'},text);
    function Status({task}){return h(React.Fragment,null,task.error&&h('div',{className:'pk-u-error',role:'alert'},task.error),h('div',{className:'pk-u-status',role:'status','aria-live':'polite'},task.busy?translate('正在处理…'):translate(task.notice)));}
    function downloadLink(feature,params,label='下载'){return h('a',{className:'pk-u-link',href:new URL(`api/pocket-kit/${feature}/download?${new URLSearchParams(params)}`,document.baseURI).href,download:''},label);}
    async function saveBlob(blob,name){const url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);}
    function Sheet({title,onClose,busy,children}){
      const ref=React.useRef(null),close=React.useRef(onClose);close.current=onClose;
      React.useEffect(()=>{const previous=document.activeElement,dialog=ref.current;dialog.showModal();return()=>{dialog.close();previous?.focus?.();};},[]);
      return h('dialog',{ref,className:'pk-u-sheet','aria-label':title,onCancel:e=>{e.preventDefault();if(!busy)close.current();},onClick:e=>{if(e.target===ref.current&&!busy)close.current();}},h('div',{className:'pk-u-sheet-head'},h('h2',null,title),button('关闭',onClose,busy)),h('div',{className:'pk-u-sheet-body'},children));
    }
    const shared={Sheet,t:(...args)=>translate(...args),h,useApi,useTask,button,field,select,check,card,empty,Status,downloadLink,saveBlob};
    const views={'beijing-pass':createBeijingPassView(React,shared),'bill-manager':createBillManagerView(React,shared),'cron':createCronView(React,shared)};
    function Icon({path}){return h('svg',{width:21,height:21,viewBox:'0 0 24 24',fill:'none',stroke:'currentColor',strokeWidth:1.65,strokeLinecap:'round',strokeLinejoin:'round','aria-hidden':true},h('path',{d:path}));}
    // Root section = app bar + scrolling content + tab bar; dense pages keep their own inner flex column.
    function Page({entry,chat,open}){const [id,title]=entry,t=translate,dense=['bill-manager'].includes(id),panel='pocket-kit.'+id,meta=kitTool(panel);return h('section',{className:'pk-util'+(dense?' pk-dense-page':''),'aria-label':t(id)},h('style',null,css),h(KitAppBar,{panel,title:t(id),accent:meta?.accent,icon:meta?.icon,open}),h('div',{className:'pk-u-inner'},h(views[id],{chat,home:()=>open(KIT_HOME)})),h(KitTabBar,{active:panel,open,chat}));}
    return {inject:['slots','layout','locale'],apply(ctx){
      const zh={...messages,...Object.fromEntries(entries.flatMap(([id,title,description])=>[[id,title],[id+'-description',description]]))};zh.back='返回工具箱';
      translate=value=>zh[value]??value;
      ctx.effect(()=>ctx.locale.register(NS,{zh,en:{...zh,'刷新':'Refresh','取消':'Cancel','删除':'Delete','编辑':'Edit','保存记录':'Save record','新增记录':'Add record','添加':'Add','打开':'Open','根目录':'Root folder','导出 Excel':'Export Excel','上一页':'Previous','下一页':'Next','姓名':'Name','目录设置':'Folder settings','刷新会话':'Refresh sessions','打开会话':'Open session','发送并回车':'Send and enter','暂停刷新':'Pause refresh','继续刷新':'Resume refresh',back:'Back to toolbox',terminal:'Terminal','beijing-pass':'Beijing entry permit','bill-manager':'Bills',cron:'Scheduled tasks'}}));
      for(const entry of entries){const [id,title,description,path,order,accent]=entry,panel='pocket-kit.'+id;
        kitRegisterTool(panel,{card:id,title:translate(id),description:translate(id+'-description'),accent,order,icon:()=>h(Icon,{path})});
        ctx.slots.inject('main',()=>ctx.slots.register({name:'main',key:panel,locale:NS},props=>h(Page,{...props,entry,open:id=>ctx.layout.selectPanel(id),chat:()=>ctx.layout.selectPanel(null)})));
        ctx.slots.inject('local.pocket-kit.home.tool',()=>ctx.slots.register({name:'local.pocket-kit.home.tool',id:panel,order,locale:NS},({renderCard,t})=>renderCard({id,title:t(id),description:t(id+'-description'),icon:h(Icon,{path}),onClick:()=>ctx.layout.selectPanel(panel)})));
      }
      ctx.effect(()=>()=>{if(entries.some(([id])=>'pocket-kit.'+id===ctx.layout.panelInfo.getSnapshot().activePanelId))ctx.layout.selectPanel(null);});
    }};
  }
});
