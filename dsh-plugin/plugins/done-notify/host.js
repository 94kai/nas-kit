// 任务完成提醒：记录 App 前后台时间线，判断这一轮任务是否在 App 前台时发起、结束时是否已离开前台，
// 需要时直接推 Server酱 Max（SCMax）。只做 Host 半边；前后台由 Android App 上报。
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
const DESP_MAX_BYTES = 32 * 1024
const SCMAX_TIMEOUT_MS = 10_000
const SCMAX_KEY_FILE = join(homedir(), '.scmax-key')
const SCMAX_KEY = /^scx-(\d+)-[A-Za-z0-9]{20,}$/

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
  const total = Math.max(1, Math.round(durationMs / 1000))
  if (total < 60) return `${total}s`
  const minutes = Math.floor(total / 60)
  if (minutes < 60) return `${minutes}m`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest === 0 ? `${hours}h` : `${hours}h${rest}m`
}

const oneLine = value => String(value ?? '').replace(/[\r\n]+/g, ' ').replace(/\s+/g, ' ').trim()
/** 通知栏只显示纯文本，去掉 Markdown 标记，避免出现 ##、**、```。 */
const plainSummary = value => oneLine(String(value ?? '')
  .replace(/```[\s\S]*?```/g, ' ')
  .replace(/~~~[\s\S]*?~~~/g, ' ')
  .replace(/`([^`]*)`/g, '$1')
  .replace(/!\[([^\]]*)\]\([^)]*\)/g, '$1')
  .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
  .replace(/^\s*\|?[\s:|-]+\|?\s*$/gm, ' ')
  .replace(/^#{1,6}\s+/gm, '')
  .replace(/^>\s?/gm, '')
  .replace(/^\s*[-*+]\s+/gm, '')
  .replace(/^\s*\d+\.\s+/gm, '')
  .replace(/\|/g, ' · ')
  .replace(/[*_~]{1,3}/g, '')
  .replace(/<[^>]+>/g, ' '))
const clip = (value, max) => {
  const chars = [...oneLine(value)]
  return chars.length <= max ? chars.join('') : `${chars.slice(0, max - 1).join('')}…`
}
const clipBytes = (value, max) => {
  if (Buffer.byteLength(value, 'utf8') <= max) return value
  const suffix = '\n\n…（内容超长，已截断）'
  let out = ''
  for (const char of value) {
    if (Buffer.byteLength(out + char + suffix, 'utf8') > max) break
    out += char
  }
  return out + suffix
}
const cleanTags = values => [...new Set(values.map(oneLine).filter(Boolean))]
  .slice(0, 10)
  .map(tag => clip(tag, 32))
/** 保留换行的正文截断，用于让回复按原始 Markdown 渲染。 */
const clipText = (value, max) => {
  const chars = [...String(value ?? '')]
  return chars.length <= max ? chars.join('') : `${chars.slice(0, max - 1).join('')}…`
}
/** 截断可能切在代码块中间，补一个闭合围栏，避免后面的按钮被吞进代码块。 */
const balancedFence = value => {
  for (const fence of ['```', '~~~']) {
    const count = (value.match(new RegExp(fence, 'g')) ?? []).length
    if (count % 2 === 1) return `${value}\n${fence}`
  }
  return value
}
/** 内容较长时在底部再放一个按钮，方便滑到底部后直接点。 */
const isLongContent = value => {
  const text = String(value ?? '')
  return text.split(/\r?\n/).length > 18 || [...text].length > 1_200
}

/** 跳回 Android Agent 的指定会话；base 可选，不传时客户端用当前 Agent 入口。 */
function openButton(sessionId, label, icon, base) {
  const params = [
    `session=${encodeURIComponent(sessionId)}`,
    'sc.component=top.fnaio.direct/top.fnaio.direct.AgentActivity',
    'sc.button=1',
    'sc.style=default',
    `sc.icon=${icon}`,
    `sc.title=${encodeURIComponent(label)}`,
  ]
  if (typeof base === 'string' && base !== '') params.push(`base=${encodeURIComponent(base)}`)
  return `[${label}](scopen://top.fnaio.direct?${params.join('&')})`
}

