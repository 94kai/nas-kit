function createCronView(React,{h,useApi,useTask,button,field,check,card,empty,Status,Sheet}){
  const DAYS=['周日','周一','周二','周三','周四','周五','周六'],pad=v=>String(v).padStart(2,'0');
  // 把常见的 crontab 写法翻成中文；翻不出来就返回空，界面只显示原文。
  function describe(schedule){
    const f=String(schedule).trim().split(/\s+/);if(f.length!==5)return'';
    const [mi,ho,dom,mon,dow]=f,time=/^\d+$/.test(mi)&&/^\d+$/.test(ho)?`${pad(ho)}:${pad(mi)}`:'';
    const everyHour=/^\*\/(\d+)$/.exec(ho),everyMinute=/^\*\/(\d+)$/.exec(mi);
    if(dom==='*'&&mon==='*'){
      if(/^\d$/.test(dow)&&time)return`${DAYS[Number(dow)%7]} ${time}`;
      if(dow==='1-5'&&time)return`工作日 ${time}`;
      if(dow==='*'&&time)return`每天 ${time}`;
      if(dow==='*'&&everyHour&&/^\d+$/.test(mi))return`每 ${everyHour[1]} 小时的第 ${mi} 分`;
      if(dow==='*'&&ho==='*'&&everyMinute)return`每 ${everyMinute[1]} 分钟`;
    }
    if(/^\d+$/.test(dom)&&mon==='*'&&dow==='*'&&time)return`每月 ${dom} 日 ${time}`;
    return '';
  }
  return function CronView(){
    const api=useApi('cron'),task=useTask();
    const [data,setData]=React.useState(null),[editing,setEditing]=React.useState(null),[log,setLog]=React.useState(null),[result,setResult]=React.useState(null);
    const load=async()=>setData(await api('/jobs'));
    React.useEffect(()=>{task.run(load,'');},[api]);
    const act=(fn,message)=>task.run(async()=>{await fn();await load();},message);
    const refreshLog=()=>task.run(async()=>setLog(await api('/log?lines=200')),'');
    const save=draft=>task.run(async()=>{
      setData(await api(draft.name&&data.jobs.some(job=>job.name===draft.name)?`/jobs/${draft.name}`:'/jobs',draft.name&&data.jobs.some(job=>job.name===draft.name)?'PUT':'POST',{schedule:draft.schedule,command:draft.command,enabled:draft.enabled}));
      setEditing(null);
    },'任务已保存');
    const foreignCard=data&&data.foreign.length?card('crontab 里有工具箱之外的任务',h('p',{className:'pk-u-muted'},'同步会用任务列表整个覆盖 crontab，下面这些条目会被清掉。确认它们不再需要后再覆盖。'),h('pre',{className:'pk-u-terminal pk-u-scroll'},data.foreign.join('\n')),h('div',{className:'pk-u-actions'},button('强制覆盖',()=>{if(window.confirm('确定用工具箱的任务覆盖整个 crontab？上面列出的条目会被删除。'))act(()=>api('/sync','POST',{force:true}),'已按工具箱任务覆盖 crontab');},task.busy,'danger'))):null;
    const reading=describe(editing?.schedule)?`解读：${describe(editing.schedule)}`:'示例：0 20 * * 1 = 每周一 20:00；*/10 * * * * = 每 10 分钟';
    return h('fieldset',{className:'pk-u-fieldset',disabled:task.busy},h(Status,{task}),
      card('定时任务',h('div',{className:'pk-u-row pk-u-between'},h('p',{className:'pk-u-muted'},`以 ${data?.user??''} 用户的 crontab 运行 · `+(data?(data.inSync?'与 crontab 已同步':'与 crontab 不一致，点「同步到 crontab」对齐'):'正在读取…')),h('div',{className:'pk-u-actions'},button('刷新',()=>act(load,'已刷新'),task.busy),button('同步到 crontab',()=>act(()=>api('/sync','POST',{}),'已同步到 crontab'),task.busy||!data||data.inSync),button('新建任务',()=>setEditing({name:'',schedule:'',command:'',enabled:true}),task.busy,'primary'))),
      foreignCard,
      !data?empty('正在读取…'):data.jobs.length===0?empty('还没有任务。点「新建任务」创建第一条。'):h('div',{className:'pk-u-list'},data.jobs.map(job=>h('article',{key:job.name},
        h('div',{className:'pk-u-row pk-u-between'},h('strong',null,job.name),h('div',{className:'pk-u-actions'},h('span',{className:'pk-u-badge'},describe(job.schedule)||job.schedule),h('span',{className:'pk-u-badge'},job.enabled?(job.installed?'已启用':'待同步'):'已停用'))),
        describe(job.schedule)&&h('p',{className:'pk-u-muted'},job.schedule),
        h('pre',{className:'pk-cron-cmd'},job.command),
        h('div',{className:'pk-u-actions'},button('立即运行',()=>task.run(async()=>setResult({name:job.name,...await api('/run','POST',{name:job.name})}),''),task.busy||!job.enabled),button('编辑',()=>setEditing({name:job.name,schedule:job.schedule,command:job.command,enabled:job.enabled}),task.busy),button(job.enabled?'停用':'启用',()=>act(()=>api(`/jobs/${job.name}`,'PUT',{enabled:!job.enabled}),job.enabled?'已停用':'已启用'),task.busy),button('删除',()=>{if(window.confirm(`删除任务「${job.name}」并从 crontab 移除？`))act(()=>api(`/jobs/${job.name}`,'DELETE',{}),'任务已删除');},task.busy,'danger')))))),
      result&&card(`运行结果 · ${result.name}`,h('p',{className:'pk-u-muted'},`退出码 ${result.exitCode} · 用时 ${(result.durationMs/1000).toFixed(1)} 秒`),h('pre',{className:'pk-u-terminal pk-u-scroll'},result.output||'（没有输出）'),h('div',{className:'pk-u-actions'},button('清除',()=>setResult(null)),button('查看日志',refreshLog,task.busy))),
      card('执行日志',h('p',{className:'pk-u-muted'},data?.logFile??''),h('div',{className:'pk-u-actions'},button(log?'刷新日志':'查看日志',refreshLog,task.busy)),log&&h('pre',{className:'pk-u-terminal pk-u-scroll'},log.lines.join('\n')||'（空）')),
      data&&h('details',null,h('summary',null,'当前 crontab'),h('pre',{className:'pk-u-terminal pk-u-scroll'},data.crontab||'（空）')),
      editing&&h(Sheet,{title:editing.name?`编辑任务 · ${editing.name}`:'新建任务',onClose:()=>setEditing(null),busy:task.busy},
        h(Status,{task}),
        h('form',{className:'pk-u-form',onSubmit:e=>{e.preventDefault();save(editing);}},
          field('名称（字母、数字、. _ -，创建后不可改）',editing.name,v=>setEditing({...editing,name:v}),{placeholder:'backup-baidu-notify',disabled:Boolean(editing.name),autoComplete:'off',maxLength:64,required:!editing.name,spellCheck:false}),
          field('时间（分 时 日 月 周）',editing.schedule,v=>setEditing({...editing,schedule:v}),{placeholder:'0 20 * * 1',autoComplete:'off',required:true,spellCheck:false}),
          h('p',{className:'pk-u-muted'},reading),
          h('label',null,'命令（以运行 DSH 的用户执行，输出追加到执行日志）',h('textarea',{value:editing.command,onChange:e=>setEditing({...editing,command:e.target.value}),rows:4,required:true,spellCheck:false,style:{fontFamily:'ui-monospace,monospace'}})),
          check('启用（停用的任务保留在列表里，但不写进 crontab）',editing.enabled,v=>setEditing({...editing,enabled:v})),
          h('div',{className:'pk-u-sheet-footer'},button('取消',()=>setEditing(null),task.busy),h('button',{type:'submit',className:'pk-u-primary',disabled:task.busy},'保存')))));
  };
}
