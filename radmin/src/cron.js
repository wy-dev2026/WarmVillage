/**
 * Quartz Cron 表达式 → 自然语言（适老化展示）。
 * 支持 6/7 段：秒 分 时 日 月 周 [年]
 * 支持：每天/每周几/每周一至周五/每月几号/每年几月几号；
 *       固定时分、小时列表、分钟列表、小时范围（如 7,12,18 或 8-10）。
 * 解析不了的复杂表达式原样返回，避免给老人错误信息。
 *
 * 示例：
 *   0 0 9 1 * ?          → 每月 1 号 上午 09:00
 *   0 0 8 * * ?          → 每天 早上 08:00
 *   0 0 10 ? * MON,WED,FRI → 每周一、三、五 10:00
 *   0 0 7,12,18 * * ?    → 每天 07:00、12:00、18:00
 */

const WEEK_ORDER = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
const WEEK_CN = { MON: '一', TUE: '二', WED: '三', THU: '四', FRI: '五', SAT: '六', SUN: '日' };
// Quartz 数字周：1=周日 ... 7=周六
const WEEK_NUM = { '1': '日', '2': '一', '3': '二', '4': '三', '5': '四', '6': '五', '7': '六' };

function pad(n) { return n < 10 ? '0' + n : '' + n; }

function isFixed(v) { return /^\d+$/.test(v); }
function isWild(v) { return v === '*' || v === '?'; }

function periodOf(hour) {
  if (hour < 6) return '凌晨';
  if (hour < 9) return '早上';
  if (hour < 12) return '上午';
  if (hour < 14) return '中午';
  if (hour < 18) return '下午';
  return '晚上';
}

/** 单个周字段 → 中文（失败返回 null） */
function weekToken(tok) {
  const up = String(tok || '').trim().toUpperCase();
  if (WEEK_CN[up]) return WEEK_CN[up];
  if (/^[1-7]$/.test(up)) return WEEK_NUM[up];
  return null;
}

/** 周字段 → 中文片段（null=不限周，__unknown__=不支持） */
function weekText(week) {
  const w = String(week || '').trim();
  if (isWild(w)) return null;
  // 区间：MON-FRI / 1-5
  const range = w.match(/^([A-Za-z]{3}|\d)\s*-\s*([A-Za-z]{3}|\d)$/);
  if (range) {
    const a = weekToken(range[1]);
    const b = weekToken(range[2]);
    if (!a || !b) return '__unknown__';
    return '周' + a + '至周' + b;
  }
  // 列表：MON,WED,FRI / 2,4,6
  if (w.indexOf(',') >= 0) {
    const tokens = w.split(',').map(x => weekToken(x));
    if (tokens.some(x => !x)) return '__unknown__';
    return '周' + tokens.join('、');
  }
  const single = weekToken(w);
  return single ? ('周' + single) : '__unknown__';
}

/** 时/分组合 → 若干 HH:mm（失败返回 null） */
function timeList(minSpec, hourSpec) {
  // 固定时 + 固定分
  if (isFixed(hourSpec) && isFixed(minSpec)) {
    return [{ h: parseInt(hourSpec, 10), m: parseInt(minSpec, 10) }];
  }
  // 小时列表（分钟固定）：0 0 7,12,18 * * ?
  if (isFixed(minSpec) && /^\d+(,\d+)+$/.test(hourSpec)) {
    const hours = hourSpec.split(',').map(Number);
    if (hours.some(h => h < 0 || h > 23)) return null;
    return hours.map(h => ({ h, m: parseInt(minSpec, 10) }));
  }
  // 小时范围（分钟固定）：0 0 8-10 * * ?（逐小时）
  if (isFixed(minSpec) && /^\d+-\d+$/.test(hourSpec)) {
    const [a, b] = hourSpec.split('-').map(Number);
    if (a < 0 || b > 23 || a > b || b - a > 12) return null;
    const list = [];
    for (let h = a; h <= b; h++) list.push({ h, m: parseInt(minSpec, 10) });
    return list;
  }
  // 固定时 + 分钟列表：0 0,30 8 * * ?
  if (isFixed(hourSpec) && /^\d+(,\d+)+$/.test(minSpec)) {
    const mins = minSpec.split(',').map(Number);
    if (mins.some(m => m < 0 || m > 59)) return null;
    return mins.map(m => ({ h: parseInt(hourSpec, 10), m }));
  }
  return null;
}

export function cronToText(expr) {
  if (!expr || typeof expr !== 'string') return '';
  const parts = expr.trim().split(/\s+/);
  if (parts.length < 6) return expr; // 非标准 Quartz，原样返回
  const [, min, hour, day, month, week] = parts;

  // 时间部分
  const times = timeList(min, hour);
  if (!times) return expr;
  const single = times.length === 1;
  const timeText = times.map(t => pad(t.h) + ':' + pad(t.m)).join('、');

  // 频率部分
  const wk = weekText(week);
  if (wk === '__unknown__') return expr;

  let freq = '';
  let prefix = '';
  if (wk) {
    // 周维度优先
    freq = '每' + wk;
    if (single) prefix = periodOf(times[0].h);
  } else if (isFixed(day) && isWild(month)) {
    freq = `每月 ${day} 号`;
    if (single) prefix = periodOf(times[0].h);
  } else if (isFixed(day) && isFixed(month)) {
    freq = `每年 ${month} 月 ${day} 号`;
    if (single) prefix = periodOf(times[0].h);
  } else if (/^\d+-\d+$/.test(day) && isWild(month)) {
    const [a, b] = day.split('-');
    freq = `每月 ${a}-${b} 号`;
    if (single) prefix = periodOf(times[0].h);
  } else if (/^\d+(,\d+)+$/.test(day) && isWild(month)) {
    freq = `每月 ${day.split(',').join('、')} 号`;
    if (single) prefix = periodOf(times[0].h);
  } else if (isWild(day) && isWild(month)) {
    freq = '每天';
    if (single) prefix = periodOf(times[0].h);
  } else {
    return expr; // 太复杂，原样返回
  }

  return `${freq} ${prefix ? prefix + ' ' : ''}${timeText}`.trim();
}
