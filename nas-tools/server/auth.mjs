import { createHmac, timingSafeEqual, createHash } from 'node:crypto';
const hash=x=>createHash('sha256').update(x).digest();
const same=(a,b)=>timingSafeEqual(hash(a||''),hash(b));
const days30=30*86400;
function page(content,status=200){return new Response(`<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>NAS Tools · 登录</title><style>*{box-sizing:border-box}body{margin:0;min-height:100dvh;display:grid;place-items:center;color:#193d3c;background:#edf5f2;font:16px/1.6 system-ui,sans-serif}main{width:min(92vw,380px);padding:32px;border-radius:20px;background:white;box-shadow:0 14px 50px #193d3c15}small{color:#28736b;letter-spacing:.14em}h1{margin:.45em 0;font-size:26px}p{color:#475e5c}input,button{display:block;width:100%;font:inherit;border-radius:10px;padding:10px;margin:8px 0 14px}input{border:1px solid #91aaa5}button{border:0;background:#146d61;color:white;cursor:pointer}a{color:#146d61}</style><main><small>NAS TOOLS</small>${content}</main></html>`,{status,headers:{'content-type':'text/html; charset=utf-8','cache-control':'no-store','referrer-policy':'same-origin','content-security-policy':"default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'"}});}
export function authentication(token,origin){
  const secure=origin.startsWith('https:'),name=secure?'__Host-nas_session':'nas_session';
  const mac=expiry=>createHmac('sha256',token).update('nas-tools/session/v1:'+expiry).digest('hex');
  const cookie=(value,age)=>`${name}=${value}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${age}${secure?'; Secure':''}`;
  function session(req){const value=(req.headers.cookie||'').split(';').map(x=>x.trim()).find(x=>x.startsWith(name+'='))?.slice(name.length+1)||'';const m=/^(\d{10})\.([a-f0-9]{64})$/.exec(value);return !!m && Number(m[1])>Date.now()/1000 && same(m[2],mac(m[1]));}
  return { bearer:req=>same(req.headers.authorization,'Bearer '+token),session,
    async login(req,path){
      const form=`<h1>登录工具箱</h1><p>输入管理 Token，此浏览器将保持登录 30 天。</p><form method="post" action="/login"><label>管理 Token<input name="token" type="password" autocomplete="current-password" required autofocus></label><button>登录</button></form>`;
      if(req.method==='GET'&&path==='/login')return page(session(req)?'<h1>已登录</h1><p><a href="/toolbox/">返回工具箱</a></p><form method="post" action="/logout"><button>退出此浏览器</button></form>':form);
      if(req.method!=='POST')return new Response(null,{status:405});
      if(req.headers.origin!==origin)return new Response(null,{status:403});
      const redirect=(location,value)=>new Response(null,{status:303,headers:{location,'set-cookie':value,'cache-control':'no-store'}});
      if(path==='/logout')return redirect('/login',cookie('',0));
      if(req.headers['content-type']?.split(';')[0]!=='application/x-www-form-urlencoded')return new Response(null,{status:415});
      let size=0,parts=[];for await(const part of req){size+=part.length;if(size>1024)return new Response(null,{status:413});parts.push(part);}
      if(!same(new URLSearchParams(Buffer.concat(parts).toString()).get('token')?.trim(),token))return page(form+'<p role="alert">Token 不正确，请重新输入。</p>',401);
      const until=String(Math.floor(Date.now()/1000)+days30);return redirect('/toolbox/',cookie(until+'.'+mac(until),days30));
    }
  };
}
