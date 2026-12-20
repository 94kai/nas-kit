import { readFile, writeFile, rename, rm } from 'node:fs/promises';

// Single FNOS grant, owned by this process, never returned by the agent API.
const file = new URL('../.local/fnos-grant.json', import.meta.url);
const tmp = new URL('../.local/fnos-grant.tmp', import.meta.url);
let queue = Promise.resolve();
function serialize(fn) { const task = queue.then(fn); queue = task.catch(() => {}); return task; }
export const credentials = {
  async readRecord() {
    try { return JSON.parse(await readFile(file, 'utf8')); }
    catch (error) { if (error.code !== 'ENOENT') throw error; }
  },
  modifyRecord(_key, fn) { return serialize(async () => {
    const record = await fn(); await writeFile(tmp, JSON.stringify(record), {mode:0o600}); await rename(tmp,file);
  }); },
  deleteRecord() { return serialize(() => rm(file,{force:true})); }
};
