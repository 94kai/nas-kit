#!/usr/bin/env python3
"""NAS Tools client. Python 3, standard library only."""
import argparse
import json
import os
from pathlib import Path
import sys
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
