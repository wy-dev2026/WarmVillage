import { reactive } from 'vue';
import api, { serverContext } from './api';

/**
 * 全局紧急告警中心（管理端 ADMIN / GRID 常驻）。
 *
 * 覆盖两类紧急信号，均由后端 SSE(/api/guardian/alert-stream) 实时推送：
 *   - emergency：一键求助 / 报平安高危词 / 按键2 / 跌倒真摔倒（生成急救工单，经 ResponsePathEngine.startEmergency 广播）
 *   - fall：疑似误报 / 异常直派网格员（待核实跌倒事件，经 FallVerifyServlet 广播）
 * 在任意页面触发醒目弹窗 + 警报音 + 桌面通知 + 顶栏角标 + 标题闪烁，
 * 管理员无需停留在「AI 平安守护」页。SSE 断线时由轮询兜底，保证不漏报。
 */
const SOUND_KEY = 'wv_alert_sound';
const NOTIFY_KEY = 'wv_alert_notify';

export const alert = reactive({
  started: false,
  connected: false,
  unhandled: 0,
  soundOn: localStorage.getItem(SOUND_KEY) !== '0',
  notifyOn: localStorage.getItem(NOTIFY_KEY) === '1',
  visible: false,        // 醒目全屏警报弹窗
  current: null,         // 当前弹窗展示的告警
  panelVisible: false,   // 顶栏铃铛下拉面板
  list: [],              // 未处理告警（铃铛面板）
  queue: [],             // 待弹窗队列（多条时逐条提醒）
  titleBase: document.title
});

let es = null;
let pollTimer = null;
let soundTimer = null;
let audioCtx = null;
let titleTimer = null;
let unlocked = false;
let bootstrapped = false;
const seen = new Set();

/** 两类告警的 id 空间可能重叠（工单 id 与跌倒事件 id），用 kind:id 作唯一键。 */
function rowKey(row) {
  return (row.kind || 'fall') + ':' + row.id;
}

function playBeep(ctx, freq, start, dur, vol) {
  const osc = ctx.createOscillator();
  const gain = ctx.createGain();
  osc.type = 'sine';
  osc.frequency.setValueAtTime(freq, start);
  gain.gain.setValueAtTime(0.0001, start);
  gain.gain.exponentialRampToValueAtTime(vol, start + 0.02);
  gain.gain.exponentialRampToValueAtTime(0.0001, start + dur);
  osc.connect(gain);
  gain.connect(ctx.destination);
  osc.start(start);
  osc.stop(start + dur + 0.02);
}

/** Web Audio 合成「滴—嘟」双音警报，循环播放直到确认或静音（无需外部音频文件）。 */
function startSound() {
  if (!alert.soundOn || soundTimer) return;
  const AudioCtor = window.AudioContext || window.webkitAudioContext;
  if (!AudioCtor) return;
  try {
    if (!audioCtx) audioCtx = new AudioCtor();
    if (audioCtx.state === 'suspended') audioCtx.resume().catch(() => {});
  } catch (e) {
    return;
  }
  const once = () => {
    if (!alert.soundOn || !audioCtx) return;
    try {
      const t = audioCtx.currentTime + 0.02;
      playBeep(audioCtx, 880, t, 0.22, 0.22);
      playBeep(audioCtx, 660, t + 0.26, 0.28, 0.24);
    } catch (e) {
      // 忽略浏览器自动播放限制，等待用户交互解锁
    }
  };
  once();
  soundTimer = setInterval(once, 1400);
}

function stopSound() {
  if (soundTimer) {
    clearInterval(soundTimer);
    soundTimer = null;
  }
}

function startTitleFlash() {
  if (titleTimer) return;
  let on = false;
  titleTimer = setInterval(() => {
    on = !on;
    const n = alert.unhandled;
    document.title = on
      ? `⚠️ 紧急警报${n > 0 ? '(' + n + ')' : ''}！`
      : alert.titleBase;
  }, 900);
}

function stopTitleFlash() {
  if (titleTimer) {
    clearInterval(titleTimer);
    titleTimer = null;
  }
  document.title = alert.titleBase;
}

function syncTitle() {
  if (alert.unhandled > 0) startTitleFlash();
  else stopTitleFlash();
}