function donePayload({ device, title, duration, answer, sessionId, base, env }) {
  const name = clip(title || '任务已完成', 80)
  const took = tookText(duration)
  const reply = answer === '' ? '_（无文字回复）_' : balancedFence(clipText(answer, 8_000))
  const action = openButton(sessionId, '打开 DSH 会话', 'external-link', base)
  const desp = `${action}

${reply}${isLongContent(reply) ? `\n\n${action}` : ''}`
  return {
    title: clip(`✅ ${device} ${took} ${name}`, 100),
    short: clip(answer === '' ? '任务已结束，无文字回复' : plainSummary(answer), 200),
    desp: clipBytes(desp, DESP_MAX_BYTES),
    tags: cleanTags([env, 'DSH', '完成']),
  }
}

function askPayload({ device, title, question, sessionId, base, env }) {
  const name = clip(title || '任务停下等你处理', 80)
  const text = question === '' ? '（没有可显示的问题）' : question
  const action = openButton(sessionId, '去回答', 'bell', base)
  const desp = `${action}

## ⏸ 需要你回答

**问题**：${text}${isLongContent(text) ? `\n\n${action}` : ''}`
  return {
    title: clip(`⏸ ${device} 等你回答 ${name}`, 100),
    short: clip(plainSummary(text), 200),
    desp: clipBytes(desp, DESP_MAX_BYTES),
    tags: cleanTags([env, 'DSH', '等待']),
  }
}

function approvalPayload({ device, title, tool, reason, sessionId, base, env }) {
  const toolName = oneLine(tool) || '未知工具'
  const detail = reason === '' ? '（未提供理由）' : reason
  const action = openButton(sessionId, '去授权', 'check', base)
  const desp = `${action}

## ⏸ 需要你授权

**工具**：\`${toolName}\`
**理由**：${detail}${isLongContent(detail) ? `\n\n${action}` : ''}`
  return {
    title: clip(`⏸ ${device} 等你授权 ${toolName}`, 100),
    short: clip(plainSummary(`${oneLine(tool) || '未知工具'} 请求授权：${reason === '' ? '未提供理由' : reason}`), 200),
    desp: clipBytes(desp, DESP_MAX_BYTES),
    tags: cleanTags([env, 'DSH', '等待']),
  }
}

/** 中途提问的正文：问题本身加选项标签，不带 detail（计划正文等长内容留在 App 里看）。 */
function questionBody(questions) {
  return questions
    .map(question => {
      const text = typeof question?.question === 'string' ? question.question.trim() : ''
      if (text === '') return ''
      const options = Array.isArray(question.options) ? question.options : []
      const labels = options
        .map(option => (typeof option?.label === 'string' ? option.label.trim() : ''))
        .filter(label => label !== '')
      return labels.length === 0 ? text : `${text}\n${labels.map(label => `· ${label}`).join('\n')}`
    })
    .filter(text => text !== '')
    .join('\n\n')
}

/** 授权请求的正文：哪个工具要授权，附上可读的申请理由。 */
function approvalBody(request) {
  const display = request?.displayReason
  const localized = typeof display === 'object' && display !== null ? (display['zh-CN'] ?? display.en ?? '') : ''
  const reason = typeof request?.reason === 'string' ? request.reason.trim() : ''
  return String(localized ?? '').trim() || reason
}

function readSendKey() {
  const fromEnv = (process.env.SERVERCHAN_SENDKEY ?? '').trim()
  if (fromEnv !== '') return fromEnv
  return (readTextFile(SCMAX_KEY_FILE) ?? '').trim()
}

function scmaxTarget(key) {
  const match = SCMAX_KEY.exec(key)
  if (match === null) throw new Error('未配置有效的 ~/.scmax-key（scx-<uid>-…）')
  return `https://${match[1]}.max.ft07.com/v1/send`
}

async function deliver(payload) {
  const key = readSendKey()
  const response = await fetch(scmaxTarget(key), {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${key}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(SCMAX_TIMEOUT_MS),
  })
  const text = await response.text().catch(() => '')
  if (!response.ok) throw new Error(`SCMax HTTP ${response.status}${text === '' ? '' : ` / ${text.slice(0, 160)}`}`)
  const result = JSON.parse(text)
  if (result?.pushid === undefined || result?.pushid === null) throw new Error('SCMax 响应缺少 pushid')
  return result
}

/** 失败重试一次；返回 { ok, result } 或 { ok:false, error }。 */
async function sendWithRetry(payload) {
  for (let attempt = 0; attempt < 2; attempt += 1) {
    try {
      return { ok: true, result: await deliver(payload) }
    } catch (error) {
      if (attempt === 1) return { ok: false, error }
      await new Promise(resolve => setTimeout(resolve, RETRY_MS))
    }
  }
  return { ok: false, error: new Error('SCMax 投递未执行') }
}

