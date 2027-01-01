<template>
  <div
    v-if="notice"
    class="ob-banner"
    role="button"
    tabindex="0"
    @click="goConvenience"
    @keyup.enter="goConvenience"
  >
    <span class="ob-tag">紧急</span>
    <div class="ob-main">
      <b>{{ notice.title }}</b>
      <span>
        <template v-if="notice.area">影响范围：{{ notice.area }} · </template>{{ countdown }}
      </span>
    </div>
    <span class="ob-go">查看详情 →</span>
  </div>
</template>

<script>
import api from '../api';
import { activeOutageNotices, outageCountdown } from '../outage';

export default {
  name: 'OutageBanner',
  props: {
    notices: { type: Array, default: null }
  },
  data() {
    return { own: [], now: Date.now() };
  },
  computed: {
    list() { return this.notices !== null ? this.notices : this.own; },
    notice() { return activeOutageNotices(this.list, this.now)[0] || null; },
    countdown() { return outageCountdown(this.notice, this.now); }
  },
  mounted() {
    if (this.notices === null) { this.load(); }
    this._timer = setInterval(() => { this.now = Date.now(); }, 1000);
  },
  beforeUnmount() {
    clearInterval(this._timer);
  },
  methods: {
    async load() {
      try {
        const res = await api.get('/notices');
        this.own = res.data || [];
      } catch (e) {
        this.own = [];
      }
    },
    goConvenience() {
      if (this.$route && this.$route.path === '/convenience') {
        this.$emit('focus-notices');
        return;
      }
      this.$router.push('/convenience');
    }
  }
};
</script>

<style scoped>
.ob-banner {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  padding: 12px 16px;
  border-radius: 14px;
  border: 1px solid #f0b3aa;
  background: linear-gradient(135deg, #fff3f0 0%, #fff9f5 100%);
  box-shadow: 0 5px 16px rgba(190, 55, 40, 0.12);
  cursor: pointer;
  transition: box-shadow 0.16s ease, transform 0.16s ease;
}
.ob-banner:hover { box-shadow: 0 7px 20px rgba(190, 55, 40, 0.18); transform: translateY(-1px); }
.ob-banner:focus-visible { outline: 3px solid rgba(217, 56, 47, 0.35); outline-offset: 2px; }
.ob-tag {
  flex: 0 0 auto;
  padding: 4px 10px;
  border-radius: 8px;
  background: #d9382f;
  color: #fff;
  font-size: 13px;
  font-weight: 800;
  letter-spacing: 1px;
  animation: obAlertPulse 1.8s ease-in-out infinite;
}
@keyframes obAlertPulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(217, 56, 47, 0.45); }
  50% { box-shadow: 0 0 0 7px rgba(217, 56, 47, 0); }
}
.ob-main { flex: 1 1 auto; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.ob-main b { font-size: 15.5px; color: #8f2119; line-height: 1.45; }
.ob-main span { font-size: 12.5px; color: #99685f; font-weight: 600; line-height: 1.5; }
.ob-go { flex: 0 0 auto; font-size: 13px; font-weight: 700; color: #b3261c; white-space: nowrap; }

@media (max-width: 640px) {
  .ob-banner { flex-wrap: wrap; gap: 8px; padding: 10px 12px; }
  .ob-main { flex-basis: calc(100% - 68px); }
  .ob-go { margin-left: auto; }
}
</style>
