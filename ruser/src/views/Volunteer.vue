<template>
  <div class="page volunteer-page">
    <h2 class="page-title">志愿服务</h2>
    <p class="muted intro">参与社区公益服务，记录时长，经管理员认证后可生成志愿服务证明。</p>

    <div v-if="loading" class="card">正在加载…</div>

    <template v-else-if="!registered">
      <div class="card reg-card">
        <h3>注册成为志愿者</h3>
        <div class="field">
          <label>姓名</label>
          <input v-model="form.name" class="input" maxlength="50" placeholder="请输入真实姓名" />
        </div>
        <div class="field">
          <label>联系电话</label>
          <input v-model="form.phone" class="input" maxlength="20" placeholder="请输入联系电话" />
        </div>
        <div class="field">
          <label>服务技能（选填）</label>
          <input v-model="form.skill" class="input" maxlength="200" placeholder="如：陪伴读报、理发、助洁，多个用逗号分隔" />
        </div>
        <button class="btn" :disabled="saving" @click="register">{{ saving ? '提交中…' : '注册' }}</button>
      </div>
    </template>

    <template v-else>
      <div class="card hero">
        <div class="hero-main">
          <h3>{{ profile.name }}，感谢您的公益付出</h3>
          <p class="muted">联系电话 {{ profile.phone }} · 服务技能 {{ profile.skill || '暂未填写' }}</p>
        </div>
        <div class="hours">
          <b>{{ formatHours(profile.total_hours) }}</b>
          <span>已认证时长（小时）</span>
        </div>
      </div>

      <div class="tabs">
        <button :class="['tab', { on: tab === 'records' }]" @click="goTab('records')">服务记录</button>
        <button :class="['tab', { on: tab === 'certs' }]" @click="goTab('certs')">我的证书</button>
      </div>

      <div v-if="tab === 'records'" class="card">
        <h3>提交服务记录</h3>
        <div class="form-grid">
          <div class="field">
            <label>服务内容</label>
            <input v-model="record.title" class="input" maxlength="120" placeholder="如：上门陪伴读报" />
          </div>
          <div class="field">
            <label>服务日期</label>
            <input v-model="record.serviceDate" class="input" type="date" />
          </div>
          <div class="field">
            <label>服务时长（小时）</label>
            <input v-model.number="record.hours" class="input" type="number" min="0.5" max="1000" step="0.5" />
          </div>
          <div class="field full">
            <label>服务小结（选填）</label>
            <textarea v-model="record.content" class="select" maxlength="500" rows="3" placeholder="简要描述服务情况"></textarea>
          </div>
        </div>
        <button class="btn" :disabled="saving" @click="submitRecord">{{ saving ? '提交中…' : '提交记录' }}</button>

        <h3 class="section-title">我的记录</h3>
        <div v-if="!records.length" class="empty">暂无服务记录，提交后可等待管理员认证。</div>
        <div v-else class="list">
          <article v-for="r in records" :key="r.id" class="item">
            <div class="between">
              <strong>{{ r.title }}</strong>
              <span :class="['badge', statusClass(r.status)]">{{ r.status }}</span>
            </div>
            <div class="muted meta">
              <span>{{ r.service_date || '—' }}</span>
              <span>{{ formatHours(r.hours) }} 小时</span>
              <span v-if="r.verifier">认证人：{{ r.verifier }}</span>
            </div>
            <p v-if="r.content" class="content">{{ r.content }}</p>
            <p v-if="r.verify_note" class="muted">认证说明：{{ r.verify_note }}</p>
          </article>
        </div>
      </div>

      <div v-else class="card">
        <div class="between">
          <h3>我的证书</h3>
          <button class="btn" :disabled="saving" @click="generateCert">{{ saving ? '生成中…' : '生成证书' }}</button>
        </div>
        <div v-if="!certs.length" class="empty">暂无证书，服务时长认证后可生成。</div>
        <div v-else class="list">
          <article v-for="c in certs" :key="c.id" class="item">
            <div class="between">
              <strong>{{ c.title }}</strong>
              <button v-if="c.file_path" class="btn plain small" @click="open(c)">查看 / 打印</button>
            </div>
            <div class="muted meta">
              <span>{{ c.cert_no }}</span>
              <span>{{ formatHours(c.hours) }} 小时</span>
              <span>{{ c.issue_date }}</span>
            </div>
          </article>
        </div>
      </div>
    </template>
  </div>
</template>

<script>
import api, { serverContext } from '../api';

