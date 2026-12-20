function createFeature(React) {
    
    const h = React.createElement;
    /* KIT_CHROME */
    const PANEL = 'pocket-kit.home';
    const NS = 'pocket-kit-home';
    const dictionaries = {
      zh: {title:'工具箱',subtitle:'常用工具，一触即达。',tools:'工具',links:'常用网站',details:'管理链接',chat:'返回会话',loading:'正在加载快捷链接…',error:'快捷链接暂时无法加载。工具入口仍可使用。',retry:'重新加载',empty:'还没有配置快捷链接。',newTab:'在新标签页打开',refresh:'刷新链接',open:'打开'},
      en: {title:'工具箱',subtitle:'Your tools and everyday links, in one place.',tools:'Tools',links:'Quick links',details:'Manage links',chat:'Back to chat',loading:'Loading quick links…',error:'Quick links are unavailable. Your tools are still accessible.',retry:'Retry',empty:'No quick links configured yet.',newTab:'Opens in a new tab',refresh:'Refresh links',open:'Open'}
    };
    const css = `
.pk-home{height:100%;min-width:0;box-sizing:border-box;display:flex;flex-direction:column;color:var(--dsw-alias-label-primary);background:var(--dsw-alias-bg-base);font:14px/1.5 system-ui,sans-serif}
.pk-home *{box-sizing:border-box}.pk-home-scroll{flex:1;min-height:0;overflow:auto;padding:0 20px}.pk-home-inner{max-width:1000px;margin:auto;padding:6px 0 24px}.pk-home-header{display:flex;align-items:flex-end;justify-content:space-between;gap:12px;margin:0 0 18px}.pk-home-header h1{font-size:28px;font-weight:750;letter-spacing:-.7px;line-height:1.15;margin:0}.pk-home-header p{margin:6px 0 0;font-size:13px;color:var(--dsw-alias-label-tertiary)}
.pk-home-section{margin:0 0 22px}.pk-home-section-head{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:10px;padding:0 2px}.pk-home-section-head h2{font-size:15px;font-weight:650;margin:0}.pk-home-section-head .pk-home-meta{font-size:12px;color:var(--dsw-alias-label-tertiary)}.pk-home-actions{display:flex;gap:4px;flex-wrap:wrap}.pk-home .pk-home-button{min-height:44px;min-width:44px;padding:8px 12px;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 9%,transparent);border-radius:11px;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-secondary);font-family:inherit;font-size:13px;font-weight:500;line-height:1.2;cursor:pointer}.pk-home-actions .pk-home-button{border-color:transparent;background:transparent}.pk-home .pk-home-button:disabled{opacity:.5;cursor:default}
.pk-home-tools{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:4px 6px}.pk-home .pk-home-tool{--tool-color:#6f5cf0;min-width:0;display:flex;flex-direction:column;align-items:center;gap:6px;padding:10px 2px 8px;border:0;border-radius:14px;background:transparent;color:inherit;font:inherit;cursor:pointer;text-align:center}.pk-home-tool-icon{display:grid;place-items:center;flex:none;width:48px;height:48px;border-radius:15px;background:color-mix(in srgb,var(--tool-color) 13%,var(--dsw-alias-bg-base));color:var(--tool-color);box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--tool-color) 10%,transparent)}.pk-home-tool-icon svg{width:24px;height:24px}.pk-home-tool-text{min-width:0}.pk-home-tool-heading{display:block;font-size:12px;font-weight:500;line-height:1.3;color:var(--dsw-alias-label-primary);overflow-wrap:anywhere}.pk-home-tool-description{display:none}
@media(min-width:721px){.pk-home-scroll{padding:0 32px}.pk-home-inner{padding-top:18px}.pk-home-header h1{font-size:30px}.pk-home-tools{gap:12px}.pk-home .pk-home-tool{flex-direction:row;align-items:center;justify-content:flex-start;text-align:left;gap:14px;min-height:88px;padding:16px 18px;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 7%,transparent);border-radius:16px;background:var(--dsw-alias-bg-base)}.pk-home-tool-description{display:block;font-size:12px;line-height:1.5;color:var(--dsw-alias-label-secondary);margin-top:3px}.pk-home-tool-heading{font-size:15px;font-weight:650}.pk-home-links{grid-template-columns:repeat(3,minmax(0,1fr));gap:10px}}
.pk-home-links{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}.pk-home .pk-home-link{min-width:0;display:flex;align-items:center;gap:10px;min-height:54px;padding:10px 12px;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 7%,transparent);border-radius:14px;text-decoration:none;color:inherit;background:var(--dsw-alias-bg-base)}.pk-home-link-icon{flex:none;width:30px;height:30px;display:grid;place-items:center;border-radius:9px;background:color-mix(in srgb,var(--dsw-alias-label-primary) 4%,var(--dsw-alias-bg-base));color:#6f5cf0;font-size:13px;font-weight:700}.pk-home-link-icon img{width:22px;height:22px;object-fit:contain}.pk-home-link-text{flex:1;min-width:0;overflow-wrap:anywhere}.pk-home-link-text strong{display:block;font-size:13px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.pk-home-link-text small{display:block;color:var(--dsw-alias-label-tertiary);font-size:11px;margin-top:1px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.pk-home-status{padding:18px;border:1px dashed color-mix(in srgb,var(--dsw-alias-label-primary) 15%,transparent);border-radius:14px;color:var(--dsw-alias-label-secondary)}.pk-home-status p{margin:0 0 10px}.pk-home :is(button,a):focus-visible,.pk-home-launcher:focus-visible{outline:2px solid #6f5cf0;outline-offset:3px}
.pk-home-footer{width:100%;min-width:0;color:var(--dsw-alias-label-primary)}.pk-home-launcher{display:flex;align-items:center;gap:8px;width:100%;min-width:44px;min-height:44px;padding:8px calc(var(--dsw-sidebar-row-padding,12px) - var(--dsw-sidebar-paint-inset,3px));border:0;border-inline:var(--dsw-sidebar-paint-inset,3px) solid transparent;border-radius:var(--dsw-radius-md);background:transparent;background-clip:padding-box;color:inherit;text-align:left;font:inherit;cursor:pointer}.pk-home-footer[data-wide=false] .pk-home-launcher{width:44px;padding:0;justify-content:center;border:0}.pk-home-launcher[aria-current=page]{background-color:var(--dsw-alias-interactive-bg-hover)}
@media(max-width:360px){.pk-home-scroll{padding:0 14px}.pk-home-header h1{font-size:25px}}
@media(hover:hover){.pk-home .pk-home-tool:hover{background:color-mix(in srgb,var(--tool-color) 7%,var(--dsw-alias-bg-base))}.pk-home .pk-home-link:hover,.pk-home .pk-home-button:hover{background:color-mix(in srgb,#6f5cf0 4%,var(--dsw-alias-bg-base))}.pk-home-launcher:hover{background-color:var(--dsw-alias-interactive-bg-hover)}}
@media(prefers-reduced-motion:no-preference){.pk-home-tool,.pk-home-link{transition:background-color .15s,border-color .15s,box-shadow .15s}}
`;
    function HomeIcon({size=20}){return h('svg',{width:size,height:size,viewBox:'0 0 24 24',fill:'none',stroke:'currentColor',strokeWidth:1.7,strokeLinecap:'round',strokeLinejoin:'round','aria-hidden':true},h('path',{d:'M4 7h16v14H4z M9 7V3h6v4 M4 12h16 M10 12v3h4v-3'}));}
    function greeting(){
      try{
        const now=new Date(),hour=now.getHours();
        const part=hour<6?'夜深了':hour<12?'早上好':hour<18?'下午好':'晚上好';
        const date=new Intl.DateTimeFormat('zh-CN',{month:'long',day:'numeric',weekday:'long'}).format(now);
        return part+' · '+date;
      }catch{return '';}
    }
    function useLinks(){
      const [state,setState]=React.useState({loading:true,error:false,items:[]}),[version,setVersion]=React.useState(0);
      React.useEffect(()=>{
        const reload=()=>setVersion(value=>value+1);
        window.addEventListener('pocket-kit:bookmarks-changed',reload);
        return()=>window.removeEventListener('pocket-kit:bookmarks-changed',reload);
      },[]);
      React.useEffect(()=>{
        const controller=new AbortController();setState(current=>({...current,loading:true,error:false}));
        const load=path=>fetch(new URL(path,document.baseURI),{credentials:'same-origin',cache:'no-store',signal:controller.signal})
          .then(async response=>{if(!response.ok)throw new Error();const value=await response.json();return Array.isArray(value.items)?value.items:[];})
          .catch(()=>null);
        load('api/shortcuts/bookmarks').then(sites=>{
          if(controller.signal.aborted)return;
          if(!sites){setState({loading:false,error:true,items:[]});return;}
          setState({loading:false,error:false,items:sites});
        });
        return()=>controller.abort();
      },[version]);
      return {...state,reload:()=>setVersion(value=>value+1)};
    }
    function BookmarkIcon({item}){
      const [failed,setFailed]=React.useState(false);
      return item.iconDataUrl&&!failed?h('img',{src:item.iconDataUrl,alt:'',onError:()=>setFailed(true)}):h('span',{'aria-hidden':true},item.title?.slice(0,1)||'↗');
    }
    function Page({t,renderSlot,open,chat}){
      const links=useLinks();
      const tools={music:['音乐','搜索、下载喜欢的音乐','#e0884a'],'xiaoai-music':['小爱音乐','播放曲库，管理播放列表','#2f9a86'],'xiaoai-control':['小爱控制','播报、指令与快捷控制','#5b8fae'],'outing-checklist':['出门清单','出发前，把重要的带齐','#27836c'],'network-speed':['连接测速','看看当前连接有多快','#3b9db8'],'beijing-pass':['进京证','证件状态与办理提醒','#7c5cd6'],terminal:['终端','打开原生终端工作区','#7b8496'],'bill-manager':['记账单','把每一笔收支理清楚','#b4895b'],cron:['定时任务','管理 NAS 上的定时任务','#4a7fd6']};
      const renderCard=({id,title,description,icon,onClick})=>{
        const info=tools[id];if(info)[title,description]=info;
        return h('button',{type:'button',className:'pk-home-tool','data-tool':id,style:{'--tool-color':info?.[2]||'#6f5cf0'},onClick,'aria-label':title+'，'+description,title},
          h('span',{className:'pk-home-tool-icon'},icon),
          h('div',{className:'pk-home-tool-text'},h('span',{className:'pk-home-tool-heading'},title),h('span',{className:'pk-home-tool-description'},description)));
      };
      const hello=greeting();
      return h('section',{className:'pk-home','aria-label':t('title')},h('style',null,css),
        h('div',{className:'pk-home-scroll'},h('div',{className:'pk-home-inner'},
          h('header',{className:'pk-home-header'},h('div',null,h('h1',null,t('title')),hello&&h('p',null,hello))),
          h('section',{className:'pk-home-section','aria-label':t('tools')},h('div',{className:'pk-home-section-head'},h('h2',null,t('tools'))),h('div',{className:'pk-home-tools'},renderSlot('local.pocket-kit.home.tool',{renderCard}))),
          h('section',{className:'pk-home-section','aria-label':t('links')},h('div',{className:'pk-home-section-head'},h('h2',null,t('links')),h('div',{className:'pk-home-actions'},h('button',{type:'button',className:'pk-home-button',onClick:links.reload,disabled:links.loading},t('refresh')),h('button',{type:'button',className:'pk-home-button',onClick:()=>open('shortcuts')},t('details')))),
            links.loading?h('div',{className:'pk-home-status',role:'status'},t('loading')):links.error?h('div',{className:'pk-home-status',role:'alert'},h('p',null,t('error')),h('button',{type:'button',className:'pk-home-button',onClick:links.reload},t('retry'))):!links.items.length?h('div',{className:'pk-home-status'},t('empty')):h('div',{className:'pk-home-links'},links.items.map(item=>{const href=item.url;return h('a',{key:item.id,className:'pk-home-link',href,target:'_blank',rel:'noopener noreferrer',title:item.title+' · '+t('newTab')},h('span',{className:'pk-home-link-icon'},h(BookmarkIcon,{item})),h('span',{className:'pk-home-link-text'},h('strong',null,item.title),item.description&&h('small',null,item.description)))}))
          )
        )));
    }
    return {apply(ctx){
      ctx.effect(()=>ctx.locale.register(NS,{zh:dictionaries.zh}));
      ctx.effect(()=>kitTrackLastPanel(ctx));
      ctx.slots.register({name:'main',key:PANEL,locale:NS}, props=>h(Page,{...props,open:id=>ctx.layout.selectPanel(id)}));
    }};
}
