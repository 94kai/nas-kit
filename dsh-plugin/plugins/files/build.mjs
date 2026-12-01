import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
const file = name => new URL(name, import.meta.url);
const read = name => readFile(file(name), 'utf8');
const moduleBody = async (name, fn) => `(() => {\n${(await read(name)).replace(/^export function /gm, 'function ')}\nreturn ${fn};\n})()`;
const browser = await moduleBody('browser.js', 'createFileBrowser');
const preview = await moduleBody('preview.js', 'createPreview');
const css = JSON.stringify(await read('browser.css') + '\n' + await read('preview.css'));
const source =  (await read('client.js'))
  .replace('/* BROWSER */ null', () => browser)
  .replace('/* PREVIEW */ null', () => preview)
  .replace('/* STYLES */ ""', () => css);
await mkdir(file('dist/'), {recursive:true});
if (process.platform === 'darwin') {
  const include = process.env.NODE_INCLUDE_DIR || resolve(dirname(process.execPath), '../include/node');
  const { error, status } = spawnSync('/usr/bin/clang', [
    '-Wall', '-Wextra', '-Werror', '-O2', '-bundle', '-undefined', 'dynamic_lookup', '-I', include,
    fileURLToPath(file('darwin.c')), '-o', fileURLToPath(file('dist/darwin.node')),
  ], {stdio: 'inherit'});
  if (error) throw error;
  if (status !== 0) throw new Error('macOS 文件桥构建失败；需要 Xcode 命令行工具和 Node 头文件。');
}
await writeFile(file('dist/client.js'), source);
console.log('Built @local/files client.');