export default {
  data() {
    return {
      loading: true,
      saving: false,
      registered: false,
      profile: {},
      records: [],
      certs: [],
      form: { name: '', phone: '', skill: '' },
      record: { title: '', serviceDate: '', hours: 1, content: '' }
    };
  },
  computed: {
    tab() { return this.$route.query.tab === 'certs' ? 'certs' : 'records'; }
  },
  mounted() {
    const d = new Date();
    this.record.serviceDate = d.toISOString().slice(0, 10);
    this.load();
  },
  methods: {
    goTab(t) { this.$router.replace({ query: { ...this.$route.query, tab: t } }); },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/volunteer', { type: 'profile' });
        const data = res.data || {};
        this.registered = !!data.registered;
        if (this.registered) {
          this.profile = data.profile || {};
          this.form.name = this.profile.name || '';
          this.form.phone = this.profile.phone || '';
          this.form.skill = this.profile.skill || '';
          await this.loadLists();
        }
      } catch (e) {
        this.toast(e.message);
      } finally {
        this.loading = false;
      }
    },
    async loadLists() {
      const [r, c] = await Promise.all([
        api.get('/volunteer', { type: 'records' }).catch(() => ({ data: {} })),
        api.get('/volunteer', { type: 'certs' }).catch(() => ({ data: {} }))
      ]);
      this.records = (r.data && r.data.list) || [];
      this.certs = (c.data && c.data.list) || [];
    },
    async register() {
      if (!this.form.name.trim() || !this.form.phone.trim()) {
        this.toast('请填写姓名与联系电话');
        return;
      }
      this.saving = true;
      try {
        await api.post('/volunteer', { action: 'register', ...this.form });
        this.toast('注册成功');
        await this.load();
      } catch (e) { this.toast(e.message); } finally { this.saving = false; }
    },
    async submitRecord() {
      if (!this.record.title.trim() || !(this.record.hours > 0)) {
        this.toast('请填写服务内容与时长');
        return;
      }
      this.saving = true;
      try {
        await api.post('/volunteer', { action: 'record', ...this.record });
        this.toast('记录已提交，等待管理员认证');
        this.record.title = '';
        this.record.content = '';
        await this.loadLists();
      } catch (e) { this.toast(e.message); } finally { this.saving = false; }
    },
    async generateCert() {
      this.saving = true;
      try {
        await api.post('/certificates', { title: '志愿服务证明' });
        this.toast('证书已生成');
        await this.loadLists();
      } catch (e) { this.toast(e.message); } finally { this.saving = false; }
    },
    open(c) { window.open((serverContext || '') + c.file_path, '_blank'); },
    formatHours(v) { return Number(v || 0).toFixed(1).replace(/\.0$/, ''); },
    statusClass(s) {
      return s === '已认证' ? 'ok' : (s === '已驳回' ? 'no' : 'wait');
    },
    toast(msg) { window.alert(msg); }
  }
};
</script>

<style scoped>
.intro { margin-top: -10px; }
.reg-card h3, .hero h3, .card h3 { margin: 0 0 14px; font-size: 20px; }
.field label { display: block; margin-bottom: 6px; font-weight: 700; font-size: 15px; }
.hero { display: flex; justify-content: space-between; align-items: center; gap: 20px; flex-wrap: wrap; }
.hours { text-align: center; min-width: 150px; }
.hours b { display: block; font-size: 40px; line-height: 1.1; color: #217667; }
.hours span { font-size: 13px; color: #718079; }
.tabs { display: flex; gap: 10px; margin-bottom: 16px; }
.tab {
  min-height: 44px; padding: 0 22px; border: 1px solid #d8e2dd; border-radius: 12px;
  background: #fff; color: #24332f; font-weight: 700; cursor: pointer;
}
.tab.on { background: #217667; border-color: #217667; color: #fff; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 18px; }
.form-grid .full { grid-column: 1 / -1; }
.section-title { margin-top: 26px !important; }
.list { display: grid; gap: 12px; }
.item { padding: 14px 16px; border: 1px solid #e5ece8; border-radius: 14px; background: #fbfdfc; }
.meta { display: flex; gap: 16px; flex-wrap: wrap; margin-top: 6px; font-size: 14px; }
.content { margin: 8px 0 0; font-size: 15px; }
.empty { padding: 26px; text-align: center; color: #718079; background: #f8faf9; border-radius: 12px; }
.badge { padding: 3px 10px; border-radius: 999px; font-size: 13px; font-weight: 700; }
.badge.wait { background: #fff3df; color: #a55b13; }
.badge.ok { background: #e4f4ea; color: #1d7a4d; }
.badge.no { background: #fdeaea; color: #b23b3b; }
.btn.small { min-height: 34px; padding: 0 14px; font-size: 14px; }
@media (max-width: 720px) { .form-grid { grid-template-columns: 1fr; } }
</style>
