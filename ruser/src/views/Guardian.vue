<template>
  <div class="page g-page">
    <div class="g-head">
      <h2 class="page-title">平安守护</h2>
      <p class="muted">每日电话问安，异常自动升级，急救由社区管理员统一核实与决策</p>
    </div>

    <div v-if="isFamilyUser" class="g-family-notice">
      <span class="g-family-notice-badge">通知</span>
      <div>
        <strong>您收到一条平安守护通知</strong>
        <p>{{ familyNoticeText }}</p>
        <small v-if="pendingTotal > 0">当前有 {{ pendingTotal }} 项事项，社区管理员正在核实处理中。</small>
      </div>
    </div>

    <section v-if="!loadError && elders.length" class="g-safety-hero" :class="{ attention: needsAttention }">
      <div class="g-safety-main">
        <div class="g-safety-seal" aria-hidden="true">
          <svg viewBox="0 0 48 56" fill="none">
            <path d="M24 3 43 10v15c0 13-8 22-19 28C13 47 5 38 5 25V10L24 3Z" stroke="currentColor" stroke-width="3" stroke-linejoin="round" />
            <path v-if="!needsAttention" d="m15 27 6 6 13-14" stroke="currentColor" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round" />
            <template v-else>
              <path d="M24 16v14" stroke="currentColor" stroke-width="3.5" stroke-linecap="round" />
              <circle cx="24" cy="38" r="2" fill="currentColor" />
            </template>
          </svg>
        </div>
        <div class="g-status-copy">
          <span class="g-safety-kicker">今日平安状态 · 社区管理员跟进</span>
          <h3>{{ statusTitle }}</h3>
          <p>{{ statusText }}</p>
        </div>
      </div>
      <div v-if="!isFamilyUser" class="g-safety-actions">
        <button
          v-if="isElderUser"
          class="g-safe-button"
          :class="safeButtonClass"
          type="button"
          :disabled="reporting || safeRecognizing || safeReported"
          @pointerdown.prevent="startSafeVoice"
          @pointerup.prevent="finishSafeVoice"
          @pointercancel.prevent="cancelSafeVoice"
          @contextmenu.prevent
        >
          <span class="g-safe-check">{{ safeRecording ? '●' : (safeReported && safeReportStatus === '紧急' ? '!' : '✓') }}</span>
          <span>
            <strong>{{ safeButtonTitle }}</strong>
            <small>{{ safeButtonSub }}</small>
          </span>
        </button>
        <span v-if="safeTip" class="g-safe-tip" role="status">{{ safeTip }}</span>
        <button class="g-contact" type="button" @click="contactGrid">联系网格员</button>
      </div>
    </section>

    <div class="g-care-note">
      <strong>每日问安</strong>
      <span>按 1 表示平安</span>
      <span>按 2 表示需要求助</span>
      <span>语音报平安：喘不上气/起不来床/胸口疼等高危词直接紧急，头晕/乏力/有点累等进关注，其余正常；“无回应”只来自外呼未接</span>
      <span>跌倒检测 10 秒确认期间报平安不生效，需先按“我没事”取消跌倒提醒</span>
      <span>异常会通知社区管理员与网格员，系统不会自动拨打 120</span>
    </div>

    <div v-if="loadError" class="card guardian-error">
      <p class="muted" style="margin:0 0 14px;color:#a83d38">加载失败：{{ loadError }}</p>
      <button class="btn" type="button" @click="load">重新加载</button>
    </div>

    <template v-else>
      <div v-if="elders.length === 0" class="card muted">
        暂未找到与您手机号关联的老人档案。请联系社区网格员核对手机号。
      </div>

      <div v-for="e in elders" :key="e.id" class="g-elder-group">
        <section class="g-person">
          <span class="g-avatar">{{ (e.name || '老').slice(0, 1) }}</span>
          <div class="g-elder-info">
            <span class="g-name">{{ e.name }}</span>
            <span class="muted">{{ e.address || '地址未登记' }}</span>
          </div>
        </section>

        <div class="g-sections">
          <section class="card g-section today-section">
            <div class="g-section-head">
              <h3 class="g-sec-title">今日问安</h3>
              <span v-if="todayCalls(e).length" class="g-section-count">{{ todayCalls(e).length }} 次记录</span>
            </div>
            <div v-if="todayCalls(e).length === 0" class="today-empty">
              <span class="today-empty-icon" aria-hidden="true">
                <svg viewBox="0 0 48 48" fill="none">
                  <path d="M14 7h20a4 4 0 0 1 4 4v26a4 4 0 0 1-4 4H14a4 4 0 0 1-4-4V11a4 4 0 0 1 4-4Z" stroke="currentColor" stroke-width="2.5" />
                  <path d="M19 12h10M20 34h8" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" />
                  <path d="m18 24 4 4 8-9" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </span>
              <strong>等待今日问安</strong>
              <p>问安电话接通后，记录会显示在这里</p>
            </div>
            <div v-else class="call-today">
              <div v-for="(c, idx) in todayCalls(e)" :key="idx" class="call-row">
                <span class="call-time">{{ fmtTime(c.startTime) }}</span>
                <span class="tag" :class="answered(c) ? 'ok' : 'warn'">{{ answered(c) ? '已接通' : '未接' }}</span>
                <span v-if="isSafeReportCall(c)" class="call-key">语音报平安</span>
                <span v-else-if="keyLabel(c.dtmfKey)" class="call-key">按键 {{ c.dtmfKey }} · {{ keyLabel(c.dtmfKey) }}</span>
                <span class="tag" :class="statusClass(c.judgedStatus)">{{ c.judgedStatus || '待判定' }}</span>
                <span v-if="c.asrText" class="muted call-asr">{{ c.asrText }}</span>
              </div>
            </div>
          </section>

          <section class="card g-section ledger-section tone-red">
            <div class="g-section-head">
              <h3 class="g-sec-title">近 7 天台账</h3>
              <span class="g-section-count">每日问安记录</span>
            </div>
            <div class="ledger-table">
              <div class="ledger-row ledger-head">
                <span>日期</span><span>应呼</span><span>接通</span><span>未接</span><span>最高判定</span>
              </div>
              <div v-for="(r, i) in weekRows(e)" :key="i" class="ledger-row" :class="{ today: r.isToday }">
                <span>{{ r.date }}</span>
                <span>{{ r.total }}</span>
                <span :class="{ hit: r.answered > 0 }">{{ r.answered > 0 ? '✓ ' + r.answered : '0' }}</span>
                <span :class="{ miss: r.missed > 0 }">{{ r.missed > 0 ? r.missed : '0' }}</span>
                <span class="tag" :class="statusClass(r.top)">{{ r.top || '—' }}</span>
              </div>
            </div>
          </section>

          <details class="card g-records">
            <summary>
              <span class="g-record-heading">
                <strong>异常与处置记录</strong>
                <small>告警 {{ e.events.length }} 条 · 急救工单 {{ e.tickets.length }} 个</small>
              </span>
              <span class="g-record-count" :class="{ attention: pendingEvents(e).length + openTickets(e).length > 0 }">
                {{ pendingEvents(e).length + openTickets(e).length > 0 ? (pendingEvents(e).length + openTickets(e).length) + ' 项待处理' : '暂无待处理事项' }}
              </span>
              <span class="g-record-open-text">展开查看</span>
              <span class="g-record-close-text">收起</span>
              <span class="g-record-chevron" aria-hidden="true"></span>
            </summary>
            <div class="g-record-content">
              <p class="g-record-intro">这里保留异常处理过程，默认收起；需要查看详情或处理事项时再展开。</p>

          <section class="g-section g-record-group event-section tone-blue">
            <div class="g-section-head">
              <div class="g-section-title-wrap">
                <h3 class="g-sec-title">告警事件</h3>
                <span class="g-sec-badge info">过程跟进</span>
                <span class="g-sec-desc">社区管理员会跟进核实并确认安全</span>
              </div>
              <span class="g-section-count">已处理 {{ handledEvents(e).length }} 条 · 待跟进 {{ pendingEvents(e).length }} 条</span>
            </div>
            <p v-if="e.events.length === 0" class="muted empty-inline">暂无告警事件</p>
            <div v-for="ev in e.events" :key="ev.id" class="item g-event-item">
              <div class="title-line">L{{ ev.level }} · {{ ev.triggerCondition }}</div>
              <span class="tag g-item-status" :class="tagOf(ev.status)">{{ ev.status }}</span>
              <div class="g-actions">
                <button v-if="isElderUser" class="btn green" :disabled="!canConfirm(ev)" @click="confirm(e, ev)">确认安全</button>
                <TtsButton :text="'老人' + e.name + '有' + ev.triggerCondition + '，当前状态' + ev.status" :elderly-id="e.id" />
              </div>
              <p class="muted g-meta">
                链路 {{ ev.chainId }} · {{ ev.path }} 链 · 回执期限 {{ fmtDateTime(ev.deadline) || '—' }}
              </p>
            </div>
          </section>

          <section class="g-section g-record-group ticket-section tone-red">
            <div class="g-section-head">
              <div class="g-section-title-wrap">
                <h3 class="g-sec-title">急救工单</h3>
                <span class="g-sec-badge danger">高危专属</span>
                <span class="g-sec-desc">真出了急事，社区管理员核实后决定送不送医院</span>
              </div>
              <span class="g-section-count">共 {{ e.tickets.length }} 单</span>
            </div>
            <p v-if="e.tickets.length === 0" class="muted empty-inline">暂无急救工单</p>
            <div v-for="t in e.tickets" :key="t.id" class="item g-ticket-item">
              <div class="title-line">{{ t.triggerDesc }}</div>
              <span class="tag g-item-status" :class="ticketTagClass(t)">{{ t.status }}</span>
              <p class="muted g-meta">求救时间 {{ fmtDateTime(t.createdAt) || '—' }} · {{ ticketStateText(t) }}</p>
              <div class="ticket-foot">
                <span class="ticket-decision" :class="{ closed: ticketClosed(t) }">{{ t.decision || '未决策' }}</span>
                <button class="g-view" type="button" @click="toggleTicket(t.id)">{{ openTicketId === t.id ? '收起' : '查看' }}</button>
              </div>
              <div v-if="openTicketId === t.id" class="ticket-detail">
                <span>求救时间：{{ fmtDateTime(t.createdAt) || '—' }}</span>
                <span>通知社区管理员：{{ fmtDateTime(t.notifyGridTime) || '—' }}</span>
                <span>管理员核实：{{ t.gridVerify || '待核实' }}<template v-if="t.gridVerifyTime">（{{ fmtDateTime(t.gridVerifyTime) }}）</template></span>
                <span>决策结果：{{ t.decision || '未决策' }}<template v-if="t.decisionBy">（{{ t.decisionBy }} · {{ t.decisionMethod }}）</template></span>
                <span v-if="t.closedAt">闭环时间：{{ fmtDateTime(t.closedAt) }}</span>
                <span v-if="t.revokeRequestBy && !t.revoked">撤销申请：{{ t.revokeRequestBy }}（{{ fmtDateTime(t.revokeRequestTime) }}）· {{ t.revokeRequestReason }} · 待管理员复核，记录保留不删除</span>
                <span v-if="t.revoked">撤销原因：{{ t.revokeReason }}（{{ t.revokeBy }} · {{ fmtDateTime(t.revokeTime) }}，记录留痕不删除）</span>
                <button v-if="isFamilyUser && !ticketClosed(t) && !t.revokeRequestBy" class="g-view" type="button" @click="requestRevoke(t)">现场核实为误报，申请撤销</button>
              </div>
            </div>
          </section>
            </div>
          </details>
        </div>
      </div>
      <FallDemo v-if="isElderUser && elders.length" class="g-fall-demo" />
    </template>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';
