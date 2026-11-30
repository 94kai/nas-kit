// 任务完成微信提醒：记录 App 前后台时间线，判断这一轮任务是否在 App 前台时发起、结束时是否已离开前台。
// 只做 Host 半边；前后台由 fn-aio 的 MainActivity 在 onResume/onPause/切导航时上报。
import { appendFileSync, mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs'
import { dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { timingSafeEqual } from 'node:crypto'
import { hostname } from 'node:os'

export const inject = ['connection', 'sessions', 'sessionQuery']

const PRESENCE_PATH = '/api/done-notify/presence'
const RELAY_PATH = '/api/done-notify/relay'
/** 只保留一天的前后台记录；超过一天没有新上报就当作「不知道」，按不在前台处理。 */
const RETENTION_MS = 24 * 60 * 60 * 1000
/** 判定「发消息时是否前台」时把「切到后台」延后 5 秒生效，容忍消息落库的延迟。 */
const BACKGROUND_SHIFT_MS = 5_000
/** 标记必须属于这一轮：早于轮次起点超过这个时间的标记直接丢弃。 */
const ANSWER_CHARS = 80
/** 任务结束后等几秒再判定：锁屏上报可能晚到一两秒。 */
const SETTLE_MS = 4_000
/** clawbot 明确失败时重试一次。 */
const RETRY_MS = 2_000
const MAX_RELAY_BODY = 4096
const MAX_RELAY_TEXT = 1000

const base = new URL('../../.local/done-notify/', import.meta.url)
const configFile = fileURLToPath(new URL('config.json', base))
const keyFile = fileURLToPath(new URL('relay.key', base))
const stateFile = fileURLToPath(new URL('presence.json', base))
const deliverLog = fileURLToPath(new URL('deliver.log', base))
const accentDeviceFile = fileURLToPath(new URL('../data/accent/device.json', base))

function describeError(error) {
  const code = error?.code ?? error?.cause?.code ?? ''
  const message = error?.message ?? String(error)
  const cause = error?.cause?.message ?? error?.cause?.code ?? ''
  const details = error?.details ?? error?.cause?.details
  const extra = details === undefined ? '' : ` ${JSON.stringify(details).slice(0, 240)}`
  return [code, message, cause].filter(part => part !== '' && part !== undefined).join(' / ') + extra
}

function deliveryCode(error) {
  return error?.code ?? error?.cause?.code ?? ''
}

function note(line) {
  try {
    mkdirSync(dirname(deliverLog), { recursive: true, mode: 0o700 })
    appendFileSync(deliverLog, `${new Date().toISOString()} ${line}\n`, { mode: 0o600 })
  } catch {
    // 诊断日志写不进去不影响主流程。
  }
}

function readTextFile(path) {
  try {
    return readFileSync(path, 'utf8')
  } catch {
    return null
  }
}

function readJsonFile(path) {
  const raw = readTextFile(path)
  if (raw === null) return null
  try {
    const value = JSON.parse(raw)
    return value !== null && typeof value === 'object' && !Array.isArray(value) ? value : null
  } catch {
    return null
  }
}

/** 实例名：优先 accent 的实例名，其次插件配置，最后退回主机名。 */
function deviceName(config) {
  const accent = readJsonFile(accentDeviceFile)
  if (accent && typeof accent.name === 'string' && accent.name.trim() !== '') return accent.name.trim()
  if (typeof config.device === 'string' && config.device.trim() !== '') return config.device.trim()
  return hostname()
}

/** 取助手回答里的纯文本；思考与工具过程不进消息。 */
function answerText(message) {
  const blocks = Array.isArray(message?.content) ? message.content : []
  return blocks
    .filter(block => block !== null && typeof block === 'object' && block.type === 'text' && typeof block.text === 'string')
    .map(block => block.text)
    .join('\n')
    .trim()
}

function tookText(durationMs) {
  const minutes = durationMs / 60_000
  if (minutes >= 1) return `${Math.round(minutes)} 分钟`
  return `${Math.max(1, Math.round(durationMs / 1000))} 秒`
}

function buildText(device, title, durationMs, answer) {
  const lines = [`【${device}】${title}`, `用时 ${tookText(durationMs)}`]
  if (answer !== '') {
    const flat = answer.replace(/\s+/g, ' ').trim()
    lines.push(`最后回答：${flat.length > ANSWER_CHARS ? `${flat.slice(0, ANSWER_CHARS)}…` : flat}`)
  }
  return lines.join('\n')
}

function bearerMatches(header, key) {
  if (typeof header !== 'string') return false
  const match = /^Bearer\s+(\S+)$/i.exec(header.trim())
  if (match === null) return false
  const given = Buffer.from(match[1])
  const expected = Buffer.from(key)
  return given.length === expected.length && timingSafeEqual(given, expected)
}

function jsonResponse(res, status, body) {
  const payload = JSON.stringify(body)
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': String(Buffer.byteLength(payload)),
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  })
  res.end(payload)
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = []
    let size = 0
    req.on('data', chunk => {
      size += chunk.length
      if (size > MAX_RELAY_BODY) {
        reject(Object.assign(new Error('payload too large'), { status: 413 }))
        req.destroy()
        return
      }
      chunks.push(chunk)
    })
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')))
    req.on('error', reject)
  })
}