export function apply(ctx, config = {}) {
  const log = typeof ctx.logger === 'function' ? ctx.logger('done-notify') : console
  const settings = readJsonFile(configFile) ?? {}
  const envTag = typeof settings.env === 'string' && settings.env.trim() !== '' ? settings.env.trim() : '家庭'
  const baseUrl = typeof settings.base === 'string' ? settings.base.trim() : ''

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
    const reply = answer && answer.at >= mark.at ? answer.text : ''
    const payload = donePayload({
      device: deviceName(settings),
      title,
      duration: endedAt - mark.at,
      answer: reply,
      sessionId: id,
      base: baseUrl,
      env: envTag,
    })
    const outcome = await sendWithRetry(payload)
    if (outcome.ok) {
      note(`finish ${id} 投递成功 pushid=${outcome.result.pushid}（${via}）`)
      log.info?.(`已推送完成提醒 ${id}`)
    } else {
      const detail = describeError(outcome.error)
      note(`finish ${id} 投递失败（${via}）：${detail}`)
      log.warn?.(`推送完成提醒失败 ${id}：${detail}`)
    }
  }

  // ---- 中途提问 / 等待授权：任务还没结束，也要把人叫回来 ----
  /** 这一轮是从 App 前台发起的，才认作「手机上的任务」。 */
  const fromPhone = id => {
    const mark = marks.get(id)
    if (mark === undefined) return false
    const previousIdleAt = lastIdleAt.get(id) ?? 0
    return previousIdleAt === 0 || mark.at >= previousIdleAt
  }

  const notifyAsk = async (kind, request) => {
    const id = request?.agent === undefined ? '' : String(request.agent.session?.id ?? '')
    if (id === '') return
    if (stateAt(Date.now()) === 'foreground') {
      note(`ask ${id} 询问时仍在前台，跳过（${kind}）`)
      return
    }
    if (!fromPhone(id)) {
      note(`ask ${id} 没有前台标记，跳过（${kind}）`)
      return
    }
    const session = ctx.sessions.get(id)
    if (session === undefined || session.header?.origin === 'subagent') return
    let title = ''
    try {
      const snapshot = await ctx.sessionQuery.readTitle(id)
      if (typeof snapshot?.title === 'string') title = snapshot.title.trim()
    } catch {
      // 标题读不到时用兜底文案。
    }
    const device = deviceName(settings)
    const payload = kind === 'approval'
      ? approvalPayload({
          device,
          title,
          tool: typeof request?.toolName === 'string' ? request.toolName : '',
          reason: approvalBody(request),
          sessionId: id,
          base: baseUrl,
          env: envTag,
        })
      : askPayload({
          device,
          title,
          question: questionBody(Array.isArray(request?.questions) ? request.questions : []),
          sessionId: id,
          base: baseUrl,
          env: envTag,
        })
    const outcome = await sendWithRetry(payload)
    const meta = kind === 'approval' ? '等你授权' : '等你回答'
    if (outcome.ok) {
      note(`ask ${id} 投递成功 pushid=${outcome.result.pushid}（${kind}）`)
      log.info?.(`已推送${meta}提醒 ${id}`)
    } else {
      const detail = describeError(outcome.error)
      note(`ask ${id} 投递失败（${kind}）：${detail}`)
      log.warn?.(`推送${meta}提醒失败 ${id}：${detail}`)
    }
  }

  /** 提问要等 4 秒再判定：晚到的切后台上报会到，4 秒内被答复也不必打扰。 */
  const watchAsk = (kind, request, next) => {
    let settled = false
    const waiting = next()
    later(() => {
      if (!settled) void notifyAsk(kind, request)
    }, SETTLE_MS)
    return waiting.finally(() => { settled = true })
  }
  // 必须 prepend：api-remotes 在启动时就挂了转发给前端客户端的同一条瀑布，客户端在场时会直接答完、
  // 不再调用 next，追加注册的监听永远轮不到。前面挂一个先拿请求再往下传的观察者才看得到提问。
  ctx.on('user-questions/request', (request, next) => watchAsk('question', request, next), { prepend: true })
  ctx.on('approval/request', (request, next) => watchAsk('approval', request, next), { prepend: true })
}
