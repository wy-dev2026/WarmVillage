<template>
  <div class="sos-float" :class="{ open: panelOpen }">
    <button v-if="!panelOpen" class="sos-float-fab" type="button"
            aria-label="一键求助" @click="openPanel">
      <span class="sos-float-icon" aria-hidden="true">SOS</span>
      <span class="sos-float-label">求助</span>
    </button>

    <transition name="sos-float-panel">
      <div v-if="panelOpen" class="sos-float-panel">
        <button class="sos-float-close" type="button" aria-label="关闭" @click="closePanel">×</button>
        <div class="sos-float-head">
          <strong>一键求助</strong>
          <small>紧急情况，通知社区管理员</small>
        </div>

        <button v-if="!ticketId && !confirming" class="sos-float-btn" type="button" :disabled="sending" @click="askConfirm">
          {{ sending ? '正在发送求助…' : '我要求助' }}
        </button>

        <div v-else-if="ticketId" class="sos-progress">
          <div class="sos-progress-top">
            <span class="sos-progress-badge" :class="closed ? 'done' : 'waiting'">
              {{ closed ? '已处理完成' : '正在处理' }}
            </span>
            <span class="sos-progress-id">工单 #{{ ticketId }}</span>
          </div>
          <p class="sos-progress-time">求救时间 {{ sentAt }}</p>
          <p class="sos-progress-text">{{ progressText }}</p>
          <ol class="sos-steps">
            <li class="on"><span>1</span>求助已发出</li>
            <li class="on"><span>2</span>已通知社区管理员</li>
            <li :class="{ on: closed }"><span>3</span>{{ revoked ? '误报已撤销（留痕）' : (closed ? '管理员已核实并完成决策' : '等待社区管理员核实处理') }}</li>
          </ol>
        </div>

        <button v-if="ticketId && !confirming" class="sos-float-again" type="button" :disabled="sending" @click="askConfirm">
          {{ sending ? '正在发送…' : '情况紧急，再次求助' }}
        </button>

        <div v-if="confirming" class="sos-confirm">
          <p class="sos-confirm-title">确定要紧急求救吗？</p>
          <p class="sos-confirm-desc">点击后会立即通知社区管理员和网格员。没有紧急情况请点“我再想想”。</p>
          <button class="sos-confirm-ok" type="button" :disabled="sending" @click="onHelp">
            {{ sending ? '正在发送求助…' : '确定紧急求救' }}
          </button>
          <button class="sos-confirm-cancel" type="button" :disabled="sending" @click="confirming = false">我再想想</button>
        </div>

        <p v-if="result" class="sos-float-result" :class="{ error: !ok }">{{ result }}</p>
      </div>
    </transition>
  </div>
</template>

<script>
import api from '../api';
import { speak, sendHelp, fetchTicketStatus } from '../sos';

