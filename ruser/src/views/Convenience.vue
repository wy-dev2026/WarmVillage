<template>
  <div class="page cv-page">
    <header class="cv-hero">
      <span class="cv-kicker">社区公共服务</span>
      <h2 class="cv-title">便民信息</h2>
      <p class="cv-lead">社区通知公告（含停水停电）与便民电话一键查询拨打，支持大字体与语音朗读。</p>
    </header>

    <outage-banner :notices="notices" @focus-notices="focusNotices" />

    <div v-if="toast.text" class="cv-toast" :class="toast.type">{{ toast.text }}</div>

    <convenience-info
      ref="convenience"
      :notices="notices"
      :notices-loading="noticesLoading"
      :focus-sub="convenienceSub"
      @toast="showToast"
    />
  </div>
</template>

<script>
import api from '../api';
import ConvenienceInfo from '../components/ConvenienceInfo.vue';
import OutageBanner from '../components/OutageBanner.vue';

export default {
  name: 'ConveniencePage',
  components: { ConvenienceInfo, OutageBanner },
  data() {
    return {
      notices: [],
      noticesLoading: false,
      convenienceSub: 'notices',
      toast: { text: '', type: 'ok' }
    };
  },
  mounted() {
    this.loadNotices();
  },
  beforeUnmount() {
    clearTimeout(this._toastTimer);
  },
  methods: {
    showToast(text, type) {
      this.toast = { text, type: type || 'ok' };
      clearTimeout(this._toastTimer);
      this._toastTimer = setTimeout(() => { this.toast = { text: '', type: 'ok' }; }, 3600);
    },
    focusNotices() {
      this.convenienceSub = 'notices';
      this.$nextTick(() => {
        if (this.$refs.convenience) { this.$refs.convenience.switchSub('notices'); }
      });
    },
    async loadNotices() {
      this.noticesLoading = true;
      try {
        const res = await api.get('/notices');
        this.notices = res.data || [];
      } catch (e) {
        this.notices = [];
      } finally {
        this.noticesLoading = false;
      }
    }
  }
};
</script>

<style scoped>
.cv-hero {
  margin-bottom: 16px;
  padding: 22px 24px;
  border-radius: 18px;
  background: linear-gradient(125deg, #185e55, #318a74);
  color: #fff;
  box-shadow: 0 12px 28px rgba(32, 94, 80, 0.14);
}
.cv-kicker { display: block; font-size: 12px; font-weight: 750; letter-spacing: 2px; color: rgba(255, 255, 255, 0.76); }
.cv-title { margin: 6px 0 6px; font-size: 26px; line-height: 1.35; }
.cv-lead { margin: 0; font-size: 14px; line-height: 1.7; color: rgba(255, 255, 255, 0.88); }
.cv-toast {
  position: fixed; left: 50%; bottom: 28px; transform: translateX(-50%); z-index: 80;
  padding: 10px 20px; border-radius: 12px; font-size: 14px; font-weight: 650;
  box-shadow: 0 8px 24px rgba(20, 60, 45, 0.18);
}
.cv-toast.ok { background: #eaf7ee; color: #206744; border: 1px solid #c9e6d3; }
.cv-toast.err { background: #fff3f1; color: #a63f35; border: 1px solid #f1cbc5; }

@media (max-width: 640px) {
  .cv-hero { padding: 16px 15px; border-radius: 14px; }
  .cv-title { font-size: 22px; }
}
</style>