function desktopNotify(row) {
  if (!alert.notifyOn || typeof Notification === 'undefined' || Notification.permission !== 'granted') return;
  try {
    const title = row.kind === 'emergency'
      ? '🚨 紧急求助 · ' + (row.elderlyName || '老人')
      : '⚠️ 跌倒警报 · ' + (row.elderlyName || '老人');
    const n = new Notification(title, {
      body: (row.verifyResult || '紧急告警') + '｜' + (row.address || '未知住址') + '\n点击查看并处理',
      tag: 'warmvillage-alert-' + rowKey(row),
      requireInteraction: true
    });
    n.onclick = () => {
      window.focus();
      location.hash = '#/guardian';
      n.close();
    };
  } catch (e) {
    // 部分浏览器限制桌面通知，忽略
  }
}

/** 有新告警时：弹窗 + 声音 + 桌面通知 + 标题闪烁。 */
function raiseAlarm(row) {
  if (!row || seen.has(rowKey(row))) return;
  seen.add(rowKey(row));
  alert.queue.push(row);
  if (!alert.visible) showNext();
  startSound();
  desktopNotify(row);
  syncTitle();
}

function showNext() {
  if (!alert.queue.length) {
    alert.visible = false;
    alert.current = null;
    stopSound();
    syncTitle();
    return;
  }
  alert.current = alert.queue.shift();
  alert.visible = true;
}

/** 把急救工单映射成与跌倒告警一致的展示结构。 */
function mapTicket(t) {
  return {
    kind: 'emergency',
    id: t.id,
    ticketId: t.id,
    elderlyId: t.elderlyId,
    elderlyName: t.elderlyName || '',
    address: t.address || '',
    phone: t.phone || '',
    verifyResult: '紧急求助',
    status: t.status || '未闭环',
    message: t.triggerDesc || '紧急信号，请社区管理员立即核实处理',
    photoUrl: '',
    createdAt: t.createdAt
  };
}

function mapFall(f) {
  return Object.assign({ kind: 'fall' }, f);
}

/** 从后端拉取当前未处理告警（未闭环工单 + 待核实跌倒），用于角标列表与轮询兜底。 */
async function loadUnhandled(raiseNew) {
  try {
    const [fallsRes, ticketsRes] = await Promise.all([
      api.get('/guardian/fall-events', { onlyNew: 1 }).catch(() => ({ data: [] })),
      api.get('/guardian/emergency-tickets', { status: '未闭环' }).catch(() => ({ data: [] }))
    ]);
    const falls = (Array.isArray(fallsRes.data) ? fallsRes.data : [])
      .filter((row) => row.status === '待核实').map(mapFall);
    const tickets = (Array.isArray(ticketsRes.data) ? ticketsRes.data : []).map(mapTicket);
    const list = tickets.concat(falls);
    alert.list = list;
    if (!bootstrapped) {
      // 首次加载：仅把已有未处理事件记入 seen 并显示角标，不连弹历史警报
      list.forEach((row) => seen.add(rowKey(row)));
      bootstrapped = true;
    } else if (raiseNew) {
      // 后续轮询/重连：只对新出现的未处理事件弹窗响铃
      list.forEach((row) => raiseAlarm(row));
    }
    return list;
  } catch (e) {
    return [];
  }
}

async function loadSummary() {
  try {
    const res = await api.get('/guardian/alert-summary');
    const d = res.data || {};
    alert.connected = true;
    alert.unhandled = Number(d.unhandled || 0);
    if (alert.unhandled === 0 && !alert.queue.length) {
      stopSound();
      stopTitleFlash();
    } else {
      syncTitle();
    }
  } catch (e) {
    alert.connected = false;
  }
}

/** 收到后端实时推送（fall / emergency）统一入口。 */
function onPush(row) {
  if (!row) return;
  row.kind = row.kind || 'fall';
  alert.unhandled = Number(row.unhandled || (alert.unhandled + 1));
  alert.list = [row].concat(alert.list.filter((x) => rowKey(x) !== rowKey(row)));
  raiseAlarm(row);
}

