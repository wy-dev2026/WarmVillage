import api from './api';

/** 浏览器中文朗读（长辈模式语音反馈） */
export function speak(text) {
  if (!window.speechSynthesis || !text) { return; }
  window.speechSynthesis.cancel();
  const utterance = new SpeechSynthesisUtterance(text);
  utterance.lang = 'zh-CN';
  utterance.rate = 0.86;
  window.speechSynthesis.speak(utterance);
}

/**
 * 发起一键求助：生成急救工单并通知社区管理员与网格员。
 * 供首页大按钮与全局悬浮小窗复用，避免重复实现。
 * @param {object} profile 当前用户资料（老人账号含 profile.elderly.id）
 * @returns {Promise<{ok:boolean, msg:string}>}
 */
export async function sendHelp(profile) {
  const elderly = (profile && profile.elderly) || {};
  if (!elderly.id) {
    return { ok: false, msg: '未找到您的老人档案，请联系社区网格员。' };
  }
  try {
    const res = await api.post('/guardian/emergency-tickets', { action: 'selfHelp', elderlyId: elderly.id });
    const raw = res.msg || '';
    const m = raw.match(/id=(\d+)/);
    return {
      ok: true,
      ticketId: m ? Number(m[1]) : 0,
      msg: '求助已发送，已通知社区管理员。请保持电话畅通。'
    };
  } catch (e) {
    return { ok: false, ticketId: 0, msg: e.message || '求助发送失败，请立即拨打社区电话。' };
  }
}

/**
 * 查询某张急救工单的处理进度，供前端轮询展示闭环状态。
 * @returns {Promise<{found:boolean, status:string, decision:string, closedAt:string}>}
 */
export async function fetchTicketStatus(ticketId) {
  if (!ticketId) { return { found: false, status: '', decision: '', closedAt: '' }; }
  try {
    const res = await api.get('/guardian/emergency-tickets');
    const list = res.data || [];
    const hit = list.find(t => Number(t.id) === Number(ticketId));
    if (!hit) { return { found: false, status: '', decision: '', closedAt: '' }; }
    return {
      found: true,
      status: hit.status || '',
      decision: hit.decision || hit.familyDecision || '',
      closedAt: hit.closedAt || ''
    };
  } catch (e) {
    return { found: false, status: '', decision: '', closedAt: '' };
  }
}
