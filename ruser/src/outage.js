export function noticeTime(str) {
  if (!str) { return 0; }
  const t = new Date(String(str).replace(/-/g, '/')).getTime();
  return isNaN(t) ? 0 : t;
}

export function fmtRemain(ms) {
  const sec = Math.max(0, Math.floor(ms / 1000));
  const d = Math.floor(sec / 86400);
  const h = Math.floor((sec % 86400) / 3600);
  const m = Math.floor((sec % 3600) / 60);
  if (d > 0) { return d + ' 天 ' + h + ' 小时'; }
  if (h > 0) { return h + ' 小时 ' + m + ' 分'; }
  if (m > 0) { return m + ' 分钟'; }
  return '不足 1 分钟';
}

export function activeOutageNotices(notices, now) {
  return (notices || []).filter(n => {
    if (!n || n.type !== '停水停电') { return false; }
    const start = noticeTime(n.effectiveStart || n.effective_start);
    const end = noticeTime(n.effectiveEnd || n.effective_end);
    if (start && now < start) { return false; }
    if (end && now > end) { return false; }
    return true;
  }).sort((a, b) => {
    const wa = a.level === '紧急' ? 0 : (a.pinned ? 1 : 2);
    const wb = b.level === '紧急' ? 0 : (b.pinned ? 1 : 2);
    if (wa !== wb) { return wa - wb; }
    const ea = noticeTime(a.effectiveEnd || a.effective_end) || 9e15;
    const eb = noticeTime(b.effectiveEnd || b.effective_end) || 9e15;
    return ea - eb;
  });
}

export function outageCountdown(notice, now) {
  if (!notice) { return ''; }
  const start = noticeTime(notice.effectiveStart || notice.effective_start);
  const end = noticeTime(notice.effectiveEnd || notice.effective_end);
  if (end) { return '距恢复还有 ' + fmtRemain(end - now); }
  if (start && now < start) { return '距开始还有 ' + fmtRemain(start - now); }
  return '请居民提前做好准备';
}