export default {
  data() {
    return {
      panelOpen: false,
      confirming: false,
      sending: false,
      result: '',
      ok: false,
      profile: {},
      ticketId: 0,
      sentAt: '',
      status: '',
      decision: '',
      closedAt: '',
      pollTimer: null
    };
  },
  computed: {
    closed() {
      return this.status === '已闭环' || this.status === '已关闭' || this.status === '已撤销';
    },
    revoked() {
      return this.status === '已撤销';
    },
    progressText() {
      if (this.revoked) {
        return '这条求助已被管理员按误报撤销，撤销原因会留痕记录。如确有危险请立刻再次求助或拨打 120。';
      }
      if (this.closed) {
        const when = this.closedAt ? String(this.closedAt).replace('T', ' ').slice(0, 16) : '';
        return '社区管理员已核实并完成决策' + (this.decision ? '（' + this.decision + '）' : '') + (when ? '，时间 ' + when : '') + '。如仍有危险请立刻拨打 120。';
      }
      return '社区管理员已收到求助，请保持电话畅通，不要走远。';
    }
  },
  async mounted() {
    try {
      const r = await api.get('/user/profile');
      this.profile = r.data || {};
    } catch (e) { /* 求助时会提示未找到档案 */ }
  },
  beforeUnmount() {
    this.stopPolling();
  },
  methods: {
    nowText() {
      const d = new Date();
      const p = n => (n < 10 ? '0' + n : '' + n);
      return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
    },
    openPanel() {
      this.panelOpen = true;
      this.result = '';
      this.confirming = false;
    },
    closePanel() {
      this.panelOpen = false;
      this.confirming = false;
      this.stopPolling();
    },
    // 与首页一致：先二次确认再真正发出求救，避免误触
    askConfirm() {
      this.confirming = true;
      this.result = '';
      this.ok = false;
    },
    async onHelp() {
      this.confirming = false;
      speak('正在通知社区管理员，请保持电话畅通。');
      this.sending = true;
      this.result = '';
      this.sentAt = '';
      const res = await sendHelp(this.profile);
      this.result = res.msg;
      this.ok = res.ok;
      if (res.ok) {
        this.ticketId = res.ticketId || 0;
        this.sentAt = this.nowText();
        this.status = '未闭环';
        this.decision = '';
        this.closedAt = '';
        speak(res.msg);
        this.startPolling();
      } else {
        speak('求助发送失败，请立即拨打社区电话。');
      }
      this.sending = false;
    },
    startPolling() {
      this.stopPolling();
      if (!this.ticketId) { return; }
      this.pollTimer = setInterval(this.refreshStatus, 5000);
      this.refreshStatus();
    },
    stopPolling() {
      if (this.pollTimer) { clearInterval(this.pollTimer); this.pollTimer = null; }
    },
    async refreshStatus() {
      if (!this.ticketId) { return; }
      const s = await fetchTicketStatus(this.ticketId);
      if (!s.found) { return; }
      const wasOpen = !this.closed;
      this.status = s.status;
      this.decision = s.decision;
      this.closedAt = s.closedAt;
      if (wasOpen && this.closed) {
        speak('社区已经处理你的求助，请放心。');
        this.ok = true;
        this.result = '社区已处理完成，工单已闭环。';
        this.stopPolling();
      }
    }
  }
};
</script>

<style scoped>
.sos-confirm { margin-top: 12px; padding: 14px; border-radius: 14px; background: #fdf3f1; border: 1px solid #f3d8d3; }
.sos-confirm-title { margin: 0; color: #8f322e; font-size: 16px; font-weight: 800; }
.sos-confirm-desc { margin: 6px 0 0; color: #7c5b56; font-size: 13px; line-height: 1.6; }
.sos-confirm-ok {
  width: 100%; min-height: 46px; margin-top: 12px; border: 0; border-radius: 12px;
  background: linear-gradient(120deg, #b9423e, #d76054); color: #fff; font-size: 16px; font-weight: 800; cursor: pointer;
}
.sos-confirm-cancel {
  width: 100%; min-height: 42px; margin-top: 8px; border: 0; border-radius: 12px;
  background: #f1f5f2; color: #4a6059; font-size: 14px; font-weight: 700; cursor: pointer;
}
.sos-confirm-ok:disabled, .sos-confirm-cancel:disabled { opacity: .7; cursor: wait; }
.sos-progress { margin-top: 4px; padding: 14px; border-radius: 14px; background: #f7faf8; border: 1px solid #e6efe9; }
.sos-progress-top { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.sos-progress-badge { padding: 4px 12px; border-radius: 999px; font-size: 13px; font-weight: 800; }
.sos-progress-badge.waiting { background: #fff2d9; color: #9b681c; }
.sos-progress-badge.done { background: #e3f4ec; color: #237a55; }
.sos-progress-id { color: #7b8781; font-size: 12px; font-weight: 700; }
.sos-progress-time { margin: 8px 0 0; color: #7b8781; font-size: 12px; font-weight: 650; }
.sos-progress-text { margin: 10px 0 0; color: #4a6059; font-size: 14px; line-height: 1.6; }
.sos-steps { list-style: none; margin: 12px 0 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.sos-steps li { display: flex; align-items: center; gap: 9px; color: #9aa8a1; font-size: 13px; font-weight: 600; }
.sos-steps li span {
  width: 21px; height: 21px; display: grid; place-items: center; border-radius: 50%;
  background: #e7eeea; color: #8d9a93; font-size: 12px; font-weight: 800;
}
.sos-steps li.on { color: #23624f; }
.sos-steps li.on span { background: #2c8a68; color: #fff; }
.sos-float-again {
  width: 100%; min-height: 46px; margin-top: 12px; border: 0; border-radius: 12px;
  background: #fdecea; color: #b4423e; font-size: 15px; font-weight: 800; cursor: pointer;
}
.sos-float-again:disabled { opacity: .65; cursor: wait; }
</style>