import { fallStore } from '../fall';
import { createRecorder } from '../voice';
import TtsButton from '../components/TtsButton.vue';
import FallDemo from '../components/FallDemo.vue';

export default {
  components: { TtsButton, FallDemo },
  data() {
    return {
      elders: [], loadError: '', reporting: false, openTicketId: null, refreshTimer: null,
      safeRecording: false, safeRecognizing: false, safePressing: false, safeTip: '', safeRecorder: null
    };
  },
  computed: {
    // 跌倒模拟只给老人本人使用，家属与普通居民不显示
    isElderUser() {
      return !!(store.user && store.user.role === 'ELDER');
    },
    isFamilyUser() {
      return !!(store.user && store.user.role === 'FAMILY');
    },
    primarySafeCall() {
      const e = this.primaryElder;
      if (!e) return null;
      const list = this.todayCalls(e).filter(c => this.isSafeReportCall(c));
      return list.length ? list[0] : null;
    },
    safeReported() {
      return !!this.primarySafeCall;
    },
    safeReportStatus() {
      return this.primarySafeCall ? (this.primarySafeCall.judgedStatus || '正常') : '';
    },
    fallAlerting() {
      return fallStore.running;
    },
    safeButtonClass() {
      const cls = [];
      if (this.safeRecording) cls.push('recording');
      if (this.safeReported) {
        if (this.safeReportStatus === '紧急') cls.push('status-emergency');
        else if (this.safeReportStatus === '关注') cls.push('status-attention');
        else cls.push('status-normal');
      }
      return cls;
    },
    safeButtonTitle() {
      if (this.safeRecognizing) return '正在识别…';
      if (this.reporting) return '正在提交…';
      if (this.safeRecording) return '正在聆听…松开提交';
      if (this.fallAlerting) return '跌倒确认进行中';
      if (this.safeReported) {
        if (this.safeReportStatus === '关注') return '已通知家属';
        if (this.safeReportStatus === '紧急') return '已通知网格员';
        return '今日已报平安';
      }
      return '按住说话报平安';
    },
    safeButtonSub() {
      if (this.safeRecognizing) return '正在把您说的话转成文字';
      if (this.reporting) return 'AI 正在判断正常 / 关注 / 紧急';
      if (this.safeRecording) return '请说出今天的身体状况，松开后自动提交';
      if (this.fallAlerting) return '请先在跌倒提醒里确认“我没事”或求助，确认期间报平安不生效';
      if (this.safeReported) {
        if (this.safeReportStatus === '关注') return 'AI 判定关注，已进入异常核实链，社区会尽快跟进';
        if (this.safeReportStatus === '紧急') return 'AI 判定紧急，已生成急救工单并转播，系统不会自动拨 120';
        return '社区管理员已经能看到您的平安状态';
      }
      return '按住说出身体情况，松手提交（AI 三档判读）';
    },
    familyNoticeText() {
      if (!this.elders.length) return '关联老人档案后，平安守护异常会由社区管理员统一核实处理，并在这里向您发送通知。';
      if (this.pendingTotal > 0) return '社区管理员已收到守护通知并正在核实处理，处理结果会同步在这里显示；您无需进行核实、回执或送医决策。';
      return '平安守护异常与求助均由社区管理员统一核实处理；您只接收通知，无需进行任何决策。';
    },
    primaryElder() {
      return this.elders.length ? this.elders[0] : null;
    },
    allEvents() {
      const list = [];
      this.elders.forEach(e => list.push(...(e.events || [])));
      return list.sort((a, b) => String(b.createdAt || '').localeCompare(String(a.createdAt || '')));
    },
    todayCallList() {
      const list = [];
      this.elders.forEach(e => list.push(...this.todayCalls(e)));
      return list;
    },
    todayAbnormalCount() {
      return this.todayCallList.filter(c => ['关注', '无回应', '紧急'].includes(c.judgedStatus)).length;
    },
    pendingTotal() {
      return this.elders.reduce((n, e) => n + this.pendingEvents(e).length + this.openTickets(e).length, 0);
    },
    needsAttention() {
      return this.pendingTotal > 0 || this.todayAbnormalCount > 0;
    },
    statusTitle() {
      if (!this.elders.length) return '等待关联老人档案';
      if (this.pendingTotal > 0) {
        return this.isFamilyUser ? ('有 ' + this.pendingTotal + ' 项事项由社区管理员处理中')
          : ('有 ' + this.pendingTotal + ' 项守护事项待处理');
      }
      if (this.todayAbnormalCount > 0) return '今日有异常记录，请关注';
      if (this.primaryElder && this.reportedToday(this.primaryElder)) return '今天已报平安';
      return '今天一切正常';
    },
    statusText() {
      if (!this.elders.length) return '关联老人档案后，即可查看每日问安与异常处理进度。';
      if (this.pendingTotal > 0) {
        return this.isFamilyUser ? '社区管理员正在核实处理，处理结果会同步通知您，您无需进行任何操作。'
          : '社区管理员正在跟进相关事项，请在下方查看处理进度。';
      }
      const latest = this.allEvents[0];
      if (latest && latest.status === '已关闭') {
        return this.dayLabel(latest.createdAt) + ' ' + this.fmtTime(latest.createdAt) + ' 有一次' + latest.triggerCondition
          + '，已核实处理，不用牵挂。今天还没有新的待处理异常。';
      }
      const answeredCall = this.todayCallList.find(c => this.answered(c));
      if (answeredCall) return '今天 ' + this.fmtTime(answeredCall.startTime) + ' 的问安已确认平安，社区可以同步看到。';
      return '今日暂无异常记录。每日电话问安与跌倒检测会持续守护您的安全。';
    }
  },
  created() {
    this.safeRecorder = createRecorder({
      onTip: (text) => { this.safeTip = text; },
      onAutoStop: () => { this.finishSafeVoice(); }
    });
  },
  async mounted() {
    await this.load();
    // 定时刷新：求救工单被网格员闭环后，老人和家属无需手动刷新即可看到结果
    this.refreshTimer = setInterval(() => { this.load(); }, 30000);
  },
  beforeUnmount() {
    if (this.refreshTimer) { clearInterval(this.refreshTimer); this.refreshTimer = null; }
    if (this.safeRecorder) {
      if (this.safeRecording || this.safeRecorder.isRecording()) { this.safeRecorder.cancel(); }
    }
  },
  methods: {
    tagOf(status) {
      if (status === '已关闭') return 'ok';
      if (status === '已升级') return 'info';
      if (status === '已过期') return 'danger';
      return 'warn';
    },
    pad(n) { return n < 10 ? '0' + n : '' + n; },
    dateStr(d) { return d.getFullYear() + '-' + this.pad(d.getMonth() + 1) + '-' + this.pad(d.getDate()); },
    weekdayCN(d) { return ['日', '一', '二', '三', '四', '五', '六'][d.getDay()]; },
    fmtTime(s) { return s ? String(s).slice(11, 16) : ''; },
    fmtDateTime(s) { return s ? String(s).replace('T', ' ').slice(0, 16) : ''; },
    dayLabel(s) {
      if (!s) return '最近';
      const day = String(s).slice(0, 10);
      const yesterday = new Date(); yesterday.setDate(yesterday.getDate() - 1);
      if (day === this.dateStr(new Date())) return '今天';
      if (day === this.dateStr(yesterday)) return '昨天';
      const parts = day.split('-');
      return Number(parts[1]) + '月' + Number(parts[2]) + '日';
    },
    answered(c) { return c && (c.answerType === '语音' || c.answerType === '按键'); },
    keyLabel(k) { return k === '1' ? '我没事' : (k === '2' ? '求助' : ''); },
    statusClass(s) { return ({ '正常': 'ok', '紧急': 'danger', '关注': 'warn', '无回应': 'warn' })[s] || ''; },
    severity(s) { const m = { '紧急': 4, '关注': 1, '无回应': 2, '正常': 0, '待判定': -1 }; return m[s] !== undefined ? m[s] : -1; },
    ticketClosed(t) { return t.status === '已闭环' || t.status === '已关闭' || t.status === '已撤销'; },
    ticketRevoked(t) { return t.status === '已撤销' || t.revoked === 1; },
    ticketTagClass(t) { return this.ticketRevoked(t) ? 'info' : (this.ticketClosed(t) ? 'ok' : 'danger'); },
    ticketStateText(t) {
      if (this.ticketRevoked(t)) return '误报已撤销（现场申请 + 管理员复核），记录留痕不删除';
      if (!this.ticketClosed(t) && t.revokeRequestBy) return '已提交现场核实撤销申请，待社区管理员复核';
      return this.ticketClosed(t) ? '管理员已处理完成，工单已闭环' : '等待社区管理员核实处理';
    },
    /** 未关闭的事件都可回执（路径 B 只到「已通知」，同样允许确认安全）。 */
    canConfirm(ev) { return ['待通知', '已通知', '待回执'].includes(ev.status); },
    handledEvents(e) { return (e.events || []).filter(ev => ev.status === '已关闭'); },
    pendingEvents(e) { return (e.events || []).filter(ev => !['已关闭', '已升级'].includes(ev.status)); },
    openTickets(e) { return (e.tickets || []).filter(t => !this.ticketClosed(t)); },
    isSafeReportCall(c) {
      if (!c) return false;
      return String(c.callNo || '').startsWith('SAFE-')
        || String(c.asrText || '').indexOf('主动报平安') >= 0;
    },
    reportedToday(e) {
      if (!e) return false;
      return this.todayCalls(e).some(c => this.isSafeReportCall(c));
    },
    todayCalls(e) {
      const today = this.dateStr(new Date());
      return (e.calls || []).filter(c => c.startTime && c.startTime.slice(0, 10) === today);
    },
    weekRows(e) {
      const rows = [];
      for (let i = 6; i >= 0; i--) {
        const d = new Date(); d.setDate(d.getDate() - i);
        const ds = this.dateStr(d);
        const dayCalls = (e.calls || []).filter(c => c.startTime && c.startTime.slice(0, 10) === ds);
        const answered = dayCalls.filter(c => this.answered(c)).length;
        let top = '', topSev = -2;
        for (const c of dayCalls) {
          const sev = this.severity(c.judgedStatus);
          if (sev > topSev) { topSev = sev; top = c.judgedStatus || ''; }
        }
        rows.push({ date: ds.slice(5) + ' 周' + this.weekdayCN(d), total: dayCalls.length, answered, missed: dayCalls.length - answered, top, isToday: i === 0 });
      }
      return rows;
    },
    toggleTicket(id) {
      this.openTicketId = this.openTicketId === id ? null : id;
    },
    contactGrid() {
      const elder = this.primaryElder || {};
      if (elder.gridPhone) {
        window.location.href = 'tel:' + elder.gridPhone;
        return;
      }
      alert('网格员电话尚未登记，您可以使用一键求助通知社区管理员。');
    },
    async startSafeVoice(ev) {
      if (fallStore.running) {
        this.safeTip = '跌倒检测正在 10 秒确认中，报平安操作不生效；请先按跌倒提醒里的“我没事”取消或“立即求助”。';
        return;
      }
      if (!this.primaryElder || this.safeReported || this.reporting || this.safeRecognizing || this.safeRecording) {
        return;
      }
      if (ev && ev.currentTarget && ev.currentTarget.setPointerCapture) {
        try { ev.currentTarget.setPointerCapture(ev.pointerId); } catch (e) { /* 忽略指针捕获异常 */ }
      }
      this.safePressing = true;
      this.safeRecording = true;
      this.safeTip = '正在打开麦克风…';
      try {
        await this.safeRecorder.start();
      } catch (err) {
        this.safePressing = false;
        this.safeRecording = false;
        this.safeTip = (err && err.message) || '无法使用麦克风，请检查浏览器权限';
        return;
      }
      if (!this.safePressing) {
        // 麦克风打开过程中已经松手：放弃本次录音
        this.safeRecorder.cancel();
        this.safeRecording = false;
        this.safeTip = '按住时间太短，请按住按钮说出身体状况';
        return;
      }
      this.safeTip = '正在聆听，松开后自动提交（最长 15 秒）';
    },
    async finishSafeVoice() {
      if (!this.safeRecording) return;
      this.safePressing = false;
      if (fallStore.running) {
        this.safeRecording = false;
        if (this.safeRecorder && this.safeRecorder.isRecording()) { this.safeRecorder.cancel(); }
        this.safeTip = '跌倒检测确认中，本次报平安不生效；请先处理跌倒提醒。';
        return;
      }
      if (!this.safeRecorder || !this.safeRecorder.isRecording()) {
        // 仍在等待麦克风授权，由 startSafeVoice 在授权完成后统一清理
        return;
      }
      this.safeRecording = false;
      this.safeRecognizing = true;
      this.safeTip = '正在识别您的语音…';
      let text = '';
      try {
        text = await this.safeRecorder.stop();
      } catch (err) {
        this.safeRecognizing = false;
        this.safeTip = (err && err.message) || '语音识别失败，请再试一次';
        return;
      }
      if (!text) {
        this.safeRecognizing = false;
        return;
      }
      try {
        await this.submitSafeReport(text);
      } finally {
        this.safeRecognizing = false;
      }
    },
    cancelSafeVoice() {
      this.safePressing = false;
      if (!this.safeRecording) return;
      this.safeRecording = false;
      this.safeTip = '已取消本次语音报平安';
      if (this.safeRecorder && this.safeRecorder.isRecording()) { this.safeRecorder.cancel(); }
    },
    async submitSafeReport(text) {
      if (!this.primaryElder || this.reporting) return;
      if (fallStore.running) {
        this.safeTip = '跌倒检测确认中，本次报平安未提交；请先处理跌倒提醒。';
        return;
      }
      this.reporting = true;
      this.safeTip = '正在提交给 AI 判读…';
      try {
        const res = await api.post('/guardian/calls', {
          action: 'reportSafe', elderlyId: this.primaryElder.id, text
        });
        this.safeTip = '';
        alert((res.data && res.data.message) || res.msg || '已提交');
        await this.load();
      } catch (err) {
        this.safeTip = '';
        alert('报平安失败：' + (err.message || '网络异常'));
      } finally {
        this.reporting = false;
      }
    },
    async load() {
      this.loadError = '';
      let d = {};
      try {
        const p = await api.get('/user/profile');
        d = p.data || {};
      } catch (e) {
        this.loadError = e.message || '网络异常，请检查网络后重试';
        this.elders = [];
        return;
      }
      const list = d.linkedElderly && d.linkedElderly.length ? d.linkedElderly : (d.elderly ? [d.elderly] : []);
      const elders = [];
      for (const e of list) {
        const [ev, tk, cl] = await Promise.all([
          api.get('/guardian/events', { elderlyId: e.id }).catch(() => ({ data: [] })),
          api.get('/guardian/emergency-tickets', { elderlyId: e.id }).catch(() => ({ data: [] })),
          api.get('/guardian/calls', { elderlyId: e.id }).catch(() => ({ data: [] }))
        ]);
        elders.push({ ...e, events: ev.data || [], tickets: tk.data || [], calls: cl.data || [] });
      }
      this.elders = elders;
    },
    async requestRevoke(t) {
      const reason = window.prompt('请填写现场核实情况和误报撤销原因（提交后由社区管理员复核，记录留痕不删除）：');
      if (reason === null) return;
      if (!reason.trim()) {
        alert('请填写现场核实情况和撤销原因');
        return;
      }
      try {
        const res = await api.post('/guardian/emergency-tickets',
          { action: 'requestRevoke', id: t.id, reason: reason.trim() });
        alert(res.msg);
        await this.load();
      } catch (err) {
        alert('提交撤销申请失败：' + (err.message || '网络异常'));
      }
    },
    async confirm(e, ev) {
      try {
        const res = await api.post('/guardian/response/confirm',
          { eventId: ev.id, result: '确认安全（居民端）' });
        alert(res.msg);
        await this.load();
      } catch (err) {
        alert('操作失败：' + (err.message || '网络异常'));
      }
    }
  }
};
</script>