export function apply(ctx, config = {}) {
  const log = typeof ctx.logger === 'function' ? ctx.logger('done-notify') : console
  const settings = readJsonFile(configFile) ?? {}
  const relayKey = readTextFile(keyFile)?.trim() || null

  // dsh-im 是可选依赖：没装时不投递，装了再拿到服务。
  let im = null
  ctx.inject(['dshIm'], scope => {
    im = scope.dshIm
    scope.effect(() => () => { im = null })
  })

  const remote = settings.remote !== null && typeof settings.remote === 'object'
    && typeof settings.remote.url === 'string' && typeof settings.remote.token === 'string'
    ? settings.remote
    : null

  const pending = new Set()
  const later = (fn, ms) => {
    const timer = setTimeout(() => {
      pending.delete(timer)
      fn()
    }, ms)
    pending.add(timer)
  }
  ctx.effect(() => () => {
    for (const timer of pending) clearTimeout(timer)
    pending.clear()
  })

  // ---- 前后台时间线 ----
  let entries = []
  const load = () => {
    const stored = readJsonFile(stateFile)
    const list = Array.isArray(stored?.entries) ? stored.entries : []
    const floor = Date.now() - RETENTION_MS
    entries = list
      .filter(entry => entry !== null && typeof entry === 'object'
        && Number.isSafeInteger(entry.at) && entry.at >= floor
        && (entry.state === 'foreground' || entry.state === 'background'))
      .map(entry => ({ at: entry.at, state: entry.state }))
      .sort((left, right) => left.at - right.at)
  }
  const save = () => {
    mkdirSync(dirname(stateFile), { recursive: true, mode: 0o700 })
    const temp = `${stateFile}.tmp`
    writeFileSync(temp, `${JSON.stringify({ version: 1, entries })}\n`, { mode: 0o600 })
    renameSync(temp, stateFile)
  }
  const remember = state => {
    const now = Date.now()
    note(`presence ${state}`)
    entries.push({ at: now, state })
    const floor = now - RETENTION_MS
    entries = entries.filter(entry => entry.at >= floor)
    try {
      save()
    } catch (error) {
      log.warn?.(`保存前后台记录失败：${error instanceof Error ? error.message : String(error)}`)
    }
  }
  const stateAt = (at, shiftBackground = false) => {
    let value = null
    for (const entry of entries) {
      const effective = shiftBackground && entry.state === 'background'
        ? entry.at + BACKGROUND_SHIFT_MS
        : entry.at
      if (effective <= at) value = entry.state
    }
    return value
  }
  load()

  ctx.effect(() => ctx.connection.fetch.register({
    path: PRESENCE_PATH,
    methods: ['POST'],
    requestBody: 'buffered',
    fetch: async request => {
      const site = request.headers.get('sec-fetch-site')
      if (request.headers.get('x-done-notify') !== '1' || (site !== null && site !== 'same-origin')) {
        return new Response(null, { status: 403 })
      }
      let body
      try {
        body = await request.json()
      } catch {
        return new Response(null, { status: 400 })
      }
      const state = body?.state === 'foreground' ? 'foreground' : body?.state === 'background' ? 'background' : null
      if (state === null) return new Response(null, { status: 400 })
      remember(state)
      return new Response(null, { status: 204 })
    },
  }), 'done-notify: presence route')

  // ---- 投递 ----
  const deliverLocal = async text => {
    if (typeof im?.send !== 'function') throw new Error('本机没有 dsh-im 投递服务')
    if (typeof settings.botId !== 'string' || typeof settings.targetId !== 'string') throw new Error('缺少 botId / targetId')
    const result = await im.send(settings.botId, settings.targetId, text)
    if (result?.sent !== true) throw new Error('clawbot 未返回 sent')
  }
  const deliverRemote = async text => {
    const response = await fetch(remote.url, {
      method: 'POST',
      headers: { Authorization: `Bearer ${remote.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ text }),
      signal: AbortSignal.timeout(12_000),
    })
    if (!response.ok) throw new Error(`转发失败 HTTP ${response.status}`)
  }
  const deliver = async text => {
    if (remote !== null) return deliverRemote(text)
    return deliverLocal(text)
  }

  // ---- 代发入口：本机存在 relay.key 才注册（只有 Dev 有） ----
  if (relayKey !== null) {
    ctx.inject(['webServer'], scope => {
      const handler = async (req, res) => {
        if (req.method !== 'POST') {
          res.writeHead(405, { Allow: 'POST' })
          res.end()
          return
        }
        if (!bearerMatches(req.headers.authorization, relayKey)) {
          note('relay 拒绝：密钥不匹配')
          jsonResponse(res, 401, { error: 'unauthorized' })
          return
        }
        let payload
        try {
          payload = JSON.parse(await readBody(req))
        } catch (error) {
          jsonResponse(res, error?.status === 413 ? 413 : 400, { error: 'bad_request' })
          return
        }
        const text = typeof payload?.text === 'string' ? payload.text.trim() : ''
        if (text === '' || text.length > MAX_RELAY_TEXT) {
          jsonResponse(res, 400, { error: 'bad_text' })
          return
        }
        note('relay 收到')
        try {
          await deliverLocal(text)
          jsonResponse(res, 200, { sent: true })
        } catch (error) {
          const detail = describeError(error)
          log.warn?.(`代发失败：${detail}`)
          jsonResponse(res, 502, { error: 'send_failed', detail })
        }
      }
      scope.effect(() => scope.webServer.register({
        kind: 'exact',
        path: RELAY_PATH,
        auth: 'anonymous',
        handler,
      }), 'done-notify: relay route')
      log.info?.(`代发入口已开启：${RELAY_PATH}`)
    })
  } else {
    log.info?.('没有 relay.key，本机不开代发入口')
  }

  // ---- 消息打标与最后回答 ----
  const marks = new Map()
  const lastMarkId = new Map()
  const answers = new Map()
  ctx.on('session/event', (session, event) => {
    const id = String(session.id)
    if (event?.type === 'assistant/message') {
      const text = answerText(event.data?.message)
      if (text !== '') {
        answers.set(id, text)
        if (answers.size > 200) {
          const oldest = answers.keys().next().value
          if (oldest !== undefined) answers.delete(oldest)
        }
      }
      return
    }
    if (event?.type !== 'user/message') return
    const at = Number.isSafeInteger(event.time) ? event.time : Date.now()
    if (stateAt(at, true) !== 'foreground') return
    const messageId = String(event.data?.id ?? '')
    if (lastMarkId.get(id) === messageId) return
    lastMarkId.set(id, messageId)
    note(`mark ${id}`)
    marks.set(id, { at, messageId })
    if (marks.size > 200) {
      const oldest = marks.keys().next().value
      if (oldest !== undefined) marks.delete(oldest)
    }
  })

  // ---- 一轮任务结束 ----
  // 只依赖 idle：running 事件在当前版本不一定到达根上下文，改用「消息打标时间」当轮次起点。
  // 两条 idle 来源都用，3 秒内重复到达只处理一次。
  const lastIdleAt = new Map()
  const handleIdle = (id, via) => {
    const now = Date.now()
    if ((lastIdleAt.get(id) ?? 0) > now - 3_000) return
    const previous = lastIdleAt.get(id) ?? 0
    lastIdleAt.set(id, now)
    later(() => { void finish(id, now, previous, via) }, SETTLE_MS)
  }
  ctx.on('api-session/status', (sessionId, running) => {
    if (running) return
    const id = String(sessionId ?? '')
    if (id !== '') handleIdle(id, 'api-session/status')
  })
  ctx.on('agent/status', payload => {
    if (payload?.status !== 'idle') return
    const id = String(payload?.agent?.id ?? '')
    if (id !== '') handleIdle(id, 'agent/status')
  }, { global: true })

  const finish = async (id, endedAt, previousIdleAt, via) => {
    const mark = marks.get(id)
    marks.delete(id)
    if (mark === undefined) {
      note(`finish ${id} 无标记（${via}）`)
      return
    }
    if (previousIdleAt !== 0 && mark.at < previousIdleAt) {
      note(`finish ${id} 标记早于上一轮结束，丢弃（${via}）`)
      return
    }
    // 完成判定不延后「切后台」：已经离开就发，别等。
    if (stateAt(endedAt) === 'foreground') {
      note(`finish ${id} 完成时仍在前台，跳过（${via}）`)
      return
    }
    const session = ctx.sessions.get(id)
    if (session === undefined) return
    if (session.header?.origin === 'subagent') return
    if (typeof im?.describeConversation === 'function') {
      try {
        const bound = await im.describeConversation(id)
        if (bound !== undefined && bound !== null) return
      } catch {
        // 绑定查询失败按未绑定处理，不影响这次提醒。
      }
    }
    let title = ''
    try {
      const snapshot = await ctx.sessionQuery.readTitle(id)
      if (typeof snapshot?.title === 'string') title = snapshot.title.trim()
    } catch {
      // 标题读不到时用兜底文案。
    }
    const text = buildText(deviceName(settings), title === '' ? '任务已完成' : title, endedAt - mark.at, answers.get(id) ?? '')
    let failure = null
    for (let attempt = 0; attempt < 2; attempt += 1) {
      try {
        await deliver(text)
        failure = null
        break
      } catch (error) {
        failure = error
        if (deliveryCode(error) !== 'delivery-failed') break
        if (attempt === 0) await new Promise(resolve => setTimeout(resolve, RETRY_MS))
      }
    }
    if (failure === null) {
      note(`finish ${id} 投递成功（${via}）`)
      log.info?.(`已投递完成提醒 ${id}`)
    } else {
      const detail = describeError(failure)
      note(`finish ${id} 投递失败（${via}）：${detail}`)
      log.warn?.(`投递完成提醒失败 ${id}：${detail}`)
    }
  }
}
