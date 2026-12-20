import { mkdir, writeFile } from 'node:fs/promises';
import { randomBytes } from 'node:crypto';
const dir = new URL('../.local/', import.meta.url);
await mkdir(dir, { recursive:true, mode:0o700 });
for (const name of ['agent-token']) {
  try { await writeFile(new URL(name,dir), randomBytes(32).toString('hex')+'\n', {mode:0o600, flag:'wx'}); }
  catch (e) { if (e.code !== 'EEXIST') throw e; }
}
console.log('密钥已就绪：.local/agent-token（网页与 skill 共用的管理员 Token）。已有密钥不变。');
