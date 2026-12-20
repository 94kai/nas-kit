import { mkdir, readFile, writeFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
// Explicit allowlist: never scan the workspace or include .local/private files.
const entries = [
  ['home', 'client.js'],
  ['shortcuts', 'client.js'],
  ['network-speed', 'client-entry.js'],
  ['outing-checklist', 'client.js'],
  ['media', 'client.js'],
  ['utilities','client.js'],
];
const viewSources = Object.fromEntries(await Promise.all(['music', 'xiaoai'].map(async name => [name, await readFile(new URL(`features/${name}/view.js`, root), 'utf8')])));
const kitChrome = await readFile(new URL('features/shared/chrome.js', root), 'utf8');
const kitChromeUsers = new Set(['home', 'shortcuts', 'outing-checklist', 'media', 'utilities', 'terminal-touch-keys']);
const awaitedMessages = await readFile(new URL('features/utilities/messages.json',root),'utf8');
const utilityViews = Object.fromEntries(await Promise.all(['beijing-pass','bill-manager','cron'].map(async name=>[name,await readFile(new URL(`features/${name}/view.js`,root),'utf8')])));
const factories = [];
for (const [name, file] of entries) {
  let source = await readFile(new URL(`features/${name}/${file}`, root), 'utf8');
  if (kitChromeUsers.has(name)) {
    const marker = '/* KIT_CHROME */';
    if (source.split(marker).length !== 2) throw new Error(`Expected one kit chrome marker in ${name}`);
    source = source.replace(marker, () => kitChrome);
  }
  if (name === 'utilities') {
    source=source.replace('/* UTILITY_MESSAGES */',()=>JSON.stringify(JSON.parse(awaitedMessages)).slice(1,-1));
    for (const feature of ['beijing-pass','bill-manager','cron']) {
      const marker = `/* ${feature.toUpperCase().replaceAll('-','_')}_VIEW */`;
      source = source.replace(marker, () => utilityViews[feature]);
    }
  }
  if (name === 'media') {
    for (const feature of ['music', 'xiaoai']) {
      const marker = `/* ${feature.toUpperCase()}_VIEW */`;
      if (source.split(marker).length !== 2) throw new Error('Expected one view marker');
      source = source.replace(marker, () => viewSources[feature]);
    }
  }
  if (name === 'network-speed') {
    const marker = '/* MEASUREMENT_ENGINE */';
    if (source.split(marker).length !== 2) throw new Error('Expected one measurement marker');
    const engine = (await readFile(new URL('features/network-speed/measurement.js', root), 'utf8')).replace(/^export /gm, '');
    source = source.replace(marker, () => engine);
  }
  factories.push(`(${source})(window.React)`);
}
const output = `window.mountNasTools = function(ctx) { for (const feature of [${factories.join(',\n')}]) feature.apply(ctx); };\n`;
await mkdir(new URL('dist/', root), { recursive: true });
await writeFile(new URL('dist/client.js', root), output);
