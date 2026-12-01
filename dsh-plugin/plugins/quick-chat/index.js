import { homedir } from 'node:os';
import { isAbsolute, join } from 'node:path';

export const inject = ['webServer'];

export function apply(ctx, { workspacePath = '~/chat' } = {}) {
  if (typeof workspacePath !== 'string') {
    throw new Error('workspacePath 必须是目录路径');
  }
  const path = workspacePath.startsWith('~/')
    ? join(homedir(), workspacePath.slice(2))
    : workspacePath;
  if (!isAbsolute(path)) {
    throw new Error('workspacePath 必须是绝对路径或以 ~/ 开头');
  }

  ctx.on('webserver/index-inject', table => {
    table.push({ kind: 'global', name: '__NAS_KIT_QUICK_CHAT_PATH__', value: path });
  });
}
