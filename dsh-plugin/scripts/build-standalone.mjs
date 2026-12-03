// Build the standalone /toolbox carrier: React runtime + copies of the
// existing Pocket Kit client bundle and the mini-shell assets.
import { createHash } from 'node:crypto';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { build } from 'esbuild';

const root = new URL('../', import.meta.url);
const sourceDir = new URL('features/standalone/', root);
const outDir = new URL('dist/standalone/', root);
const clientBundle = new URL('dist/client.js', root);

const runtime = `
import React from 'react';
import { createRoot } from 'react-dom/client';
globalThis.React = React;
globalThis.ReactDOM = { createRoot };
`;

await mkdir(outDir, { recursive: true });
await build({
  stdin: { contents: runtime, resolveDir: new URL('.', root).pathname, sourcefile: 'toolbox-react-runtime.js' },
  bundle: true,
  minify: true,
  format: 'iife',
  platform: 'browser',
  target: ['chrome100', 'safari16', 'firefox100'],
  define: { 'process.env.NODE_ENV': '"production"' },
  legalComments: 'none',
  outfile: new URL('react-runtime.js', outDir).pathname,
  logLevel: 'silent',
});

const [client, shell, theme, template] = await Promise.all([
  readFile(clientBundle),
  readFile(new URL('shell.js', sourceDir)),
  readFile(new URL('theme.css', sourceDir)),
  readFile(new URL('index.html', sourceDir), 'utf8'),
]);
const reactRuntime = await readFile(new URL('react-runtime.js', outDir));

const version = createHash('sha256')
  .update(client).update(reactRuntime).update(shell).update(theme).update(template)
  .digest('hex').slice(0, 12);
const html = template.replaceAll('__VERSION__', version);

await Promise.all([
  writeFile(new URL('pocket-kit.js', outDir), client),
  writeFile(new URL('shell.js', outDir), shell),
  writeFile(new URL('theme.css', outDir), theme),
  writeFile(new URL('index.html', outDir), html),
]);

const kib = value => `${(value / 1024).toFixed(1)} KiB`;
console.log(`Built standalone /toolbox (${version}).`);
console.log(`  react-runtime.js ${kib(reactRuntime.length)}`);
console.log(`  pocket-kit.js    ${kib(client.length)}`);
console.log(`  shell.js         ${kib(shell.length)}`);
console.log(`  index.html       ${kib(Buffer.byteLength(html))}`);