<style scoped>
.g-head { margin-bottom: 20px; }
.g-head .page-title { margin: 0; font-size: 30px; }
.g-head .muted { margin: 7px 0 0; font-size: 14px; }

.g-safety-hero { display: flex; align-items: center; justify-content: space-between; gap: 34px; min-height: 190px; margin-bottom: 16px; padding: 28px 32px; border: 0; border-radius: 24px; background: radial-gradient(circle at 12% 10%, rgba(255,255,255,.12), transparent 32%), linear-gradient(125deg, #1e6352, #2d8068); color: #fff; box-shadow: 0 14px 34px rgba(31, 91, 73, .18); }
.g-safety-hero.attention { background: radial-gradient(circle at 12% 10%, rgba(255,255,255,.12), transparent 32%), linear-gradient(125deg, #216b57, #358a6d); box-shadow: 0 14px 34px rgba(31, 91, 73, .18); }
.g-safety-main { display: flex; align-items: center; gap: 20px; min-width: 0; }
.g-safety-seal { width: 72px; height: 72px; flex: 0 0 auto; display: grid; place-items: center; border-radius: 50%; background: rgba(255,255,255,.13); color: #fff; }
.g-safety-seal svg { width: 40px; height: 48px; }
.g-safety-hero.attention .g-safety-seal { color: #fff; }
.g-status-copy { min-width: 0; }
.g-safety-kicker { color: rgba(255,255,255,.74); font-size: 13px; font-weight: 700; letter-spacing: .5px; }
.g-status-copy h3 { margin: 5px 0 0; color: #fff; font-size: 32px; line-height: 1.3; }
.g-safety-hero.attention .g-status-copy h3 { color: #fff; }
.g-status-copy p { max-width: 650px; margin: 9px 0 0; color: rgba(255,255,255,.82); font-size: 15px; line-height: 1.7; }
.g-safety-actions { flex: 0 0 auto; display: flex; flex-direction: column; gap: 9px; }
.g-safe-button { min-width: 248px; min-height: 82px; display: flex; align-items: center; justify-content: center; gap: 12px; padding: 12px 22px; border: 1px solid rgba(255,255,255,.25); border-radius: 16px; background: linear-gradient(120deg, #2f8f68, #43a67b); color: #fff; cursor: pointer; box-shadow: 0 8px 20px rgba(14, 53, 41, .22); text-align: left; touch-action: none; user-select: none; -webkit-user-select: none; }
.g-safe-button.recording { background: linear-gradient(120deg, #b9423e, #d76054); border-color: rgba(255,255,255,.55); }
.g-safe-button.status-attention:disabled { background: linear-gradient(120deg, #c07a1f, #dda044); color: #fff; }
.g-safe-button.status-emergency:disabled { background: linear-gradient(120deg, #b9423e, #d76054); color: #fff; }
.g-safe-tip { display: block; padding: 7px 11px; border-radius: 10px; background: rgba(0,0,0,.2); color: #fff; font-size: 13px; line-height: 1.5; text-align: center; }
.g-safe-button:hover:not(:disabled) { transform: translateY(-1px); background: linear-gradient(120deg, #2a8460, #399b71); box-shadow: 0 11px 24px rgba(14, 53, 41, .28); }
.g-safe-button:disabled { background: #75a991; color: #fff; cursor: default; box-shadow: none; }
.g-safe-check { width: 35px; height: 35px; flex: 0 0 auto; display: grid; place-items: center; border-radius: 50%; background: rgba(255,255,255,.18); color: #fff; font-size: 23px; font-weight: 800; }
.g-safe-button strong { display: block; font-size: 22px; line-height: 1.35; }
.g-safe-button small { display: block; margin-top: 3px; color: rgba(255,255,255,.84); font-size: 14px; }
.g-family-notice { display: flex; gap: 12px; align-items: flex-start; margin-bottom: 16px; padding: 14px 16px; border-radius: 14px; background: #eef6fb; border: 1px solid #bdd9ec; color: #26485f; }
.g-family-notice-badge { flex: none; display: inline-flex; align-items: center; justify-content: center; min-width: 44px; height: 28px; padding: 0 10px; border-radius: 999px; background: #4c82aa; color: #fff; font-size: 13px; font-weight: 700; }
.g-family-notice strong { display: block; font-size: 15px; margin-bottom: 4px; }
.g-family-notice p { margin: 0; font-size: 14px; line-height: 1.6; }
.g-family-notice small { display: block; margin-top: 4px; color: #52718a; font-size: 12px; }
.g-contact { min-height: 40px; padding: 0 14px; border: 1px solid #5d8fb2; border-radius: 10px; background: #4c82aa; color: #fff; font-size: 15px; font-weight: 700; cursor: pointer; }
.g-contact:hover { background: #3d739a; color: #fff; }
.g-care-note { display: flex; align-items: center; flex-wrap: wrap; gap: 10px 16px; margin: 0 3px 24px; color: #819087; font-size: 12px; line-height: 1.6; }
.g-care-note strong { color: #477161; font-size: 13px; }
.g-care-note span { padding-left: 16px; border-left: 1px solid #dce4df; }

.g-elder-group + .g-elder-group { margin-top: 32px; }
.g-person { display: flex; align-items: center; gap: 12px; margin: 0 2px 16px; padding: 0; }
.g-avatar { width: 44px; height: 44px; flex: 0 0 auto; display: grid; place-items: center; border-radius: 50%; background: #e4f0ea; color: #2b725b; font-size: 19px; font-weight: 800; }
.g-elder-info { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.g-name { font-size: 20px; font-weight: 800; color: #263d34; line-height: 1.3; }
.g-sections { display: grid; grid-template-columns: minmax(280px, .85fr) minmax(0, 1.35fr); gap: 20px; align-items: stretch; }
.g-section { margin-bottom: 0; padding: 22px; border-color: #e7ede9; border-radius: 18px; background: #fff; box-shadow: 0 5px 18px rgba(33, 61, 49, .04); }
.today-section { display: flex; flex-direction: column; border-color: #dfeae4; background: #f6faf8; box-shadow: none; }
.g-records { grid-column: 1 / -1; }
.g-section-head { display: flex; align-items: center; justify-content: space-between; gap: 14px; margin-bottom: 16px; }
.g-sec-title { display: flex; align-items: center; gap: 9px; margin: 0; font-size: 17px; font-weight: 800; color: #263c34; }
.g-sec-title::before { content: ""; width: 7px; height: 7px; flex: 0 0 auto; border-radius: 2px; background: #2c8673; }
.tone-red .g-sec-title::before { background: #bf6561; }
.tone-blue .g-sec-title::before { background: #638eaa; }
.g-section-title-wrap { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; }
.g-sec-badge { display: inline-flex; padding: 3px 8px; border-radius: 6px; font-size: 11px; font-weight: 750; white-space: nowrap; }
.g-sec-badge.info { background: #eaf2f7; color: #527d98; }
.g-sec-badge.danger { background: #fde9e7; color: #b84e49; }
.g-sec-desc { flex: 1 1 220px; min-width: 0; color: #8a9690; font-size: 12px; font-weight: 400; line-height: 1.6; }
.g-section-count { color: #839089; font-size: 13px; white-space: nowrap; }
.g-records { margin-bottom: 0; padding: 0; overflow: hidden; border-color: #e7edea; background: #fafcfb; box-shadow: none; }
.g-records summary { display: flex; align-items: center; gap: 12px; padding: 18px 21px; list-style: none; cursor: pointer; user-select: none; }
.g-records summary::-webkit-details-marker { display: none; }
.g-record-heading { display: flex; flex-direction: column; gap: 4px; margin-right: auto; }
.g-record-heading strong { color: #56675f; font-size: 15px; }
.g-record-heading small { color: #939e98; font-size: 12px; }
.g-record-count { padding: 3px 9px; border-radius: 999px; background: #edf2ef; color: #7b8b83; font-size: 12px; white-space: nowrap; }
.g-record-count.attention { background: #fff0df; color: #a66a2b; }
.g-record-open-text, .g-record-close-text { color: #87958e; font-size: 12px; white-space: nowrap; }
.g-record-close-text { display: none; }
.g-records[open] .g-record-open-text { display: none; }
.g-records[open] .g-record-close-text { display: inline; }
.g-record-chevron { width: 7px; height: 7px; border-right: 1.5px solid #829188; border-bottom: 1.5px solid #829188; transform: rotate(45deg) translateY(-2px); transition: transform .18s; }
.g-records[open] .g-record-chevron { transform: rotate(225deg) translate(-2px, -2px); }
.g-record-content { padding: 0 21px 14px; border-top: 1px solid #edf1ef; }
.g-record-intro { margin: 0 -21px; padding: 10px 21px; background: #f5f8f6; color: #8a9690; font-size: 12px; line-height: 1.6; }
.g-record-group { padding: 15px 0; border: 0; border-radius: 0; background: transparent; box-shadow: none; }
.g-record-group + .g-record-group { border-top: 1px solid #e8eeea; }
.g-record-group .g-section-head { margin-bottom: 8px; }
.g-record-group .g-sec-title { font-size: 15px; }
.g-record-group .empty-inline { padding: 10px 0; }
.empty-inline { margin: 8px 0 4px; padding: 22px 0; text-align: center; }

.today-empty { flex: 1; min-height: 250px; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 24px 10px; text-align: center; }
.today-empty-icon { width: 72px; height: 72px; display: grid; place-items: center; margin-bottom: 18px; border-radius: 50%; background: #fff; color: #4c8a72; box-shadow: 0 8px 22px rgba(40, 91, 70, .08); }
.today-empty-icon svg { width: 38px; height: 38px; }
.today-empty strong { color: #426a59; font-size: 18px; font-weight: 750; }
.today-empty p { max-width: 230px; margin: 10px 0 0; color: #89988f; font-size: 13px; line-height: 1.7; }
.call-today { display: grid; gap: 10px; }
.call-time { font-weight: 750; color: #30483f; }
.call-asr { flex: 1 1 100%; }
.g-section .ledger-row { grid-template-columns: 1.35fr .75fr .75fr .75fr 1.2fr; padding: 12px 10px; font-size: 13px; }
.g-section .ledger-row .tag { justify-self: start; min-width: 64px; justify-content: center; }
.ledger-section .ledger-table { border: 0; border-radius: 0; }
.ledger-section .ledger-head { border-radius: 8px; background: #f3f6f4; }
.ledger-section .ledger-row.today { background: #eef7f2; }

.g-section .item { padding: 17px 0; border-bottom: 1px solid #edf2ef; }
.g-section .item:first-of-type { padding-top: 5px; }
.g-section .item:last-child { border-bottom: 0; padding-bottom: 0; }
.title-line { color: #2c3e36; font-size: 16px; font-weight: 750; line-height: 1.65; }
.g-item-status { margin-top: 9px; }
.g-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin-top: 13px; }
.g-actions .btn { min-height: 40px; padding: 0 17px; font-size: 14px; border-radius: 9px; }
.g-record-group .title-line { color: #56675f; font-size: 14px; font-weight: 650; }
.g-record-group .g-actions { margin-top: 10px; }
.g-record-group .g-actions .btn { min-height: 36px; padding: 0 14px; font-size: 13px; }
.g-record-group .g-meta { color: #8a9690; }
.g-fall-demo { margin-top: 20px; }
.g-meta { margin: 12px 0 0; font-size: 12.5px; line-height: 1.7; }
.ticket-foot { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 16px; }
.ticket-decision { display: inline-flex; padding: 4px 10px; border-radius: 5px; background: #fff5df; color: #a87927; font-size: 12px; font-weight: 700; }
.ticket-decision.closed { background: #e9f5ee; color: #34745b; }
.g-view { min-height: 32px; padding: 0 13px; border: 1px solid #e2e9e5; border-radius: 7px; background: #fff; color: #60756b; font-size: 12px; cursor: pointer; }
.g-view:hover { border-color: #90b3a4; color: #286b57; }
.ticket-detail { display: grid; gap: 7px; margin-top: 14px; padding: 13px 15px; border-radius: 10px; background: #f7faf8; color: #687b72; font-size: 13px; line-height: 1.6; }

@media (max-width: 980px) {
  .g-sections { grid-template-columns: minmax(0, 1fr); }
  .g-records { grid-column: auto; }
  .today-empty { min-height: 190px; }
}

@media (max-width: 700px) {
  .g-safety-hero { align-items: stretch; flex-direction: column; gap: 22px; min-height: 0; padding: 24px 20px; }
  .g-safety-main { align-items: center; gap: 14px; }
  .g-safety-seal { width: 54px; height: 54px; border-radius: 50%; }
  .g-safety-seal svg { width: 31px; height: 38px; }
  .g-status-copy h3 { font-size: 25px; }
  .g-safety-actions { width: 100%; }
  .g-safe-button { width: 100%; min-width: 0; }
  .g-contact { width: 100%; }
  .g-care-note { align-items: flex-start; flex-direction: column; gap: 5px; margin: 0 3px 20px; }
  .g-care-note span { padding-left: 0; border-left: 0; }
  .g-section { padding: 19px 17px; }
  .g-person { padding: 0; }
  .g-record-group { padding: 15px 0; }
  .g-records summary { flex-wrap: wrap; padding: 16px; gap: 9px; }
  .g-record-heading { flex: 1 1 180px; }
  .g-record-content { padding: 0 16px 12px; }
  .g-record-intro { margin: 0 -16px; padding: 10px 16px; }
  .g-section-head { align-items: flex-start; }
  .g-section-count { white-space: normal; text-align: right; line-height: 1.5; }
  .g-section .ledger-row { grid-template-columns: 1.3fr .65fr 1fr; padding: 11px 8px; font-size: 12px; }
  .ledger-section .ledger-row span:nth-child(2), .ledger-section .ledger-row span:nth-child(3) { display: none; }
  .g-section .ledger-row .tag { min-width: 0; padding: 3px 7px; font-size: 11px; }
  .today-empty p { line-height: 1.7; }
}
.elder-mode .g-name { font-size: 27px; }
.elder-mode .g-sec-title { font-size: 22px; }
.elder-mode .g-status-copy h3 { font-size: 32px; }
.elder-mode .g-status-copy p { font-size: 18px; }
.elder-mode .g-safety-kicker { font-size: 15px; }
.elder-mode .g-safe-button { min-height: 94px; }
.elder-mode .g-safe-button strong { font-size: 26px; }
.elder-mode .g-safe-button small { font-size: 16px; }
.elder-mode .g-contact { min-height: 48px; font-size: 18px; }
.elder-mode .g-section .ledger-row { font-size: 16px; }
.elder-mode .call-row, .elder-mode .title-line { font-size: 18px; }
.elder-mode .g-meta, .elder-mode .ticket-detail { font-size: 16px; }
/* 急救工单：核实回填与决策入口 */
.ticket-act { margin-top: 10px; padding-top: 10px; border-top: 1px dashed #e8d8d5; }
.ticket-act-title { margin: 8px 0 6px; font-size: 13px; font-weight: 700; color: #8a5a54; }
.verify-chips { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 8px; }
.chip {
  padding: 6px 12px; border: 1px solid #e6d5d1; border-radius: 999px;
  background: #fdf6f5; color: #8b4a44; font-size: 13px; font-weight: 650; cursor: pointer;
}
.chip:hover { background: #fbecea; }
.verify-row { display: flex; gap: 8px; align-items: center; }
.verify-row .input { flex: 1; min-height: 44px; }
.decide-row { display: flex; gap: 10px; margin-top: 6px; }
.decide-row .btn { flex: 1; }
.ticket-msg { margin: 8px 0 0; color: #b4423e; font-size: 13px; font-weight: 650; }
.ticket-hint { margin: 6px 0 0; color: #8a7f74; font-size: 12.5px; }
</style>