function connectSse() {
  if (es) return;
  const base = process.env.NODE_ENV === 'production' ? serverContext + '/api' : '/api';
  try {
    es = new EventSource(base + '/guardian/alert-stream');
  } catch (e) {
    return;
  }
  es.addEventListener('ready', (e) => {
    alert.connected = true;
    try {
      const d = JSON.parse(e.data);
      alert.unhandled = Number(d.unhandled || 0);
    } catch (ignored) {}
    // 重连成功后补漏：把期间新增的未处理事件纳入提醒
    loadUnhandled(true);
    syncTitle();
  });
  es.addEventListener('fall', (e) => {
    try { onPush(JSON.parse(e.data)); } catch (ignored) {}
  });
  es.addEventListener('emergency', (e) => {
    try { onPush(JSON.parse(e.data)); } catch (ignored) {}
  });
  es.addEventListener('summary', (e) => {
    try {
      const d = JSON.parse(e.data);
      alert.unhandled = Number(d.unhandled || 0);
      if (alert.unhandled === 0) {
        alert.list = [];
        alert.queue = [];
        stopSound();
        stopTitleFlash();
      }
      syncTitle();
      loadUnhandled(false);
    } catch (ignored) {}
  });
  es.onerror = () => {
    alert.connected = false;
    // EventSource 会自动重连；重连期间轮询兜底
  };
}

/** 浏览器自动播放策略：首次用户交互解锁 AudioContext。 */
function unlockAudio() {
  if (unlocked) return;
  unlocked = true;
  const AudioCtor = window.AudioContext || window.webkitAudioContext;
  if (!AudioCtor) return;
  try {
    if (!audioCtx) audioCtx = new AudioCtor();
    if (audioCtx.state === 'suspended') audioCtx.resume().catch(() => {});
  } catch (e) {}
}

export function startAlert() {
  if (alert.started) return;
  alert.started = true;
  document.addEventListener('click', unlockAudio, { once: true });
  document.addEventListener('keydown', unlockAudio, { once: true });
  connectSse();
  loadUnhandled(true);
  loadSummary();
  // 轮询兜底：SSE 不可用时仍能第一时间发现新警报并同步角标
  pollTimer = setInterval(() => {
    loadSummary();
    loadUnhandled(true);
  }, 8000);
}

export function stopAlert() {
  alert.started = false;
  alert.connected = false;
  if (es) { es.close(); es = null; }
  if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
  stopSound();
  stopTitleFlash();
  alert.visible = false;
  alert.current = null;
  alert.queue = [];
  seen.clear();
  bootstrapped = false;
}

export function toggleSound() {
  alert.soundOn = !alert.soundOn;
  localStorage.setItem(SOUND_KEY, alert.soundOn ? '1' : '0');
  if (alert.soundOn) {
    unlockAudio();
    if (alert.visible || alert.queue.length) startSound();
  } else {
    stopSound();
  }
}

export async function requestNotify() {
  if (typeof Notification === 'undefined') return;
  try {
    const p = await Notification.requestPermission();
    alert.notifyOn = p === 'granted';
    localStorage.setItem(NOTIFY_KEY, alert.notifyOn ? '1' : '0');
  } catch (e) {}
}

export function toggleNotify() {
  if (alert.notifyOn) {
    alert.notifyOn = false;
    localStorage.setItem(NOTIFY_KEY, '0');
  } else {
    requestNotify();
  }
}

/** 关闭弹窗但保留角标/未处理状态（稍后处理）。 */
export function dismissAlarm() {
  showNext();
}

/**
 * 标记当前弹窗对应告警为已处理：
 *   - 跌倒核实事件：调 fall-events ack
 *   - 紧急求助工单：需在守护页核实/决策闭环，此处仅关闭弹窗并从本地列表移除，不做假 ack
 */
export async function ackAlarm(row) {
  if (!row) return;
  if (row.kind !== 'emergency') {
    try {
      await api.post('/guardian/fall-events', { action: 'ack', id: row.id, result: '管理端已查看处理' });
    } catch (e) {}
  }
  const key = rowKey(row);
  alert.list = alert.list.filter((x) => rowKey(x) !== key);
  seen.delete(key);
  alert.unhandled = Math.max(0, Math.min(alert.unhandled, alert.list.length));
  showNext();
  loadSummary();
}
