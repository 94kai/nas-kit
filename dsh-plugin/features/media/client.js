window.__ModuleLoader__.load({
  id: '@local/pocket-kit-media',
  factory(require) {
    const React = require('react');
    const h = React.createElement;
    /* KIT_CHROME */
    /* MUSIC_VIEW */
    /* XIAOAI_VIEW */
    const css = `
.pk-media{height:100%;min-width:0;box-sizing:border-box;display:flex;flex-direction:column;color:var(--dsw-alias-label-primary);background:var(--dsw-alias-bg-base);font:14px/1.5 system-ui,sans-serif}
.pk-media *{box-sizing:border-box}.pk-media-scroll{flex:1;min-height:0;overflow:auto;padding:16px}.pk-media-inner{max-width:1000px;margin:auto;padding-bottom:max(24px,env(safe-area-inset-bottom))}.pk-media button,.pk-media input,.pk-media select,.pk-media textarea{font:inherit;color:inherit;min-height:44px;border:1px solid var(--dsw-alias-border-l2);border-radius:8px;padding:9px 12px;background:var(--dsw-alias-bg-layer-1);max-width:100%}.pk-media button{cursor:pointer;min-width:44px}.pk-media button:disabled{opacity:.5;cursor:not-allowed}.pk-media :is(button,input,select,textarea):focus-visible{outline:2px solid var(--dsw-alias-brand-primary);outline-offset:2px}.pk-media input,.pk-media textarea,.pk-media select{font-size:16px;min-width:0}.pk-media input[type=checkbox]{width:22px;height:22px;min-height:22px;flex:none}.pk-media label{display:flex;flex-direction:column;gap:5px;min-width:0}.pk-media label.pk-check{flex-direction:row;align-items:center;min-height:44px}.pk-media textarea{width:100%;min-height:100px;resize:vertical}.pk-media h1{font-size:20px;margin:0}.pk-media h2{font-size:17px;margin:0 0 10px}.pk-media h3{font-size:15px;margin:0}.pk-media p{margin:8px 0}.pk-toolbar,.pk-actions,.pk-tabs{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.pk-toolbar{justify-content:space-between;margin-bottom:12px}.pk-tabs{margin:10px 0 16px}.pk-tabs button[aria-current=page],.pk-tabs button[aria-pressed=true],.pk-primary{background:var(--dsw-alias-brand-primary)!important;color:var(--dsw-alias-bg-base,#fff)!important}.pk-panel{padding:14px;border:1px solid var(--dsw-alias-border-l2);border-radius:12px;margin:12px 0;min-width:0}.pk-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}.pk-row{display:flex;gap:10px;align-items:center;padding:12px 0;min-width:0}.pk-row+.pk-row{border-top:1px solid var(--dsw-alias-border-l2)}.pk-grow{flex:1;min-width:0}.pk-wrap{overflow-wrap:anywhere}.pk-muted{font-size:13px;color:var(--dsw-alias-label-secondary)}.pk-error{border:1px solid var(--dsw-alias-state-error-primary);padding:10px;border-radius:8px;overflow-wrap:anywhere}.pk-note{padding:8px 0;overflow-wrap:anywhere}.pk-media summary{cursor:pointer;min-height:44px;display:flex;align-items:center;font-weight:600}.pk-media audio{width:100%;max-width:100%}.pk-media .pk-row .pk-actions>.pk-download-local{display:inline-flex;align-items:center;justify-content:center;min-height:44px;min-width:44px;padding:9px 12px;border:1px solid var(--dsw-alias-border-l2);border-radius:8px;background:var(--dsw-alias-bg-layer-1);color:inherit;font:inherit;font-size:12px;text-decoration:none;white-space:nowrap}.pk-media .pk-row .pk-actions>button,.pk-media .pk-row .pk-actions>.pk-download-local{white-space:nowrap}.pk-media .pk-field{width:100%}.pk-media .pk-form{display:grid;gap:12px}.pk-media .pk-check input{margin:0}.pk-media img.pk-qr{max-width:min(100%,280px);height:auto;display:block}.pk-media code{overflow-wrap:anywhere;white-space:pre-wrap}.pk-danger{color:var(--dsw-alias-state-error-primary)!important}.pk-log{white-space:pre-wrap;overflow-wrap:anywhere;max-height:240px;overflow:auto}.pk-media button:hover{filter:brightness(.97)}.pk-media .pk-modal{position:fixed;inset:0;z-index:1000;display:flex;align-items:center;justify-content:center;padding:max(16px,env(safe-area-inset-top)) 16px max(16px,env(safe-area-inset-bottom));background:color-mix(in srgb,#000 45%,transparent);overscroll-behavior:contain}.pk-media .pk-modal-card{width:min(680px,100%);max-height:calc(100dvh - 32px);display:flex;flex-direction:column;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);border:1px solid var(--dsw-alias-border-l2);border-radius:18px;box-shadow:0 24px 80px #00000040;overflow:hidden;min-width:0}.pk-media .pk-modal-head{flex:none;display:flex;align-items:flex-start;justify-content:space-between;gap:12px;padding:18px 20px;border-bottom:1px solid var(--dsw-alias-border-l2);background:var(--dsw-alias-bg-base)}.pk-media .pk-modal-title{min-width:0}.pk-media .pk-modal-title h2{margin:0 0 4px}.pk-media .pk-modal-title p{margin:0;font-size:12px}.pk-media .pk-modal-close{flex:none;width:44px;height:44px;min-width:44px;min-height:44px;padding:0;border-radius:999px;border-color:transparent;background:transparent;color:var(--dsw-alias-label-secondary);font-size:24px;line-height:1;display:grid;place-items:center}.pk-media .pk-modal-close:hover{background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-primary)}.pk-media .pk-modal-body{min-height:0;overflow:auto;overscroll-behavior:contain;padding:18px 20px 22px}.pk-media .pk-modal-title-row{display:flex;align-items:center;gap:8px;min-width:0}.pk-media .pk-modal-title-row h2{margin:0;min-width:0;overflow-wrap:anywhere}.pk-media .pk-modal-back{flex:none;width:44px;height:44px;min-width:44px;min-height:44px;padding:0;border-radius:999px;border-color:transparent;background:transparent;color:var(--dsw-alias-label-secondary);font-size:20px;line-height:1;display:grid;place-items:center}.pk-media .pk-modal-back:hover{background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-primary)}.pk-media .pk-modal-foot{flex:none;display:flex;justify-content:flex-end;gap:8px;flex-wrap:wrap;padding:12px 20px max(12px,env(safe-area-inset-bottom));border-top:1px solid var(--dsw-alias-border-l2);background:var(--dsw-alias-bg-base)}.pk-media .pk-modal-foot button{min-height:44px}.pk-media .pk-applied{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;padding:10px 12px;margin:0 0 12px;border:1px solid color-mix(in srgb,var(--dsw-alias-brand-primary) 25%,transparent);border-radius:10px;background:color-mix(in srgb,var(--dsw-alias-brand-primary) 7%,var(--dsw-alias-bg-layer-1));font-size:12px}.pk-media .pk-applied button{min-height:44px}.pk-media .pk-candidate-list{display:flex;flex-direction:column;gap:10px}.pk-media .pk-candidate{display:flex;flex-direction:column;gap:10px;padding:14px;border:1px solid var(--dsw-alias-border-l2);border-radius:12px;background:var(--dsw-alias-bg-layer-1);min-width:0}.pk-media .pk-candidate[data-applied=true]{border-color:color-mix(in srgb,var(--dsw-alias-brand-primary) 45%,transparent);background:color-mix(in srgb,var(--dsw-alias-brand-primary) 6%,var(--dsw-alias-bg-layer-1))}.pk-media .pk-candidate-main{min-width:0}.pk-media .pk-candidate-heading{display:flex;align-items:center;gap:8px;flex-wrap:wrap;min-width:0}.pk-media .pk-candidate-heading strong{overflow-wrap:anywhere}.pk-media .pk-candidate-badge{flex:none;padding:2px 7px;border-radius:999px;background:color-mix(in srgb,var(--dsw-alias-brand-primary) 12%,transparent);color:var(--dsw-alias-brand-primary);font-size:11px;font-weight:600}.pk-media .pk-candidate-actions{display:flex;justify-content:flex-end}.pk-media .pk-candidate-actions button{min-height:44px}.pk-media .pk-candidate-use{border-color:color-mix(in srgb,var(--dsw-alias-brand-primary) 34%,transparent);color:var(--dsw-alias-brand-primary);background:var(--dsw-alias-bg-base);padding:8px 14px;font-size:12px;white-space:nowrap}.pk-media .pk-candidate-use:hover{background:color-mix(in srgb,var(--dsw-alias-brand-primary) 7%,var(--dsw-alias-bg-base))}.pk-media .pk-candidate-lyrics{margin:4px 0 0}.pk-media .pk-candidate-lyrics summary{font-size:12px;color:var(--dsw-alias-label-secondary);min-height:44px}.pk-media .pk-candidate-lyrics pre{max-height:160px;overflow:auto;white-space:pre-wrap;overflow-wrap:anywhere;margin:6px 0 0;padding:10px;border-radius:8px;background:var(--dsw-alias-bg-layer-2);font:12px/1.5 ui-monospace,monospace}.pk-media .pk-selection-bar{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;padding:12px 14px;margin:12px 0;border:1px solid color-mix(in srgb,var(--dsw-alias-brand-primary) 24%,transparent);border-radius:12px;background:color-mix(in srgb,var(--dsw-alias-brand-primary) 5%,var(--dsw-alias-bg-layer-1))}.pk-media .pk-selection-info{display:flex;flex-direction:column;gap:2px;min-width:0}.pk-media .pk-selection-bar .pk-actions{flex-wrap:nowrap}.pk-media .pk-breadcrumb{display:flex;align-items:center;gap:8px;flex-wrap:wrap;padding:10px 12px;border-radius:10px;background:var(--dsw-alias-bg-layer-2);min-width:0}.pk-media .pk-breadcrumb strong{overflow-wrap:anywhere}.pk-media .pk-directory-list{display:flex;gap:8px;flex-wrap:wrap}.pk-media .pk-directory-list button{flex:0 1 auto;min-height:44px;padding:8px 12px;font-size:12px}.pk-media .pk-move-root{padding:12px;border:1px solid var(--dsw-alias-border-l2);border-radius:12px;margin:10px 0;background:var(--dsw-alias-bg-layer-1)}.pk-media .pk-move-root .pk-grid{margin-bottom:8px}.pk-media .pk-move-empty{padding:16px;border:1px dashed var(--dsw-alias-border-l2);border-radius:12px;text-align:center}

@media(max-width:640px){.pk-media-scroll{padding:12px}.pk-grid{grid-template-columns:1fr}.pk-row{flex-wrap:wrap}.pk-media .pk-row>.pk-actions{width:100%}.pk-media .pk-row .pk-actions>button,.pk-media .pk-row .pk-actions>.pk-download-local{flex:1;min-width:0;padding:9px 4px;font-size:12px;white-space:nowrap}.pk-panel{padding:12px}.pk-tabs button{flex:1}.pk-toolbar{align-items:flex-start}.pk-actions input.pk-grow{flex-basis:100%}.pk-media .pk-form>button{width:100%}.pk-media .pk-modal{padding:12px}.pk-media .pk-modal-card{max-height:calc(100dvh - 24px);border-radius:16px}.pk-media .pk-modal-head{padding:14px 14px 12px}.pk-media .pk-modal-body{padding:14px 14px 18px}.pk-media .pk-modal-foot{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));padding:10px 14px max(10px,env(safe-area-inset-bottom))}.pk-media .pk-modal-foot button{width:100%}.pk-media .pk-modal-foot .pk-primary{grid-column:1/-1}.pk-media .pk-candidate{padding:12px}.pk-media .pk-candidate-actions button{width:auto;min-width:96px}.pk-media .pk-selection-bar{align-items:stretch;flex-direction:column}.pk-media .pk-selection-bar .pk-actions{width:100%;flex-wrap:wrap}.pk-media .pk-selection-bar .pk-actions>*{flex:1}.pk-media .pk-directory-list button{flex:1 1 auto}}
.pk-media .pk-fnos-auth-link{display:inline-flex;align-items:center;min-height:44px;min-width:44px;padding:8px;color:var(--dsw-alias-brand-primary)}
.pk-media .pk-block{width:100%}
.pk-media .pk-volume{display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.pk-media .pk-volume label{flex:1;min-width:170px}
.pk-media .pk-volume input[type=range]{width:100%;height:44px;min-height:44px;padding:0;border:0;background:transparent;accent-color:var(--dsw-alias-brand-primary)}
.pk-media .pk-toolbar-title{min-width:0}
.pk-media .pk-toolbar-title p{margin:3px 0 0;font-size:12px;line-height:1.4;color:var(--dsw-alias-label-secondary)}
.pk-media .pk-xiaoai-service>.pk-actions{margin-top:8px}.pk-media .pk-xiaoai-service-body{margin-top:12px;padding-top:8px;border-top:1px solid var(--dsw-alias-border-l2)}.pk-media .pk-xiaoai-auto>.pk-form,.pk-media .pk-xiaoai-auto>label{margin-top:12px}.pk-media .pk-xiaoai-auto h3{margin-bottom:12px}.pk-media .pk-xiaoai-auto .pk-panel{scroll-margin-top:70px}.pk-media .pk-xiaoai-status:not(.is-active){display:none}
.pk-media .pk-xiaoai-status.is-active{position:sticky;top:0;z-index:6;background:var(--dsw-alias-bg-base);border-bottom:1px solid var(--dsw-alias-border-l2);padding:2px 0 6px;margin-bottom:4px}
.pk-media .pk-xiaoai-status-bar{display:flex;align-items:flex-start;gap:8px}
.pk-media .pk-xiaoai-status-body{flex:1;min-width:0}
.pk-media .pk-xiaoai-dismiss{flex:none;width:44px;height:44px;min-width:44px;padding:0;border-radius:999px;border-color:transparent;background:transparent;color:var(--dsw-alias-label-secondary);font-size:20px;line-height:1;display:grid;place-items:center}
.pk-media .pk-xiaoai-status.is-active .pk-note{padding:6px 0}
.pk-media .pk-now{display:flex;align-items:center;gap:12px;padding:12px;border-radius:12px;background:color-mix(in srgb,var(--dsw-alias-brand-primary) 8%,var(--dsw-alias-bg-base));border:1px solid color-mix(in srgb,var(--dsw-alias-brand-primary) 20%,transparent)}
.pk-media .pk-now-art{flex:none;width:52px;height:52px;border-radius:12px;display:grid;place-items:center;font-size:22px;background:color-mix(in srgb,var(--dsw-alias-brand-primary) 14%,transparent);color:var(--dsw-alias-brand-primary)}
.pk-media .pk-now-text{min-width:0;flex:1;display:flex;flex-direction:column;gap:3px}
.pk-media .pk-now-title{min-width:0}
.pk-media .pk-now-title-text{font-size:16px;font-weight:650;line-height:1.35}
.pk-media .pk-now-sub{font-size:12px;color:var(--dsw-alias-label-secondary);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.pk-media .pk-track-list{display:flex;flex-direction:column;margin-top:4px}
.pk-media .pk-track{display:flex;align-items:center;gap:8px;min-height:52px;padding:2px 0;border-top:1px solid var(--dsw-alias-border-l2);min-width:0}
.pk-media .pk-track:first-child{border-top:0}
.pk-media .pk-track-index{flex:none;width:30px;text-align:center;font-size:12px;font-variant-numeric:tabular-nums;color:var(--dsw-alias-label-secondary)}
.pk-media .pk-track.is-current .pk-track-index{color:var(--dsw-alias-brand-primary);font-size:13px}
.pk-media .pk-track-text{flex:1;min-width:0;display:flex;flex-direction:column;gap:1px}
.pk-media .pk-title-wrap{display:block;min-width:0;overflow:hidden}
.pk-media .pk-title-wrap>span{display:inline-block;max-width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;vertical-align:bottom}
.pk-media .pk-title-wrap.is-marquee>span{max-width:none;text-overflow:clip;animation:pk-marquee 3s linear infinite alternate}
@keyframes pk-marquee{from{transform:translateX(0)}to{transform:translateX(var(--pk-shift,0))}}
@media(prefers-reduced-motion:reduce){.pk-media .pk-title-wrap.is-marquee>span{animation:none;max-width:100%;text-overflow:ellipsis;transform:none}}
.pk-media .pk-track-title{font-size:14px;font-weight:600;line-height:1.35}
.pk-media .pk-track.is-current .pk-track-title{color:var(--dsw-alias-brand-primary)}
.pk-media .pk-track-sub{font-size:12px;line-height:1.35;color:var(--dsw-alias-label-secondary);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.pk-media .pk-track-actions{flex:none;display:flex;align-items:center}
.pk-media .pk-icon-btn{width:40px;height:44px;min-width:40px;min-height:44px;padding:0;border:0;border-radius:999px;background:transparent;color:color-mix(in srgb,var(--dsw-alias-label-primary) 62%,transparent);font-size:15px;line-height:1;display:grid;place-items:center}
.pk-media .pk-icon-btn:hover{background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-primary)}
.pk-media .pk-icon-btn.is-on{color:var(--dsw-alias-brand-primary)}
.pk-media .pk-icon-btn.is-danger:hover{color:var(--dsw-alias-state-error-primary)}
.pk-media .pk-list-head{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin-bottom:8px}
.pk-media .pk-list-head h2{margin:0}
.pk-media .pk-list-head .pk-actions{margin:0}
.pk-media .pk-modes button{font-size:13px;padding:6px 12px}
.pk-media .pk-auto-rules{margin-top:10px}
.pk-media .pk-auto-rule{display:flex;align-items:center;gap:10px;padding:12px;border:1px solid var(--dsw-alias-border-l2);border-radius:10px;background:var(--dsw-alias-bg-layer-1);margin-top:8px;min-width:0}
.pk-media .pk-auto-rule-main{flex:1;min-width:0}
.pk-media .pk-auto-title{display:flex;align-items:center;gap:8px;flex-wrap:wrap;min-width:0}
.pk-media .pk-auto-title strong{overflow-wrap:anywhere}
.pk-media .pk-badge{flex:none;padding:2px 8px;border-radius:999px;background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-secondary);font-size:11px}
.pk-media .pk-badge.is-on{background:color-mix(in srgb,var(--dsw-alias-brand-primary) 14%,transparent);color:var(--dsw-alias-brand-primary)}
.pk-media .pk-auto-actions{flex:none;display:flex;align-items:center;gap:4px;flex-wrap:wrap;justify-content:flex-end}
.pk-media .pk-auto-actions>button{min-height:40px;padding:6px 10px;font-size:13px}
.pk-media .pk-auto-songs{margin-top:8px}
.pk-media .pk-auto-song{display:flex;align-items:center;gap:8px;padding:6px 0;border-top:1px solid var(--dsw-alias-border-l2);min-width:0}
.pk-media .pk-auto-song:first-child{border-top:0}
.pk-media .pk-auto-index{flex:none;width:24px;text-align:center;font-size:12px;color:var(--dsw-alias-label-secondary)}
.pk-media .pk-auto-song-name{flex:1;min-width:0;font-size:14px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.pk-media .pk-auto-song>button{flex:none;min-height:40px;padding:6px 10px;font-size:13px}
.pk-media .pk-auto-form h3{margin:0 0 8px}
@media(max-width:640px){.pk-media .pk-auto-rule{flex-direction:column;align-items:stretch}.pk-media .pk-auto-actions{justify-content:flex-end}}

.pk-media .pk-search{display:flex;gap:8px;align-items:flex-end}
.pk-media .pk-search>label{flex:1 1 0;min-width:0}
.pk-media .pk-search>label>input{width:100%}
.pk-media .pk-search>button{flex:none;width:auto;min-width:76px;min-height:44px;padding:0 16px;margin:0}
.pk-media .pk-search-result-head{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin:10px 0 0}
@media(max-width:640px){.pk-media .pk-track-actions .pk-icon-btn{width:38px;height:44px;min-width:38px;font-size:14px}.pk-media .pk-now-art{width:46px;height:46px;border-radius:10px;font-size:20px}.pk-media .pk-tabs{display:flex;flex-wrap:nowrap;gap:6px;overflow:visible}.pk-media .pk-tabs>*{flex:1 1 0;min-width:0}.pk-media .pk-tabs button{width:auto;min-width:0;font-size:13px;padding:6px 2px;white-space:nowrap}.pk-media .pk-modes{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:6px}.pk-media .pk-modes button{width:100%;font-size:12px;padding:6px 2px;white-space:nowrap;min-height:44px}}
.pk-media .pk-playlist-picker{display:flex;flex-wrap:wrap;gap:8px;margin:12px 0 4px}
.pk-media .pk-playlist-picker button{max-width:100%;min-height:40px;padding:6px 12px;border-radius:999px;font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.pk-media .pk-playlist-picker button[aria-pressed=true]{background:var(--dsw-alias-brand-primary);border-color:transparent;color:var(--dsw-alias-bg-base,#fff)}
.pk-media .pk-playlist-create{margin-top:10px;padding:12px;border:1px dashed var(--dsw-alias-border-l2);border-radius:10px}
.pk-media .pk-xiaoai-playlists .pk-playlist-detail{margin-top:12px;padding-top:12px;border-top:1px solid var(--dsw-alias-border-l2)}
.pk-media .pk-xiaoai-playlists .pk-search{margin:10px 0 0}
.pk-media .pk-xiaoai-playlists h3{margin:14px 0 0}
@media(max-width:640px){.pk-media .pk-library-tabs button{font-size:12px;padding:6px 0}.pk-media .pk-playlist-picker button{min-height:44px}}
.pk-x-devrow{display:flex;align-items:center;gap:6px;margin:0 0 12px;min-width:0}
.pk-x-devices{display:grid;grid-template-columns:repeat(auto-fit,minmax(96px,1fr));gap:4px;flex:1;min-width:0;padding:3px;border-radius:12px;background:var(--dsw-alias-bg-layer-2)}
.pk-media .pk-x-device{display:flex;align-items:center;justify-content:center;gap:7px;min-height:36px;min-width:0;padding:0 8px;border:0;border-radius:10px;background:transparent;font-size:13.5px;font-weight:600;color:var(--dsw-alias-label-secondary);cursor:pointer;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.pk-media .pk-x-device[aria-pressed=true]{background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);box-shadow:0 1px 3px rgb(0 0 0 / .08)}
.pk-x-dot{width:7px;height:7px;border-radius:50%;flex:none;background:var(--dsw-alias-label-tertiary)}
.pk-x-dot.on{background:#3bb273;box-shadow:0 0 0 3px color-mix(in srgb,#3bb273 18%,transparent)}
.pk-x-dot.wait{background:#e0a04a}
.pk-media .pk-x-iconbtn{width:38px;height:38px;min-width:38px;min-height:38px;padding:0;border:0;border-radius:11px;background:var(--dsw-alias-bg-layer-2);color:var(--dsw-alias-label-secondary);display:grid;place-items:center;cursor:pointer;flex:none}
.pk-media .pk-x-iconbtn:hover{color:var(--dsw-alias-label-primary)}
.pk-media .pk-x-iconbtn svg{width:18px;height:18px}
.pk-media .pk-x-now{position:relative;overflow:hidden;margin:0 0 12px;padding:14px 16px 12px;border-radius:18px;border:1px solid color-mix(in srgb,#2f9a86 22%,transparent);background:color-mix(in srgb,#2f9a86 9%,var(--dsw-alias-bg-base))}
.pk-media .pk-x-now::after{content:'';position:absolute;inset:0;background:radial-gradient(110% 70% at 100% 0%,color-mix(in srgb,#2f9a86 12%,transparent),transparent 62%);pointer-events:none}
.pk-media .pk-x-now.mini{padding:10px 12px;border-radius:14px}
.pk-x-now-top{display:flex;align-items:center;gap:12px;position:relative}
.pk-x-art{width:52px;height:52px;border-radius:12px;background:#2f9a86;color:#fff;display:grid;place-items:center;flex:none;font-size:20px;box-shadow:0 6px 14px rgb(47 154 134 / .35)}
.pk-media .pk-x-now.mini .pk-x-art{width:38px;height:38px;border-radius:10px;font-size:15px;box-shadow:none}
.pk-x-now-text{flex:1;min-width:0}
.pk-x-now-title{font-size:16px;font-weight:700;letter-spacing:-.2px;line-height:1.3;overflow-wrap:anywhere}
.pk-x-now-sub{display:block;font-size:12px;color:var(--dsw-alias-label-secondary);margin-top:2px}
.pk-media .pk-x-stop{display:inline-flex;align-items:center;gap:7px;min-height:36px;min-width:0;padding:0 14px 0 11px;border:0;border-radius:11px;background:#2f9a86;color:#fff;font-size:13px;font-weight:650;line-height:1;cursor:pointer;box-shadow:0 6px 14px rgb(47 154 134 / .35);flex:none}
.pk-media .pk-x-stop:hover{filter:brightness(1.06)}
.pk-media .pk-x-stop svg{width:14px;height:14px}
.pk-x-now-foot{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-top:10px;position:relative}
.pk-x-now-status{font-size:11.5px;color:var(--dsw-alias-label-secondary)}
.pk-x-mode{position:relative}
.pk-media .pk-x-mode-btn{display:inline-flex;align-items:center;gap:3px;height:26px;padding:0 8px 0 10px;border:0;border-radius:8px;background:color-mix(in srgb,#2f9a86 14%,var(--dsw-alias-bg-base));color:#2f9a86;font-size:11.5px;font-weight:650;line-height:1;cursor:pointer;white-space:nowrap}
.pk-media .pk-x-mode-btn svg{width:12px;height:12px}
.pk-x-mode-menu{position:absolute;right:0;bottom:calc(100% + 6px);z-index:12;min-width:120px;padding:4px;border-radius:12px;background:var(--dsw-alias-bg-overlay,var(--dsw-alias-bg-base));border:1px solid var(--dsw-alias-border-l2);box-shadow:0 8px 24px rgb(0 0 0 / .16)}
.pk-media .pk-x-mode-menu button{display:flex;width:100%;min-height:40px;justify-content:flex-start;border:0;background:transparent;padding:0 10px;font-size:13px;border-radius:8px}
.pk-media .pk-x-mode-menu button[aria-pressed=true]{color:#2f9a86;font-weight:650;background:color-mix(in srgb,#2f9a86 10%,transparent)}
.pk-x-vol{display:flex;align-items:center;gap:10px;flex:1;min-width:0;margin-top:8px;position:relative}
.pk-x-vol>svg{width:18px;height:18px;flex:none;color:var(--dsw-alias-label-tertiary)}
.pk-media .pk-x-vol input[type=range]{flex:1;min-width:0;height:36px;min-height:36px;padding:0;border:0;background:transparent;accent-color:#2f9a86}
.pk-x-vol-val{width:28px;text-align:right;font-size:12px;font-weight:650;color:#2f9a86;font-variant-numeric:tabular-nums;flex:none}
.pk-media .pk-x-queue{margin-top:4px;position:relative}
.pk-media .pk-x-queue summary{display:flex;align-items:center;min-height:28px;padding:0;list-style:none;cursor:pointer;font-size:11.5px;color:var(--dsw-alias-label-secondary)}
.pk-media .pk-x-queue summary::-webkit-details-marker{display:none}
.pk-media .pk-x-queue summary::before{content:'›';margin-right:6px;transition:transform .15s}
.pk-media .pk-x-queue[open] summary::before{transform:rotate(90deg)}
.pk-x-queue ol{margin:6px 0 0;padding-left:20px;font-size:12.5px;line-height:1.6;max-height:160px;overflow:auto}
.pk-media .pk-x-seg{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:3px;padding:3px;border-radius:12px;margin:0 0 12px;background:var(--dsw-alias-bg-layer-2)}
.pk-media .pk-x-seg button{min-height:34px;min-width:0;padding:0 2px;border:0;border-radius:9px;background:transparent;font-size:12.5px;font-weight:600;color:var(--dsw-alias-label-secondary);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;cursor:pointer}
.pk-media .pk-x-seg button[aria-pressed=true]{background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);box-shadow:0 1px 3px rgb(0 0 0 / .08)}
.pk-x-seg b{font-weight:600;font-size:11px;color:var(--dsw-alias-label-tertiary);margin-left:2px}
.pk-x-seg button[aria-pressed=true] b{color:#2f9a86}
.pk-x-listhead{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin:0 2px 8px}
.pk-media .pk-x-listhead .pk-actions{margin:0}
.pk-media .pk-x-listhead .pk-actions button{min-height:34px;padding:0 10px;font-size:12.5px}
.pk-media .pk-x-tracks{border:1px solid var(--dsw-alias-border-l1);border-radius:16px;overflow:hidden;background:var(--dsw-alias-bg-base)}
.pk-media .pk-x-tracks .pk-track{min-height:52px;padding:0 8px 0 6px;border-top:1px solid var(--dsw-alias-border-l1)}
.pk-media .pk-x-tracks .pk-track:first-child{border-top:0}
.pk-media .pk-x-tracks .pk-track.is-current{background:color-mix(in srgb,#2f9a86 8%,var(--dsw-alias-bg-base))}
.pk-media .pk-x-tracks .pk-track-index{width:28px}
.pk-x-other{display:flex;align-items:center;gap:12px;margin-top:12px;padding:12px 14px;border-radius:16px;border:1px solid var(--dsw-alias-border-l1);background:var(--dsw-alias-bg-base)}
.pk-x-other b{display:block;font-size:13.5px;font-weight:650}
.pk-x-other small{display:block;font-size:11.5px;color:var(--dsw-alias-label-tertiary);margin-top:1px}
.pk-media .pk-x-other .pk-actions{margin:0}
.pk-media .pk-x-other .pk-actions button{min-height:32px;padding:0 12px;font-size:12.5px;border-radius:9px}
.pk-media .pk-x-sheet{position:fixed;left:0;right:0;bottom:0;width:100%;max-width:560px;margin:0 auto;max-height:85dvh;padding:8px 20px max(20px,env(safe-area-inset-bottom));border:0;border-radius:22px 22px 0 0;background:var(--dsw-alias-bg-base);color:var(--dsw-alias-label-primary);overflow:auto;overscroll-behavior:contain;box-shadow:0 -12px 40px rgb(0 0 0 / .18);cursor:default}
.pk-media .pk-x-sheet::backdrop{background:rgb(0 0 0 / .38)}
.pk-x-sheet-handle{width:36px;height:5px;border-radius:3px;background:var(--dsw-alias-border-l2);margin:0 auto 14px}
.pk-x-sheet-head{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:6px}
.pk-x-sheet-head h2{font-size:17px;font-weight:700;margin:0;letter-spacing:-.2px}
.pk-media .pk-x-sheet-head button{min-height:36px;padding:0 10px;border:0;background:transparent;color:#2f9a86;font-weight:650}
.pk-media .pk-x-sheet h3{font-size:12px;font-weight:650;color:var(--dsw-alias-label-tertiary);margin:14px 2px 8px;letter-spacing:.3px}
.pk-media .pk-x-sheet .pk-panel{margin:0;padding:12px 14px;border-radius:14px;background:var(--dsw-alias-bg-layer-1);border:1px solid var(--dsw-alias-border-l1)}
.pk-media .pk-x-sheet .pk-panel+.pk-panel{margin-top:8px}
.pk-media .pk-x-sheet .pk-x-serv{display:flex;align-items:center;gap:8px;flex-wrap:wrap;font-size:13.5px}
.pk-media .pk-x-sheet .pk-x-serv .pk-actions{width:100%;margin:0}
.pk-media .pk-x-sheet .pk-auto-help>summary{display:flex;align-items:center;min-height:40px;font-size:14px;font-weight:600;padding:0 4px;list-style:none;cursor:pointer}
.pk-media .pk-x-sheet .pk-auto-help>summary::-webkit-details-marker{display:none}
.pk-media .pk-x-sheet .pk-auto-help>summary::after{content:'›';margin-left:auto;color:var(--dsw-alias-label-tertiary)}
.pk-media .pk-x-sheet .pk-auto-help[open]>summary::after{transform:rotate(90deg)}
.pk-media .pk-x-sheet .pk-note{padding:6px 2px}
@media(max-width:640px){.pk-x-other{padding:10px 12px}}

`;
    function useApi(feature) {
      const active = React.useRef(true), controllers = React.useRef(new Set());
      React.useEffect(()=>{active.current=true;return()=>{active.current=false;for(const controller of controllers.current)controller.abort();controllers.current.clear();};},[]);
      return React.useCallback(async(path,method='GET',body,module)=>{
        const controller=new AbortController();controllers.current.add(controller);
        try{
          const response=await fetch(new URL(`api/pocket-kit/${feature}`,document.baseURI),{method:'POST',credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{'Content-Type':'application/json','X-Pocket-Kit':'1'},body:JSON.stringify({path,method,body,module})});
          const value=await response.json();if(!response.ok)throw new Error(value.error||`请求失败（${response.status}）`);
          if(!active.current||controller.signal.aborted)throw new DOMException('页面已关闭','AbortError');return value;
        }finally{controllers.current.delete(controller);}
      },[feature]);
    }
    function useAction(){
      const [busy,setBusy]=React.useState(false),[error,setErrorState]=React.useState(''),[notice,setNotice]=React.useState('');
      const lock=React.useRef(null),active=React.useRef(true),noticeTimer=React.useRef(null);
      const stopNoticeTimer=()=>{if(noticeTimer.current){clearTimeout(noticeTimer.current);noticeTimer.current=null;}};
      const clear=()=>{stopNoticeTimer();setNotice('');setErrorState('');};
      const fail=message=>{stopNoticeTimer();setNotice('');setErrorState(message);};
      const notify=message=>{if(!active.current)return;stopNoticeTimer();setNotice(message);noticeTimer.current=setTimeout(()=>{if(active.current)setNotice('');},6000);};
      React.useEffect(()=>{active.current=true;return()=>{active.current=false;lock.current=null;stopNoticeTimer();};},[]);
      async function run(action,message='操作已完成'){
        if(lock.current)return;const token={};lock.current=token;setBusy(true);stopNoticeTimer();setNotice('');setErrorState('');
        try{const result=await action();if(active.current&&lock.current===token)notify(message);return result;}
        catch(error){if(active.current&&lock.current===token&&error.name!=='AbortError')fail(error.message);return undefined;}
        finally{if(lock.current===token){lock.current=null;if(active.current)setBusy(false);}}
      }
      return {busy,error,notice,run,setError:fail,notify,clear};
    }
    function Status({state}){return h(React.Fragment,null,state.error&&h('div',{className:'pk-error',role:'alert'},state.error),h('div',{className:'pk-note',role:'status','aria-live':'polite'},state.busy?'正在处理…':state.notice));}
    const button=(label,onClick,disabled=false,className='')=>h('button',{type:'button',onClick,disabled,className},label);
    const field=(label,value,onChange,options={})=>h('label',null,label,h('input',{value:value??'',onChange:event=>onChange(event.target.value),...options}));
    const select=(label,value,onChange,options)=>h('label',null,label,h('select',{value,onChange:event=>onChange(event.target.value)},options.map(([value,label])=>h('option',{key:value,value},label))));
    const shared={h,useApi,useAction,Status,button,field,select};
    const MusicView=createMusicView(React,shared),XiaoaiMusicView=createXiaoaiView(React,shared,'playback'),XiaoaiControlView=createXiaoaiView(React,shared,'assistant');
    function Icon({size=20,type='music'}){
      if(type==='control')return h('svg',{width:size,height:size,viewBox:'0 0 24 24',fill:'none',stroke:'currentColor',strokeWidth:1.7,strokeLinecap:'round','aria-hidden':true},h('path',{d:'M6 4v5M6 15v5M12 4v3M12 13v7M18 4v7M18 17v3'}),h('circle',{cx:6,cy:12,r:2.2}),h('circle',{cx:12,cy:10,r:2.2}),h('circle',{cx:18,cy:14,r:2.2}));
      return type==='xiaoai'?h('svg',{width:size,height:size,viewBox:'0 0 24 24',fill:'none',stroke:'currentColor',strokeWidth:1.7,'aria-hidden':true},h('rect',{x:6,y:2,width:12,height:20,rx:4}),h('path',{d:'M10 6h4'}),h('circle',{cx:12,cy:14,r:3.5})):h('svg',{width:size,height:size,viewBox:'0 0 24 24',fill:'none',stroke:'currentColor',strokeWidth:1.7,'aria-hidden':true},h('path',{d:'M9 18V5l11-2v13M9 8l11-2'}),h('ellipse',{cx:6,cy:18,rx:3,ry:2}),h('ellipse',{cx:17,cy:16,rx:3,ry:2}));
    }
    // 音乐、小爱音乐和小爱控制各自独立入口，页面内不再互相切换。
    const pages=[
      {panel:'pocket-kit.music',title:'音乐',card:'music',icon:'music',view:MusicView,order:10,accent:'#e0884a',description:'搜索、下载与整理喜欢的音乐'},
      {panel:'pocket-kit.xiaoai',title:'小爱音乐',card:'xiaoai-music',icon:'xiaoai',view:XiaoaiMusicView,order:20,accent:'#2f9a86',description:'播放曲库与飞牛喜欢，管理播放列表'},
      {panel:'pocket-kit.xiaoai-control',title:'小爱控制',card:'xiaoai-control',icon:'control',view:XiaoaiControlView,order:25,accent:'#5b8fae',description:'播报文字、发送小爱指令与快捷控制'}
    ];
    // Root section = app bar + scrolling content + tab bar.
    function Page({page,chat,open}){
      const meta=kitTool(page.panel);
      return h('section',{className:'pk-media','aria-label':page.title},h('style',null,css),
        h(KitAppBar,{panel:page.panel,title:page.title,accent:meta?.accent,icon:meta?.icon,open}),
        h('div',{className:'pk-media-scroll'},h('div',{className:'pk-media-inner'},h(page.view))),
        h(KitTabBar,{active:page.panel,open,chat}));
    }
    return {inject:['slots','layout','locale'],apply(ctx){
      for(const page of pages){
        kitRegisterTool(page.panel,{card:page.card,title:page.title,description:page.description,accent:page.accent,order:page.order,icon:()=>h(Icon,{type:page.icon})});
        ctx.slots.inject('main',()=>ctx.slots.register({name:'main',key:page.panel},()=>h(Page,{page,open:id=>ctx.layout.selectPanel(id),chat:()=>ctx.layout.selectPanel(null)})));
        ctx.slots.inject('local.pocket-kit.home.tool',()=>ctx.slots.register({name:'local.pocket-kit.home.tool',id:page.panel,order:page.order,label:()=>page.title},({renderCard})=>renderCard({id:page.card,title:page.title,description:page.description,icon:h(Icon,{type:page.icon}),onClick:()=>ctx.layout.selectPanel(page.panel)})));
      }
      ctx.effect(()=>()=>{const current=ctx.layout.panelInfo.getSnapshot().activePanelId;if(pages.some(page=>page.panel===current))ctx.layout.selectPanel(null);});
    }};
  }
});
