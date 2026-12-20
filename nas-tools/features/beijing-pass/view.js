function createBeijingPassView(React,{t,h,useApi,useTask,button,field,select,card,empty,Status}){
  const css=`.pk-pass-badge{display:inline-flex;align-items:center;gap:.45em;border-radius:999px;padding:3px 10px;font-size:13px;font-weight:650;color:var(--pass-fg,#455467);background:var(--pass-bg,#edf0f4)}
.pk-pass-badge::before{content:"";width:.55em;height:.55em;border-radius:50%;background:currentColor;flex:none}
.pk-pass-on{--pass-fg:#166548;--pass-bg:#def4e8}.pk-pass-wait{--pass-fg:#805000;--pass-bg:#fff0d1}.pk-pass-off{--pass-fg:#93403b;--pass-bg:#fae8e6}
.pk-pass-summary{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin:0 0 8px}.pk-pass-summary p,.pk-pass-record p{margin:5px 0}.pk-pass-record{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap}
@media(prefers-color-scheme:dark){.pk-pass-badge{--pass-fg:#ced5df;--pass-bg:#353d48}.pk-pass-on{--pass-fg:#a6e5c1;--pass-bg:#203c30}.pk-pass-wait{--pass-fg:#f2d290;--pass-bg:#463a22}.pk-pass-off{--pass-fg:#f2b5ae;--pass-bg:#4b302e}}`;
  const badge=(text,tone='')=>h('span',{className:'pk-pass-badge '+(tone?'pk-pass-'+tone:'')},text);
  function permitDay(value){
    const m=/^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:\D|$)/.exec(value||'');
    if(!m)return '';
    const day=`${m[1]}-${m[2].padStart(2,'0')}-${m[3].padStart(2,'0')}`;
    const stamp=Date.parse(day+'T00:00:00Z');
    return Number.isFinite(stamp)&&new Date(stamp).toISOString().slice(0,10)===day?day:'';
  }
  function permitState(r,today){
    const status=(r.status||'').trim(), from=permitDay(r.validFrom), to=permitDay(r.validTo);
    const state=(label,tone,covers)=>({label,tone,covers});
    if(/失效|过期|已到期|无效|作废|撤销|取消|失败|驳回|不通过|未通过/.test(status))return state(status,'off',false);
    if(/待生效|未生效|审核中|审批中|办理中|待审核|申请中/.test(status))return state(status,'wait',false);
    if(from&&to&&to<from)return state(status||'有效期异常','',null);
    if(to&&to<today)return state('已过期','off',false);
    if(from&&from>today)return state('待生效','wait',false);
    if(from&&to&&/^(生效中|已生效|有效|审核通过|审批通过|办理成功|已办结)/.test(status))return state('生效中','on',true);
    return state(status||'状态未知','',null);
  }
  function vehicleCard(v,today){
    const records=v.records.map(r=>({...r,...permitState(r,today)}));
    const summary=records.some(r=>r.covers===true)?badge('今日有有效进京证','on'):
      records.some(r=>r.covers===null)?badge('今日是否有证待确认','wait'):badge('今日无有效进京证','off');
    return card(v.plate,h('div',{className:'pk-pass-summary'},summary,h('small',{className:'pk-u-muted'},`${today} · 北京时间`)),
      h('p',{className:'pk-u-muted'},[v.brand,v.vehicleTypeName].filter(Boolean).join(' · ')),
      h('div',{className:'pk-u-actions'},h('span',{className:'pk-u-badge'},t('已办理 ')+(v.usedTimes??'—')+t(' 次')),h('span',{className:'pk-u-badge'},t('剩余 ')+(v.remainingTimes??'—')+t(' 次'))),
      records.length?h('div',{className:'pk-u-list'},records.map((r,i)=>h('article',{key:i,className:'pk-pass-record'},badge(r.label,r.tone),h('p',{className:'pk-u-muted'},[r.validFrom,r.validTo].filter(Boolean).join(' — ')||'有效期未知')))):h('p',null,t('未查询到证件记录')),
      v.cannotApplyReason&&h('p',{className:'pk-u-muted'},v.cannotApplyReason));
  }
  return function BeijingPassView(){
    const api=useApi('beijing-pass'),task=useTask();const [config,setConfig]=React.useState(null),[data,setData]=React.useState(null),[vehicle,setVehicle]=React.useState(''),[entryType,setEntryType]=React.useState('01'),[date,setDate]=React.useState(new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai'}).format(new Date())),[secrets,setSecrets]=React.useState({stateAuth:'',ssoAuth:''});
    const load=async()=>setConfig(await api('/config'));
    const today=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());
    const query=()=>task.run(async()=>{
      setData(null);
      await load();
      const value=await api('/prepare');setData(value);
      setVehicle(current=>value.vehicles.some(v=>String(v.id)===current)?current:String(value.vehicles[0]?.id||''));
    },t('已查询最新状态'));
    React.useEffect(()=>{query();},[api]);
    const auto=config?.automation;
    const autoBadge=!auto?badge('读取中'):auto.error?badge('状态异常','off'):!auto.enabled?badge('已关闭','off'):auto.nextCheckAt?badge('已开启','on'):badge('已暂停','wait');
    const autoHint=!auto?(task.error?'状态未获取，请重试。':'正在读取每日办理设置…'):auto.error?'配置异常，请检查自动办理设置。':!auto.enabled?'不会自动提交申请。':auto.nextCheckAt?'每天 22:00（北京时间）检查次日证件，必要时提交申请。':'当前未安排每日检测。';
    return h('fieldset',{className:'pk-u-fieldset',disabled:task.busy},h('style',null,css),h(Status,{task}),
      card(t('证件概览'),h('div',{className:'pk-pass-summary'},h('p',{className:'pk-u-muted'},'进入页面自动查询官方状态，不会提交申请。'),button(t('查询最新状态'),query,task.busy,'primary')),
        h('div',{className:'pk-pass-summary'},h('strong',null,'每日自动办理'),auto?autoBadge:badge(task.error?'未获取':'读取中')),h('p',{className:'pk-u-muted'},autoHint),
        !data&&empty(task.error?'未获取证件记录，请点击「查询最新状态」重试。':'正在查询车辆与证件有效期…'),
        data&&!data.vehicles.length&&empty('未查询到车辆'),
        data&&h('div',{className:'pk-u-grid'},data.vehicles.map(v=>vehicleCard(v,today)))),
      config?.monitor&&card(t('最近申请'),h('p',null,[config.monitor.plate,config.monitor.applyDate,config.monitor.lastStatus||config.monitor.status].filter(Boolean).join(' · ')),h('p',{className:'pk-u-muted'},t('检查 ')+config.monitor.attempts+'/'+config.monitor.maxAttempts+t(' 次')),config.monitor.lastError&&h('p',{className:'pk-u-error'},config.monitor.lastError),button(t('刷新审核状态'),query,task.busy)),
      data&&card(t('办理进京证'),data.destination?h('p',{className:'pk-u-wrap'},t('目的地：')+[data.destination.area,data.destination.address,data.destination.detail].filter(Boolean).join(' ')):h('p',{className:'pk-u-error'},t('尚未配置固定目的地，请先在后端补充迁移配置。')),h('div',{className:'pk-u-grid'},select(t('车辆'),vehicle,setVehicle,data.vehicles.map(v=>[String(v.id),v.plate])),select(t('证件类型'),entryType,setEntryType,[['01',t('六环内')],['02',t('六环外')]]),field(t('生效日期'),date,setDate,{type:'date'})),h('p',{className:'pk-u-muted'},t('提交前会再次校验证件状态，避免重复办理。可能消耗办理额度。')),button(t('确认并提交办理'),()=>{const plate=data.vehicles.find(v=>String(v.id)===vehicle)?.plate;if(window.confirm(`确认替 ${plate} 办理 ${date} 起生效的${entryType==='01'?t('六环内'):t('六环外')}进京证？将向官方提交真实申请。`))task.run(async()=>{await api('/apply','POST',{confirmed:true,vehicleId:vehicle,entryType,applyDate:date});await load();},t('申请已提交，请查询审核结果'));},task.busy||!data.submitEnabled||!vehicle,'primary')),
      config&&card(t('自动办理与提醒'),h('div',{className:'pk-pass-summary'},h('strong',null,'每日自动办理'),autoBadge),h('p',{className:'pk-u-muted'},autoHint),config.automation.lastRun&&h('p',{className:'pk-u-wrap'},config.automation.lastRun.message),h('div',{className:'pk-u-actions'},button(config.automation.enabled?t('暂停自动办理'):t('启用每日自动办理'),()=>{const enabled=!config.automation.enabled;if(enabled&&!window.confirm(t('已确认旧系统自动办理停止？启用后每天 22:00 会检查并在必要时提交次日进京证，发送提醒。')))return;task.run(async()=>{await api('/automation','PUT',{enabled,vehicleId:vehicle||config.automation.vehicleId,entryType});await load();},enabled?t('自动办理已开启'):t('自动办理已暂停'));},task.busy||(!vehicle&&!config.automation.vehicleId)),button(t('立即检测一次'),()=>{if(window.confirm(t('立即检测证件；若已启用自动办理，可能提交真实申请并发送通知。继续？')))task.run(async()=>{await api('/automation/check','POST');await load();},t('检测已完成'));},task.busy))),
      card(t('凭据与接口'),h('p',{className:'pk-u-muted'},t('已保存的凭据不回显、不存入浏览器。留空表示保留现有值。')),config&&h('p',null,t('状态凭据：')+(config.configured.stateAuth?t('已配置'):t('未配置'))+t(' · 登录凭据：')+(config.configured.ssoAuth?t('已配置'):t('未配置'))+t(' · SCMax 通知：')+((config.configured.scmax??config.configured.feishuWebhook)?t('已配置'):t('未配置'))),h('p',{className:'pk-u-muted'},t('SCMax SendKey 从服务端 ~/.scmax-key 读取，不在这里填写。')),h('details',null,h('summary',null,t('更新凭据')),h('form',{className:'pk-u-form',onSubmit:e=>{e.preventDefault();task.run(async()=>{setConfig(await api('/config','PUT',secrets));setSecrets({stateAuth:'',ssoAuth:''});},t('凭据已更新'));}},...Object.entries({stateAuth:t('状态接口 Authorization'),ssoAuth:t('登录接口 Authorization')}).map(([key,label])=>field(label,secrets[key],v=>setSecrets({...secrets,[key]:v}),{type:'password',autoComplete:'new-password'})),h('button',{type:'submit',disabled:task.busy},t('保存凭据'))))));
  };
}
