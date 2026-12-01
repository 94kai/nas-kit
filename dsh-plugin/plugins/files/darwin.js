import { close, createReadStream, read } from 'node:fs'
import { createRequire } from 'node:module'
import { promisify } from 'node:util'

const require = createRequire(import.meta.url)
const closeFd = promisify(close)
const readFd = promisify(read)
const bytes = name => Buffer.from(name)
const yieldIO = () => new Promise(resolve => setImmediate(resolve))

export function darwinFiles({ fail, virtualDir, fullPath, dirLimit }) {
  const native = require('./dist/darwin.node')

  async function inDir(parts, fn) {
    if (virtualDir(parts)) fail(403, '不开放内核与设备目录')
    let fd = native.root()
    try {
      for (const part of parts) {
        const next = native.dir(fd, bytes(part))
        const previous = fd
        fd = next
        await closeFd(previous)
      }
      return await fn(fd)
    } finally { await closeFd(fd) }
  }

  // 比较目录身份，不依赖大小写或 Unicode 的路径拼写。
  async function protectedIds(home) {
    const ids = new Set()
    for (let i = 0; i <= home.length; i++) {
      await inDir(home.slice(0, i), fd => ids.add(native.info(fd).identity))
    }
    return ids
  }

  async function list(parts, showHidden, signal, home) {
    const protectedDirs = await protectedIds(home)
    return inDir(parts, async fd => {
      const entries = []
      const decoder = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true })
      for (const raw of (showHidden ? native.list(fd, true) : native.visible(fd, true))) {
        signal.throwIfAborted()
        let name
        try { name = decoder.decode(raw) } catch { continue }
        let stat
        try { stat = native.stat(fd, raw) } catch (e) { if (e.code === 'ENOENT') continue; throw e }
        const { identity, ...entry } = stat
        const child = [...parts, name]
        entries.push({ name, path: fullPath(child), protected: virtualDir(child) || protectedDirs.has(identity), ...entry })
        if (entries.length % 128 === 0) await yieldIO()
        if (entries.length > dirLimit) fail(413, '目录中的项目过多，无法一次列出')
      }
      return { entries }
    })
  }

  function file(parts) {
    return inDir(parts.slice(0, -1), parent => {
      const fd = native.file(parent, bytes(parts.at(-1)))
      return {
        stat: () => native.info(fd),
        read: (buffer, offset, length, position) => readFd(fd, buffer, offset, length, position),
        createReadStream: options => createReadStream(null, { ...options, fd }),
        close: () => closeFd(fd),
      }
    })
  }

  function movable(stat, ids) {
    if (ids.has(stat.identity)) fail(403, '不能修改这个受保护的目录本身')
  }

  async function remove(parent, name, boundary, ids, visited) {
    if (++visited.count % 128 === 0) await yieldIO()
    const stat = native.stat(parent, name)
    movable(stat, ids)
    if (stat.type !== 'dir') return native.unlink(parent, name)
    const fd = native.dir(parent, name)
    try {
      const opened = native.info(fd)
      movable(opened, ids)
      if (opened.identity !== stat.identity) fail(409, '目录已变化，已停止删除')
      if (!native.sameMount(boundary, fd)) fail(409, '目录包含挂载点，已停止删除')
      for (const child of native.list(fd)) await remove(fd, child, boundary, ids, visited)
      if (native.stat(parent, name).identity !== opened.identity) fail(409, '目录已变化，已停止删除')
      native.rmdir(parent, name)
    } finally { await closeFd(fd) }
  }

  async function mutate(action, parts, newName, destination, home) {
    const ids = await protectedIds(home)
    const name = bytes(parts.at(-1))
    return inDir(parts.slice(0, -1), async parent => {
      const stat = native.stat(parent, name)
      movable(stat, ids)
      if (action === 'delete') await remove(parent, name, parent, ids, { count: 0 })
      else if (action === 'rename') native.rename(parent, name, parent, bytes(newName))
      else await inDir(destination, target => {
        const current = native.stat(parent, name)
        movable(current, ids)
        if (current.identity !== stat.identity) fail(409, '项目已变化，已停止移动')
        native.rename(parent, name, target, name)
      })
      return { ok: true }
    })
  }

  return { list, file, mutate }
}
