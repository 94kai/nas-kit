// 任务完成提醒：记录 App 前后台时间线，判断这一轮任务是否在 App 前台时发起、结束时是否已离开前台，
// 需要时直接推飞书群自定义机器人 webhook。只做 Host 半边；前后台由 Android App 上报。
import { appendFileSync, mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { homedir, hostname } from 'node:os'

export const inject = ['connection', 'sessions', 'sessionQuery']

const PRESENCE_PATH = '/api/done-notify/presence'
/** 只保留一天的前后台记录；超过一天没有新上报就当作「不知道」，按不在前台处理。 */
const RETENTION_MS = 24 * 60 * 60 * 1000
/** 判定「发消息时是否前台」时把「切到后台」延后 5 秒生效，容忍消息落库的延迟。 */
const BACKGROUND_SHIFT_MS = 5_000
/** 任务结束后等几秒再判定：锁屏上报可能晚到一两秒。 */
const SETTLE_MS = 4_000
/** 投递失败时重试一次。 */
const RETRY_MS = 2_000
const MARKDOWN_MAX_BYTES = 4_096
const WEBHOOK_TIMEOUT_MS = 10_000
const FEISHU_WEBHOOK_FILE = join(homedir(), '.feishu-webhook')
const FEISHU_WEBHOOK = /^https:\/\/open\.(?:feishu\.cn|larksuite\.com|larkoffice\.com)\/open-apis\/bot\/v2\/hook\/[\w-]+$/

const base = new URL('../../.local/done-notify/', import.meta.url)
const configFile = fileURLToPath(new URL('config.json', base))
const stateFile = fileURLToPath(new URL('presence.json', base))
const deliverLog = fileURLToPath(new URL('deliver.log', base))
const accentDeviceFile = fileURLToPath(new URL('../data/accent/device.json', base))

function note(line) {
  try {
    mkdirSync(dirname(deliverLog), { recursive: true, mode: 0o700 })
    appendFileSync(deliverLog, `${new Date().toISOString()} ${line}\n`, { mode: 0o600 })
  } catch {
    // 诊断日志写不进去不影响主流程。
  }
}

function describeError(error) {
  const code = error?.code ?? error?.cause?.code ?? ''
  const message = error?.message ?? String(error)
  const cause = error?.cause?.message ?? ''
  return [code, message, cause].filter(part => part !== '' && part !== undefined).join(' / ')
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

/** 实例名：优先 accent 的实例名，其次配置里的 device，最后退回主机名。 */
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

function buildMarkdown(device, title, durationMs, answer, mention) {
  const header = `${mention}**【${device}】${title}** · 用时 ${tookText(durationMs)}`
  const content = answer === '' ? header : `${header}\n\n${answer}`
  if (Buffer.byteLength(content, 'utf8') <= MARKDOWN_MAX_BYTES) return content

  const suffix = '\n\n…（内容超长，已截断）'
  let remaining = MARKDOWN_MAX_BYTES - Buffer.byteLength(suffix, 'utf8')
  let end = 0
  for (const char of content) {
    remaining -= Buffer.byteLength(char, 'utf8')
    if (remaining < 0) break
    end += char.length
  }
  return content.slice(0, end).trimEnd() + suffix
}

export function apply(ctx, config = {}) {
  const log = typeof ctx.logger === 'function' ? ctx.logger('done-notify') : console
  const settings = readJsonFile(configFile) ?? {}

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
      log.warn?.(`保存前后台记录失败：${describeError(error)}`)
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

  // ---- 投递：飞书群自定义机器人 ----
  const deliver = async (device, title, durationMs, answer) => {
    const [webhook, name, openId] = (readTextFile(FEISHU_WEBHOOK_FILE) ?? '').split(/\r?\n/, 3).map(line => line.trim())
    if (!FEISHU_WEBHOOK.test(webhook)) throw new Error('未在 ~/.feishu-webhook 配置有效的飞书 Webhook')
    const mention = name && /^ou_[\w-]+$/.test(openId ?? '') ? `<at id=${openId}></at> ` : ''
    const content = buildMarkdown(device, title, durationMs, answer, mention)
    const response = await fetch(webhook, {
      method: 'POST',
      redirect: 'error',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ msg_type: 'interactive', card: { schema: '2.0', body: { elements: [{ tag: 'markdown', content }] } } }),
      signal: AbortSignal.timeout(WEBHOOK_TIMEOUT_MS),
    }).catch(error => { throw new Error(error.name === 'TimeoutError' ? '飞书 Webhook 请求超时' : '飞书 Webhook 连接失败') })
    if (!response.ok) throw new Error(`飞书 Webhook HTTP ${response.status}`)
    const body = await response.json().catch(() => null)
    if (body?.code !== 0) throw new Error(`飞书 Webhook 错误码 ${Number.isInteger(body?.code) ? body.code : '未知'}`)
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
        answers.set(id, { text, at: Number.isSafeInteger(event.time) ? event.time : Date.now() })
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

  // ---- 一轮任务结束：只依赖 idle，用打标时间当轮次起点 ----
  const lastIdleAt = new Map()
  const handleIdle = (id, via) => {
    const now = Date.now()
    if ((lastIdleAt.get(id) ?? 0) > now - 3_000) return
    const previous = lastIdleAt.get(id) ?? 0
    lastIdleAt.set(id, now)
    const answer = answers.get(id)
    later(() => { void finish(id, now, previous, via, answer) }, SETTLE_MS)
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

  const finish = async (id, endedAt, previousIdleAt, via, answer) => {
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
    // 判定用「现在的状态」，不是任务结束那一刻：这 4 秒就是留给晚到的切后台上报的。
    if (stateAt(Date.now()) === 'foreground') {
      note(`finish ${id} 完成时仍在前台，跳过（${via}）`)
      return
    }
    const session = ctx.sessions.get(id)
    if (session === undefined) return
    if (session.header?.origin === 'subagent') return
    let title = ''
    try {
      const snapshot = await ctx.sessionQuery.readTitle(id)
      if (typeof snapshot?.title === 'string') title = snapshot.title.trim()
    } catch {
      // 标题读不到时用兜底文案。
    }
    const device = deviceName(settings)
    const reply = answer && answer.at >= mark.at ? answer.text : ''
    let failure = null
    for (let attempt = 0; attempt < 2; attempt += 1) {
      try {
        await deliver(device, title || '任务已完成', endedAt - mark.at, reply)
        failure = null
        break
      } catch (error) {
        failure = error
        if (attempt === 0) await new Promise(resolve => setTimeout(resolve, RETRY_MS))
      }
    }
    if (failure === null) {
      note(`finish ${id} 投递成功（${via}）`)
      log.info?.(`已推送完成提醒 ${id}`)
    } else {
      const detail = describeError(failure)
      note(`finish ${id} 投递失败（${via}）：${detail}`)
      log.warn?.(`推送完成提醒失败 ${id}：${detail}`)
    }
  }
}
