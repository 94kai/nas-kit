window.__ModuleLoader__.load({
  id: '@local/pocket-kit-home',
  factory(require) {
    const React = require('react');
    const h = React.createElement;
    /* KIT_CHROME */
    const PANEL = 'pocket-kit.home';
    const NS = 'pocket-kit-home';
    /* HOME_STARTUP */
    const dictionaries = {
      zh: {title:'工具箱',subtitle:'常用工具，一触即达。',tools:'工具',links:'常用网站',details:'管理链接',chat:'返回会话',loading:'正在加载快捷链接…',error:'快捷链接暂时无法加载。工具入口仍可使用。',retry:'重新加载',empty:'还没有配置快捷链接。',newTab:'在新标签页打开',refresh:'刷新链接',open:'打开',
        edit:'编辑',tabsTitle:'编辑 Tab 栏',tabsSection:'Tab 栏',tabsAvailable:'可添加到 Tab 栏',tabsEmpty:'Tab 栏中间还没有放工具，从下面添加。',tabsAllPinned:'所有工具都已在 Tab 栏。',tabsNote:'首页固定在第一位，中间最多放 3 个工具；其余工具留在首页。返回会话用右下角的聊天按钮。调整会立即生效，只保存在本浏览器。',done:'完成',remove:'移出 Tab 栏',moveLeft:'左移',moveRight:'右移',add:'加入 Tab 栏'},
      en: {title:'工具箱',subtitle:'Your tools and everyday links, in one place.',tools:'Tools',links:'Quick links',details:'Manage links',chat:'Back to chat',loading:'Loading quick links…',error:'Quick links are unavailable. Your tools are still accessible.',retry:'Retry',empty:'No quick links configured yet.',newTab:'Opens in a new tab',refresh:'Refresh links',open:'Open',
        edit:'Edit',tabsTitle:'Edit tab bar',tabsSection:'Tab bar',tabsAvailable:'Available tools',tabsEmpty:'No tools pinned yet. Add one below.',tabsAllPinned:'Every tool is already in the tab bar.',tabsNote:'Home stays first and up to 3 tools follow it. The rest stay on this page. Use the round chat button for the conversation. Saved in this browser only.',done:'Done',remove:'Remove from tab bar',moveLeft:'Move left',moveRight:'Move right',add:'Add to tab bar'}
    };
    const css = `
.pk-home{height:100%;min-width:0;box-sizing:border-box;display:flex;flex-direction:column;color:var(--dsw-alias-label-primary);background:var(--dsw-alias-bg-base);font:14px/1.5 system-ui,sans-serif}
.pk-home *{box-sizing:border-box}.pk-home-scroll{flex:1;min-height:0;overflow:auto;padding:0 20px}.pk-home-inner{max-width:1000px;margin:auto;padding:6px 0 24px}.pk-home-header{display:flex;align-items:flex-end;justify-content:space-between;gap:12px;margin:0 0 18px}.pk-home-header h1{font-size:28px;font-weight:750;letter-spacing:-.7px;line-height:1.15;margin:0}.pk-home-header p{margin:6px 0 0;font-size:13px;color:var(--dsw-alias-label-tertiary)}.pk-home .pk-home-edit{display:inline-flex;align-items:center;gap:6px;min-height:44px;padding:0 10px;border:0;border-radius:10px;background:transparent;color:#6f5cf0;font-family:inherit;font-size:14px;font-weight:600;line-height:1;cursor:pointer;flex:none}.pk-home .pk-home-edit:hover{background:color-mix(in srgb,#6f5cf0 8%,transparent)}
.pk-home-section{margin:0 0 22px}.pk-home-section-head{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:10px;padding:0 2px}.pk-home-section-head h2{font-size:15px;font-weight:650;margin:0}.pk-home-section-head .pk-home-meta{font-size:12px;color:var(--dsw-alias-label-tertiary)}.pk-home-actions{display:flex;gap:4px;flex-wrap:wrap}.pk-home .pk-home-button{min-height:44px;min-width:44px;padding:8px 12px;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 9%,transparent);border-radius:11px;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-secondary);font-family:inherit;font-size:13px;font-weight:500;line-height:1.2;cursor:pointer}.pk-home-actions .pk-home-button{border-color:transparent;background:transparent}.pk-home .pk-home-button:disabled{opacity:.5;cursor:default}
.pk-home-tools{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:4px 6px}.pk-home .pk-home-tool{--tool-color:#6f5cf0;min-width:0;display:flex;flex-direction:column;align-items:center;gap:6px;padding:10px 2px 8px;border:0;border-radius:14px;background:transparent;color:inherit;font:inherit;cursor:pointer;text-align:center}.pk-home-tool-icon{display:grid;place-items:center;flex:none;width:48px;height:48px;border-radius:15px;background:color-mix(in srgb,var(--tool-color) 13%,var(--dsw-alias-bg-base));color:var(--tool-color);box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--tool-color) 10%,transparent)}.pk-home-tool-icon svg{width:24px;height:24px}.pk-home-tool-text{min-width:0}.pk-home-tool-heading{display:block;font-size:12px;font-weight:500;line-height:1.3;color:var(--dsw-alias-label-primary);overflow-wrap:anywhere}.pk-home-tool-description{display:none}
@media(min-width:721px){.pk-home-scroll{padding:0 32px}.pk-home-inner{padding-top:18px}.pk-home-header h1{font-size:30px}.pk-home-tools{gap:12px}.pk-home .pk-home-tool{flex-direction:row;align-items:center;justify-content:flex-start;text-align:left;gap:14px;min-height:88px;padding:16px 18px;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 7%,transparent);border-radius:16px;background:var(--dsw-alias-bg-base)}.pk-home-tool-description{display:block;font-size:12px;line-height:1.5;color:var(--dsw-alias-label-secondary);margin-top:3px}.pk-home-tool-heading{font-size:15px;font-weight:650}.pk-home-links{grid-template-columns:repeat(3,minmax(0,1fr));gap:10px}}
.pk-home-links{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}.pk-home .pk-home-link{min-width:0;display:flex;align-items:center;gap:10px;min-height:54px;padding:10px 12px;border:1px solid color-mix(in srgb,var(--dsw-alias-label-primary) 7%,transparent);border-radius:14px;text-decoration:none;color:inherit;background:var(--dsw-alias-bg-base)}.pk-home-link-icon{flex:none;width:30px;height:30px;display:grid;place-items:center;border-radius:9px;background:color-mix(in srgb,var(--dsw-alias-label-primary) 4%,var(--dsw-alias-bg-base));color:#6f5cf0;font-size:13px;font-weight:700}.pk-home-link-icon img{width:22px;height:22px;object-fit:contain}.pk-home-link-text{flex:1;min-width:0;overflow-wrap:anywhere}.pk-home-link-text strong{display:block;font-size:13px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.pk-home-link-text small{display:block;color:var(--dsw-alias-label-tertiary);font-size:11px;margin-top:1px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.pk-home-status{padding:18px;border:1px dashed color-mix(in srgb,var(--dsw-alias-label-primary) 15%,transparent);border-radius:14px;color:var(--dsw-alias-label-secondary)}.pk-home-status p{margin:0 0 10px}.pk-home :is(button,a):focus-visible,.pk-home-launcher:focus-visible{outline:2px solid #6f5cf0;outline-offset:3px}
.pk-home-footer{width:100%;min-width:0;color:var(--dsw-alias-label-primary)}.pk-home-launcher{display:flex;align-items:center;gap:8px;width:100%;min-width:44px;min-height:44px;padding:8px calc(var(--dsw-sidebar-row-padding,12px) - var(--dsw-sidebar-paint-inset,3px));border:0;border-inline:var(--dsw-sidebar-paint-inset,3px) solid transparent;border-radius:var(--dsw-radius-md);background:transparent;background-clip:padding-box;color:inherit;text-align:left;font:inherit;cursor:pointer}.pk-home-footer[data-wide=false] .pk-home-launcher{width:44px;padding:0;justify-content:center;border:0}.pk-home-launcher[aria-current=page]{background-color:var(--dsw-alias-interactive-bg-hover)}
@media(max-width:360px){.pk-home-scroll{padding:0 14px}.pk-home-header h1{font-size:25px}}
@media(hover:hover){.pk-home .pk-home-tool:hover{background:color-mix(in srgb,var(--tool-color) 7%,var(--dsw-alias-bg-base))}.pk-home .pk-home-link:hover,.pk-home .pk-home-button:hover{background:color-mix(in srgb,#6f5cf0 4%,var(--dsw-alias-bg-base))}.pk-home-launcher:hover{background-color:var(--dsw-alias-interactive-bg-hover)}}
@media(prefers-reduced-motion:no-preference){.pk-home-tool,.pk-home-link{transition:background-color .15s,border-color .15s,box-shadow .15s}}
.kit-sheet{position:fixed;left:0;right:0;bottom:0;width:100%;max-width:560px;margin:0 auto;max-height:85dvh;padding:8px 20px max(20px,env(safe-area-inset-bottom));border:0;border-radius:22px 22px 0 0;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);overflow:auto;overscroll-behavior:contain;box-shadow:0 -12px 40px rgb(0 0 0 / .18)}.kit-sheet::backdrop{background:rgb(0 0 0 / .38)}.kit-sheet-handle{width:36px;height:5px;border-radius:3px;background:var(--dsw-alias-border-l2);margin:0 auto 14px}.kit-sheet-head{display:flex;align-items:center;justify-content:space-between;margin-bottom:12px}.kit-sheet-head h2{font-size:17px;font-weight:700;margin:0;letter-spacing:-.2px}.kit-sheet h3{font-size:12px;font-weight:650;color:var(--dsw-alias-label-tertiary);margin:14px 2px 8px;letter-spacing:.3px}.kit-sheet-row{display:flex;align-items:center;gap:10px;min-height:56px;padding:0 6px}.kit-sheet-row+.kit-sheet-row{border-top:1px solid var(--dsw-alias-border-l1)}.kit-sheet-text{flex:1;min-width:0}.kit-sheet-row b{display:block;font-size:14px;font-weight:600}.kit-sheet-row small{display:block;font-size:11.5px;color:var(--dsw-alias-label-tertiary);margin-top:1px}.kit-sheet .kit-sheet-btn{width:36px;height:36px;min-width:36px;padding:0;border:0;border-radius:10px;background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-primary);display:grid;place-items:center;cursor:pointer;font-family:inherit;font-size:18px;line-height:1}.kit-sheet .kit-sheet-btn:disabled{opacity:.35;cursor:default}.kit-sheet .kit-sheet-btn.add{width:40px;height:40px;min-width:40px;border-radius:12px;background:#6f5cf0;color:#fff;font-size:22px}.kit-sheet .kit-sheet-btn svg{width:18px;height:18px}.kit-sheet-note{font-size:11.5px;line-height:1.5;color:var(--dsw-alias-label-tertiary);margin:12px 2px 0}.kit-empty{font-size:13px;color:var(--dsw-alias-label-tertiary);padding:12px 8px;margin:0}.kit-sheet :is(button):focus-visible{outline:2px solid #6f5cf0;outline-offset:2px}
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
        Promise.all([load('api/shortcuts/bookmarks'),load('api/shortcuts/local-pages')]).then(([sites,pages])=>{
          if(controller.signal.aborted)return;
          if(!sites&&!pages){setState({loading:false,error:true,items:[]});return;}
          setState({loading:false,error:false,items:[...(sites||[]),...(pages||[])]});
        });
        return()=>controller.abort();
      },[version]);
      return {...state,reload:()=>setVersion(value=>value+1)};
    }
    function BookmarkIcon({item}){
      const [failed,setFailed]=React.useState(false);
      return item.iconDataUrl&&!failed?h('img',{src:item.iconDataUrl,alt:'',onError:()=>setFailed(true)}):h('span',{'aria-hidden':true},item.title?.slice(0,1)||'↗');
    }
    // Bottom sheet: reorder (‹ ›), remove (×) and add (+) pinned tools. The
    // draft is only saved on 完成; closing keeps the current tab bar.
    function TabEditor({t,onClose}){
      const ref=React.useRef(null);
      const [draft,setDraft]=React.useState(kitTabs);
      React.useEffect(()=>{const dialog=ref.current,previous=document.activeElement;dialog.showModal();return()=>{dialog.close();previous?.focus?.();};},[]);
      const tools=kitTools(),full=draft.length>=KIT_TAB_LIMIT;
      const move=(index,step)=>{const target=index+step;if(target<0||target>=draft.length)return;const next=draft.slice();[next[index],next[target]]=[next[target],next[index]];setDraft(next);};
      const pinned=draft.map(id=>kitTool(id)).filter(Boolean);
      const rest=tools.filter(meta=>!draft.includes(meta.panel));
      const row=(meta,buttons)=>h('div',{key:meta.panel,className:'kit-sheet-row'},
        h('span',{className:'pk-home-tool-icon',style:{'--tool-color':meta.accent||'#6f5cf0'}},h(meta.icon)),
        h('div',{className:'kit-sheet-text'},h('b',null,meta.title),meta.description&&h('small',null,meta.description)),buttons);
      return h('dialog',{ref,className:'kit-sheet','aria-label':t('tabsTitle'),
        onCancel:event=>{event.preventDefault();onClose();},
        onClick:event=>{const box=ref.current.getBoundingClientRect();if(event.clientX<box.left||event.clientX>box.right||event.clientY<box.top)onClose();}},
        h('div',{className:'kit-sheet-handle'}),
        h('div',{className:'kit-sheet-head'},h('h2',null,t('tabsTitle')),h('button',{type:'button',className:'pk-home-button',onClick:()=>{kitSaveTabs(draft);onClose();}},t('done'))),
        h('h3',null,`${t('tabsSection')} · ${draft.length} / ${KIT_TAB_LIMIT}`),
        pinned.length?h('div',null,pinned.map((meta,index)=>row(meta,h(React.Fragment,null,
          h('button',{type:'button',className:'kit-sheet-btn',disabled:index===0,onClick:()=>move(index,-1),'aria-label':t('moveLeft'),title:t('moveLeft')},'‹'),
          h('button',{type:'button',className:'kit-sheet-btn',disabled:index===draft.length-1,onClick:()=>move(index,1),'aria-label':t('moveRight'),title:t('moveRight')},'›'),
          h('button',{type:'button',className:'kit-sheet-btn',onClick:()=>setDraft(draft.filter(id=>id!==meta.panel)),'aria-label':t('remove'),title:t('remove')},'×'))))):h('p',{className:'kit-empty'},t('tabsEmpty')),
        h('h3',null,t('tabsAvailable')),
        rest.length?h('div',null,rest.map(meta=>row(meta,h('button',{type:'button',className:'kit-sheet-btn add',disabled:full,onClick:()=>setDraft([...draft,meta.panel]),'aria-label':t('add'),title:t('add')},'+')))):h('p',{className:'kit-empty'},t('tabsAllPinned')),
        h('p',{className:'kit-sheet-note'},t('tabsNote')));
    }
    function Page({t,renderSlot,open,chat}){
      const links=useLinks(),tabs=kitUseTabs();
      const [editing,setEditing]=React.useState(false);
      // Pinned tools live in the tab bar; the home grid only shows the rest.
      const pinnedCards=new Set(tabs.map(id=>kitTool(id)?.card).filter(Boolean));
      const tools={music:['音乐','搜索、下载喜欢的音乐','#e0884a'],'xiaoai-music':['小爱音乐','播放曲库，管理播放列表','#2f9a86'],'xiaoai-control':['小爱控制','播报、指令与快捷控制','#5b8fae'],'outing-checklist':['出门清单','出发前，把重要的带齐','#27836c'],'network-speed':['连接测速','看看当前连接有多快','#3b9db8'],'beijing-pass':['进京证','证件状态与办理提醒','#7c5cd6'],health:['健康','记录家人的健康点滴','#d56b78'],terminal:['终端','打开原生终端工作区','#7b8496'],'bill-manager':['记账单','把每一笔收支理清楚','#b4895b'],cron:['定时任务','管理 NAS 上的定时任务','#4a7fd6']};
      const renderCard=({id,title,description,icon,onClick})=>{
        if(pinnedCards.has(id))return null;
        const info=tools[id];if(info)[title,description]=info;
        return h('button',{type:'button',className:'pk-home-tool','data-tool':id,style:{'--tool-color':info?.[2]||'#6f5cf0'},onClick,'aria-label':title+'，'+description,title},
          h('span',{className:'pk-home-tool-icon'},icon),
          h('div',{className:'pk-home-tool-text'},h('span',{className:'pk-home-tool-heading'},title),h('span',{className:'pk-home-tool-description'},description)));
      };
      const hello=greeting();
      return h('section',{className:'pk-home','aria-label':t('title')},h('style',null,css),
        h('div',{className:'pk-home-scroll'},h('div',{className:'pk-home-inner'},
          h('header',{className:'pk-home-header'},h('div',null,h('h1',null,t('title')),hello&&h('p',null,hello)),h('button',{type:'button',className:'pk-home-edit',onClick:()=>setEditing(true)},h(KitPencilIcon),t('edit'))),
          h('section',{className:'pk-home-section','aria-label':t('tools')},h('div',{className:'pk-home-section-head'},h('h2',null,t('tools'))),h('div',{className:'pk-home-tools'},renderSlot('local.pocket-kit.home.tool',{renderCard}))),
          h('section',{className:'pk-home-section','aria-label':t('links')},h('div',{className:'pk-home-section-head'},h('h2',null,t('links')),h('div',{className:'pk-home-actions'},h('button',{type:'button',className:'pk-home-button',onClick:links.reload,disabled:links.loading},t('refresh')),h('button',{type:'button',className:'pk-home-button',onClick:()=>open('shortcuts')},t('details')))),
            links.loading?h('div',{className:'pk-home-status',role:'status'},t('loading')):links.error?h('div',{className:'pk-home-status',role:'alert'},h('p',null,t('error')),h('button',{type:'button',className:'pk-home-button',onClick:links.reload},t('retry'))):!links.items.length?h('div',{className:'pk-home-status'},t('empty')):h('div',{className:'pk-home-links'},links.items.map(item=>{const local=item.kind==='local';const href=local?new URL(item.url,document.baseURI).href:item.url;return h('a',{key:item.id,className:'pk-home-link',href,target:'_blank',rel:'noopener noreferrer',title:item.title+' · '+(local?item.path:t('newTab'))},h('span',{className:'pk-home-link-icon'},h(BookmarkIcon,{item})),h('span',{className:'pk-home-link-text'},h('strong',null,item.title),(local||item.description)&&h('small',null,local?'本地页面':item.description)))}))
          )
        )),
        h(KitTabBar,{active:PANEL,open,chat}),
        editing?h(TabEditor,{key:'tabs',t,onClose:()=>setEditing(false)}):null);
    }
    const headerCss = `.pk-home-header-launcher{display:inline-flex;align-items:center;justify-content:center;flex:none;width:28px;height:28px;margin:0;padding:0;border:0;border-radius:var(--dsw-radius-md,8px);background:transparent;color:var(--dsw-alias-label-secondary);cursor:pointer}.pk-home-header-launcher:hover{background:var(--dsw-alias-interactive-bg-hover)}.pk-home-header-launcher:focus-visible{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:-2px}.pk-home-global-launcher{position:fixed;z-index:21;top:calc(var(--dsh-frame-chrome-top,0px) + 11px);right:84px;box-sizing:border-box;width:36px;padding-left:8px}`;
    function HeaderLauncher({open,global=false}){
      return h(React.Fragment,null,h('style',null,headerCss),h('button',{type:'button',className:'pk-home-header-launcher'+(global?' pk-home-global-launcher':''),title:'打开工具箱','aria-label':'打开工具箱',onClick:open},h(HomeIcon,{size:15})));
    }
    const noSnapshot = _ => undefined;
    function currentSession(useSessions){
      const sessions=(useSessions||noSnapshot)(state=>state);
      return Object.values(sessions?.byId||{}).find(session=>(session.retainedBy?.mainView||0)>0);
    }
    // 空白会话的标题栏不渲染 utilities（工具箱/旁边记所在区域），只剩右侧栏按钮；
    // 为了让入口和它一样可见，空白会话改用 shell.overlay 固定副本，面板打开时两者都不出。
    function GlobalLauncher({open,usePanelInfo,useSessions}){
      const activePanelId=(usePanelInfo||noSnapshot)(info=>info.activePanelId);
      const session=currentSession(useSessions);
      if(activePanelId!==null||session?.blank!==true)return null;
      return h(HeaderLauncher,{open,global:true});
    }
    return {inject:['slots','layout','locale'],apply(ctx){
      ctx.effect(()=>ctx.locale.register(NS,{zh:dictionaries.zh,en:dictionaries.zh}));
      ctx.effect(()=>kitTrackLastPanel(ctx));
      ctx.effect(()=>trackHomeOpen(ctx,PANEL));
      ctx.effect(()=>mountImmersiveChrome(ctx));
      ctx.slots.inject('main',()=>{
        const dispose=ctx.slots.register({name:'main',key:PANEL,locale:NS,children:{'local.pocket-kit.home.tool':{kind:'list',scope:'root'}}},props=>h(Page,{...props,open:id=>ctx.layout.selectPanel(id),chat:()=>ctx.layout.selectPanel(null)}));
        const stopStartup=mountHomeStartup(ctx,PANEL);
        return()=>{stopStartup?.();dispose();};
      });
      ctx.slots.inject('conversation.session.header.utilities',()=>ctx.slots.register({name:'conversation.session.header.utilities',id:'pocket-kit-home',order:10},()=>h(HeaderLauncher,{open:()=>kitOpenLast(ctx)})));
      ctx.slots.inject('shell.overlay',()=>ctx.slots.register({name:'shell.overlay',id:'pocket-kit-home.global',order:10},props=>h(GlobalLauncher,{...props,open:()=>kitOpenLast(ctx)})));
      ctx.effect(()=>()=>{if(ctx.layout.panelInfo.getSnapshot().activePanelId===PANEL)ctx.layout.selectPanel(null);});
    }};
  }
});
