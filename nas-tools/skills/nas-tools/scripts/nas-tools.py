#!/usr/bin/env python3
"""NAS Tools client. Python 3, standard library only."""
import argparse
import json
import os
from pathlib import Path
import sys
import uuid
from urllib import error, parse, request

class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None  # Never forward a Bearer credential to a different endpoint.

def main():
    parser = argparse.ArgumentParser(description='发现与调用 NAS 工具')
    sub = parser.add_subparsers(dest='action', required=True)
    sub.add_parser('list', help='列出已开放的工具')
    sub.add_parser('help', help='查看某工具开放的方法与参数').add_argument('name')
    call = sub.add_parser('call', help='调用已开放的操作')
    call.add_argument('name'); call.add_argument('method', choices=['GET','POST','PUT','DELETE']); call.add_argument('path')
    call.add_argument('--module', help='小爱：playback 或 assistant')
    call.add_argument('--body', help='JSON 对象；用 - 从标准输入读取')
    conv = sub.add_parser('convert-bills', help='临时转换本次附件，生成 Excel，不导入网页账单')
    for role in ('wechat','alipay','cmb'): conv.add_argument('--'+role, type=Path)
    conv.add_argument('--no-alipay', action='store_true', help='已确认本期没有支付宝明细')
    conv.add_argument('--only', choices=['wechat','alipay','cmb'], help='只导出指定来源；其他附件仍参与匹配')
    conv.add_argument('--wechat-notes', type=Path, help='已核对的交易单号到备注文本的 JSON 文件')
    conv.add_argument('-o','--output', required=True, type=Path, help='新建 xlsx；不覆盖已有文件')
    a = parser.parse_args()
    origin = os.getenv('NAS_TOOLS_URL', 'http://127.0.0.1:4180').rstrip('/')
    url = parse.urlsplit(origin)
    if (url.scheme != 'https' and not (url.scheme == 'http' and url.hostname in ('127.0.0.1','localhost','::1'))) or not url.hostname or url.username or url.password or url.query or url.fragment or url.path:
        parser.error('NAS_TOOLS_URL 必须是 HTTPS 站点地址或本机 HTTP 地址，不带路径或凭据')
    token = os.getenv('NAS_TOOLS_TOKEN')
    if not token and os.getenv('NAS_TOOLS_TOKEN_FILE'):
        token = Path(os.environ['NAS_TOOLS_TOKEN_FILE']).expanduser().read_text().strip()
    if not token:
        parser.error('请配置 NAS_TOOLS_TOKEN_FILE 或 NAS_TOOLS_TOKEN；不要在对话中粘贴密钥')
    endpoint = origin + '/api/v1/tools'
    if a.action == 'convert-bills':
        if a.output.exists(): parser.error('输出文件已存在，不会覆盖')
        boundary = 'nas-tools-'+uuid.uuid4().hex
        parts = []
        def field(name, value, filename=None):
            header = f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"'
            if filename: header += f'; filename="{filename}"\r\nContent-Type: application/octet-stream'
            parts.extend([(header+'\r\n\r\n').encode(), value, b'\r\n'])
        roles = [(role,ext,getattr(a,role)) for role,ext in [('wechat','.xlsx'),('alipay','.csv'),('cmb','.pdf')] if getattr(a,role)]
        if not roles: parser.error('至少需要一个本次账单附件')
        for role,ext,src in roles:
            if not src.is_file() or not 0<src.stat().st_size<=20*1024*1024: parser.error('每个附件须为不超过 20 MiB 的非空文件')
            field(role,src.read_bytes(),role+ext)
        if a.only: field('only',a.only.encode())
        if a.no_alipay: field('noAlipay',b'1')
        if a.wechat_notes:
            if a.wechat_notes.stat().st_size>65536: parser.error('备注超过 64 KiB')
            field('wechatNotes',a.wechat_notes.read_bytes())
        parts.append(f'--{boundary}--\r\n'.encode())
        req = request.Request(endpoint+'/bill-manager/convert',data=b''.join(parts),headers={'Authorization':'Bearer '+token,'Content-Type':'multipart/form-data; boundary='+boundary})
        with request.build_opener(NoRedirect).open(req,timeout=150) as res:
            if res.headers.get_content_type()!='application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': parser.error('服务未返回 Excel 文件')
            content=res.read(); counts=json.loads(res.headers['x-bill-counts'])
        with os.fdopen(os.open(a.output,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600),'wb') as out: out.write(content)
        print(json.dumps({'file':str(a.output),**counts},ensure_ascii=False)); return
    if a.action != 'list': endpoint += '/' + parse.quote(a.name, safe='')
    data = None
    if a.action == 'call':
        params = {'method':a.method, 'path':a.path}
        if a.module: params['module'] = a.module
        if a.body: params['body'] = json.loads(sys.stdin.read() if a.body=='-' else a.body)
        data = json.dumps(params).encode()
    req = request.Request(endpoint, data=data, headers={'Authorization':'Bearer '+token, 'Content-Type':'application/json'})
    with request.build_opener(NoRedirect).open(req, timeout=610) as res:
        print(json.dumps(json.load(res), ensure_ascii=False, indent=2))

if __name__ == '__main__':
    try: main()
    except error.HTTPError as e:
        sys.exit(f'HTTP {e.code}: {e.read(1024).decode(errors="replace")}')
    except (OSError, ValueError) as e:
        sys.exit(str(e))
