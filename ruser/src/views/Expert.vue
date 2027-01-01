<template>
  <div class="page expert-page">
    <div v-if="loading" class="ex-loading">正在加载能人工作台…</div>

    <template v-else-if="expert">
      <header class="ex-hero">
        <div class="ex-hero-main">
          <span class="ex-kicker">社区能人工作台 · 居民点单 / 社区派单 / 能人接单</span>
          <h2>{{ expert.name }}，欢迎接单</h2>
          <p class="ex-intro">{{ expert.intro || '热心邻里，发挥所长，帮街坊邻居解决日常难事。' }}</p>
          <div class="ex-tags">
            <span class="ex-tag phone">电话 {{ expert.phone || '—' }}</span>
            <span v-if="expert.service_area" class="ex-tag">服务区域 {{ expert.service_area }}</span>
            <span class="ex-tag on">{{ expert.status }}</span>
          </div>
        </div>
        <div class="ex-hero-side">
          <div class="ex-skills-title">我的技能</div>
          <div class="ex-skills">
            <span v-for="s in expert.skillList || []" :key="s" class="ex-skill">{{ s }}</span>
          </div>
          <p class="ex-skill-hint">仅展示与您技能匹配的求助，按技能接单</p>
        </div>
      </header>

      <div v-if="toast.text" class="ex-toast" :class="toast.type">{{ toast.text }}</div>

      <div class="ex-stats">
        <div class="ex-stat"><b>{{ stats.poolCount }}</b><span>可接求助</span></div>
        <div class="ex-stat"><b>{{ stats.serving }}</b><span>服务中</span></div>
        <div class="ex-stat"><b>{{ stats.toConfirm }}</b><span>待居民确认</span></div>
        <div class="ex-stat"><b>{{ stats.done }}</b><span>累计完成</span></div>
        <div class="ex-stat"><b>{{ formatHours(stats.publicHours) }} 小时</b><span>公益时长</span></div>
      </div>

      <section class="card ex-section">
        <div class="between ex-sec-head">
          <div>
            <span class="ex-kicker-green">待接单池</span>
            <h3>可接求助（按我的技能匹配）</h3>
          </div>
          <button class="btn plain ex-refresh" @click="load">刷新</button>
        </div>
        <div v-if="!pool.length" class="ex-empty">
          <span>单</span>
          <p>暂时没有与您技能匹配的待接求助，稍后再来看看吧。</p>
        </div>
        <div v-else class="ex-pool-grid">
          <article v-for="r in pool" :key="r.id" class="ex-card" :class="{ overdue: isOverdue(r) }">
            <div class="ex-card-head">
              <div class="ex-card-title">
                <span class="ex-cat" :class="'cat-' + catIndex(r.category)">{{ r.category }}</span>
                <strong>{{ r.title }}</strong>
              </div>
              <span class="ex-count" :class="{ danger: isOverdue(r) }">
                {{ isOverdue(r) ? '已超时 · 待管理员派单' : '接单剩余 ' + countdownOf(r) }}
              </span>
            </div>
            <p v-if="r.content" class="ex-content">{{ r.content }}</p>
            <div class="ex-meta">
              <span>求助人：{{ r.requester_name }}<template v-if="r.proxy_type && r.proxy_type !== '本人'">（{{ r.proxy_type }}）</template></span>
              <span v-if="r.address">地点：{{ r.address }}</span>
              <span v-if="r.preferred_time">期望时间：{{ r.preferred_time }}</span>
              <span>审核通过：{{ r.approved_at }}</span>
            </div>
            <div class="ex-card-foot">
              <span class="ex-contact" v-if="r.contact_phone">联系电话：{{ r.contact_phone }}</span>
              <span v-else></span>
              <button type="button" class="btn ex-accept-btn" :disabled="acceptingId === r.id" @click="accept(r)">
                {{ acceptingId === r.id ? '接单中…' : '立即接单' }}
              </button>
            </div>
          </article>
        </div>
      </section>

      <section class="card ex-section">
        <div class="between ex-sec-head">
          <div>
            <span class="ex-kicker-green">我的服务</span>
            <h3>已接手的求助 <small class="ex-avg">居民平均评分 {{ stats.avgRating ? stats.avgRating + ' 分' : '暂无' }}</small></h3>
          </div>
          <div class="ex-filters">
            <button v-for="f in mineFilters" :key="f" type="button" class="ex-filter"
                    :class="{ on: mineFilter === f }" @click="mineFilter = f">{{ f }}</button>
          </div>
        </div>
        <div v-if="!filteredMine.length" class="ex-empty">
          <span>服</span>
          <p>暂时没有{{ mineFilter === '全部' ? '' : mineFilter }}的服务记录。接单后会显示在这里。</p>
        </div>
        <div v-else class="ex-mine-list">
          <article v-for="r in filteredMine" :key="r.id" class="ex-mine-card">
            <div class="ex-card-head">
              <div class="ex-card-title">
                <span class="ex-cat" :class="'cat-' + catIndex(r.category)">{{ r.category }}</span>
                <strong>{{ r.title }}</strong>
              </div>
              <span class="tag" :class="mineTag(r.status)">{{ r.status }}</span>
            </div>
            <p v-if="r.content" class="ex-content">{{ r.content }}</p>
            <div class="ex-meta">
              <span>求助人：{{ r.requester_name }} {{ r.contact_phone || '' }}</span>
              <span v-if="r.address">地点：{{ r.address }}</span>
              <span v-if="r.preferred_time">期望时间：{{ r.preferred_time }}</span>
              <span v-if="r.accepted_at">接单时间：{{ r.accepted_at }}</span>
              <span class="ex-dispatch" v-if="r.dispatch_type">{{ r.dispatch_type }}</span>
            </div>

            <div v-if="r.service_record" class="ex-record">
              <b>上门服务记录</b>
              <p>{{ r.service_record }}</p>
              <b>服务小结</b>
              <p>{{ r.service_summary }}</p>
              <small v-if="r.completed_at">提交时间：{{ r.completed_at }}</small>
            </div>

            <div v-if="r.status === '服务中'" class="ex-serving-actions">
              <span class="ex-hint">已完成上门服务后，请上传服务记录和小结，提交后由居民确认。</span>
              <button type="button" class="btn ex-accept-btn" @click="openSubmit(r)">上传服务记录</button>
            </div>
            <div v-else-if="r.status === '待确认'" class="ex-waiting">已提交服务记录，等待居民确认评价。</div>
            <div v-else-if="r.status === '已完成'" class="ex-evaluated">
              <span class="ex-stars">{{ '★'.repeat(Number(r.rating || 5)) }}{{ '☆'.repeat(5 - Number(r.rating || 5)) }}</span>
              {{ r.evaluate }}
              <small v-if="r.confirmed_at">确认于 {{ r.confirmed_at }}</small>
              <small v-if="r.revisit_result"> · 社区回访：{{ r.revisit_result }}</small>
            </div>
          </article>
        </div>
      </section>

      <section class="card ex-growth">
        <div class="ex-growth-main">
          <span class="ex-kicker-green">成长档案</span>
          <h3>累计公益时长 <b>{{ formatHours(stats.publicHours) }}</b> 小时</h3>
          <p>完成服务并经居民确认后累计公益时长，可查看并下载服务记录证明。</p>
        </div>
        <button type="button" class="btn ex-proof-open" @click="openProof">查看/下载服务证明</button>
      </section>
    </template>

    <div v-else class="card ex-empty" style="margin-top:20px">
      <span>能</span>
      <p>当前账号尚未登记为社区能人，请联系社区管理员。</p>
    </div>

    <div v-if="submitDialog" class="ex-modal-mask" @click.self="submitDialog = false">
      <div class="ex-modal">
        <h3>上传服务记录与小结</h3>
        <p class="ex-modal-sub">{{ current ? current.title + ' · ' + current.requester_name : '' }}</p>
        <div class="field">
          <label>上门服务记录</label>
          <textarea class="input ex-area" v-model="submitForm.record" maxlength="500"
                    placeholder="例如：已上门更换水龙头阀芯，测试不再滴水，并清理现场。"></textarea>
        </div>
        <div class="field">
          <label>服务小结</label>
          <textarea class="input ex-area" v-model="submitForm.summary" maxlength="500"
                    placeholder="例如：老人家中管线老化，已提醒后续注意事项。"></textarea>
        </div>
        <div class="ex-modal-foot">
          <button type="button" class="btn plain" @click="submitDialog = false">取消</button>
          <button type="button" class="btn" :disabled="submitting" @click="submitService">
            {{ submitting ? '提交中…' : '提交记录' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="proofDialog" class="ex-modal-mask" @click.self="proofDialog = false">
      <div class="ex-modal ex-proof-modal">
        <h3>服务记录证明</h3>
        <p class="ex-modal-sub">唯一编号可核验 · 记录社区能人公益服务</p>
        <div class="ex-proof-box">
          <span class="ex-proof-water">幸福里社区</span>
          <b>服务记录证明</b>
          <p>兹证明 <b>{{ proofName }}</b> 在幸福里社区公益服务中表现突出</p>
          <p>累计公益时长 <b>{{ formatHours(proofHours) }}</b> 小时</p>
          <p v-if="proof">证明编号：{{ proof.certNo }}<br />签发日期：{{ proof.issueDate }}</p>
          <p v-if="proofHours <= 0" class="ex-proof-empty">暂无已完成并经居民确认的服务，完成服务后可下载服务记录证明。</p>
        </div>
        <div class="ex-modal-foot">
          <button type="button" class="btn plain" @click="proofDialog = false">关闭</button>
          <button type="button" class="btn" :disabled="proofLoading || proofHours <= 0" @click="downloadProof">
            {{ proofLoading ? '加载中…' : '下载 PDF 证明' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import api, { serverContext } from '../api';

export default {
  data() {
    return {
      loading: true,
      expert: null,
      pool: [],
      mine: [],
      stats: { poolCount: 0, serving: 0, toConfirm: 0, done: 0, avgRating: 0, publicHours: 0 },
      toast: { text: '', type: '' },
      now: Date.now(),
      acceptingId: 0,
      mineFilter: '全部',
      mineFilters: ['全部', '服务中', '待确认', '已完成'],
      submitDialog: false,
      submitting: false,
      current: null,
      submitForm: { record: '', summary: '' },
      proofDialog: false,
      proofLoading: false,
      proof: null,
      cats: ['维修', '陪诊', '理发', '代买', '陪伴', '物品借用', '其他']
    };
  },
  computed: {
    filteredMine() {
      if (this.mineFilter === '全部') { return this.mine; }
      return this.mine.filter(m => m.status === this.mineFilter);
    },
    proofName() {
      if (this.proof && this.proof.name) { return this.proof.name; }
      return this.expert ? this.expert.name : '社区能人';
    },
    proofHours() {
      const v = this.proof ? this.proof.hours : this.stats.publicHours;
      return Number(v || 0);
    }
  },
  async mounted() {
    await this.load();
    this._timer = setInterval(() => { this.now = Date.now(); }, 1000);
  },
  beforeUnmount() {
    clearInterval(this._timer);
  },
  methods: {
    showToast(text, type) {
      this.toast = { text, type: type || 'ok' };
      clearTimeout(this._toastTimer);
      this._toastTimer = setTimeout(() => { this.toast = { text: '', type: '' }; }, 2800);
    },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/expert/workbench');
        const d = res.data || {};
        this.expert = d.expert || null;
        this.pool = (d.pool || []).map(r => ({ ...r, _deadline: Date.now() + Number(r.remain_seconds || 0) * 1000 }));
        this.mine = d.mine || [];
        this.stats = d.stats || this.stats;
      } catch (e) {
        this.showToast(e.message, 'err');
        this.expert = null;
      } finally {
        this.loading = false;
      }
    },
    catIndex(c) {
      return Math.max(0, this.cats.indexOf(c));
    },
    isOverdue(r) {
      return this.now >= Number(r._deadline || 0) || r.overdue;
    },
    countdownOf(r) {
      const sec = Math.max(0, Math.ceil((Number(r._deadline || 0) - this.now) / 1000));
      return String(Math.floor(sec / 60)).padStart(2, '0') + ':' + String(sec % 60).padStart(2, '0');
    },
    mineTag(s) {
      if (s === '已完成') { return 'ok'; }
      if (s === '待确认') { return 'warn'; }
      return 'info';
    },
    formatHours(v) {
      const n = Number(v || 0);
      return Number.isInteger(n) ? String(n) : n.toFixed(1);
    },
    async openProof() {
      this.proofDialog = true;
      this.proofLoading = true;
      this.proof = null;
      try {
        const res = await api.get('/expert/proof');
        this.proof = res.data || null;
      } catch (e) {
        this.showToast(e.message, 'err');
      } finally {
        this.proofLoading = false;
      }
    },
    downloadProof() {
      if (this.proofHours <= 0) {
        this.showToast('暂无已完成的服务，暂不能下载服务证明', 'err');
        return;
      }
      const a = document.createElement('a');
      a.href = serverContext + '/api/expert/proof?pdf=1';
      a.download = '服务记录证明-' + ((this.proof && this.proof.certNo) || '') + '.pdf';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
    },
    async accept(r) {
      if (this.acceptingId) { return; }
      this.acceptingId = r.id;
      try {
        const res = await api.post('/expert/action', { action: 'accept', id: r.id });
        this.showToast(res.msg || '接单成功');
        await this.load();
      } catch (e) {
        this.showToast(e.message, 'err');
        await this.load();
      } finally {
        this.acceptingId = 0;
      }
    },
    openSubmit(r) {
      this.current = r;
      this.submitForm = { record: '', summary: '' };
      this.submitDialog = true;
    },
    async submitService() {
      if (this.submitting) { return; }
      if (!String(this.submitForm.record || '').trim()) { this.showToast('请填写上门服务记录', 'err'); return; }
      if (!String(this.submitForm.summary || '').trim()) { this.showToast('请填写服务小结', 'err'); return; }
      this.submitting = true;
      try {
        const res = await api.post('/expert/action', {
          action: 'submit', id: this.current.id, record: this.submitForm.record, summary: this.submitForm.summary
        });
        this.showToast(res.msg || '已提交，等待居民确认');
        this.submitDialog = false;
        await this.load();
      } catch (e) {
        this.showToast(e.message, 'err');
      } finally {
        this.submitting = false;
      }
    }
  }
};
</script>

<style scoped>
.expert-page { position: relative; }
.ex-loading { padding: 60px 0; text-align: center; color: #7d9188; }
.ex-hero {
  display: flex; justify-content: space-between; gap: 24px; flex-wrap: wrap;
  padding: 28px 32px; margin-bottom: 18px; border-radius: 24px; color: #fff;
  background: linear-gradient(125deg, #1c4f43, #2c7f66 58%, #4a9a78);
  box-shadow: 0 16px 36px rgba(24, 78, 61, .2);
}
.ex-hero-main { flex: 1 1 480px; min-width: 0; }
.ex-kicker { display: block; font-size: 11.5px; font-weight: 750; letter-spacing: 2px; color: rgba(255, 255, 255, .78); }
.ex-hero h2 { margin: 8px 0 8px; font-size: 29px; line-height: 1.35; }
.ex-intro { margin: 0 0 12px; font-size: 14px; line-height: 1.7; color: rgba(255, 255, 255, .86); max-width: 640px; }
.ex-tags { display: flex; flex-wrap: wrap; gap: 7px; }
.ex-tag { padding: 4px 10px; border-radius: 999px; background: rgba(255, 255, 255, .14); border: 1px solid rgba(255, 255, 255, .22); font-size: 12.5px; }
.ex-tag.on { background: #dff5e8; color: #1f6b4f; border-color: transparent; font-weight: 700; }
.ex-hero-side { flex: 0 0 auto; max-width: 320px; padding: 14px 16px; border-radius: 16px; background: rgba(255, 255, 255, .12); border: 1px solid rgba(255, 255, 255, .2); }
.ex-skills-title { font-size: 12px; color: rgba(255, 255, 255, .76); margin-bottom: 8px; font-weight: 650; }
.ex-skills { display: flex; flex-wrap: wrap; gap: 6px; }
.ex-skill { padding: 4px 10px; border-radius: 8px; background: rgba(255, 255, 255, .92); color: #1f6b57; font-size: 12.5px; font-weight: 700; }
.ex-skill-hint { margin: 9px 0 0; font-size: 11.5px; color: rgba(255, 255, 255, .72); }

.ex-toast { position: fixed; top: 92px; left: 50%; transform: translateX(-50%); z-index: 80; padding: 12px 22px; border-radius: 12px; background: #e6f5ed; color: #1f6b4f; font-weight: 650; box-shadow: 0 10px 28px rgba(24, 70, 55, .16); }
.ex-toast.err { background: #fde9e7; color: #a83d38; }

.ex-stats { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 12px; margin-bottom: 18px; }
.ex-stat { padding: 14px 16px; border-radius: 16px; background: #fff; border: 1px solid #e3ede8; box-shadow: 0 6px 18px rgba(22, 78, 62, .04); }
.ex-stat b { display: block; font-size: 24px; color: #1f6b57; line-height: 1.3; }
.ex-stat span { font-size: 12.5px; color: #84948c; }

.ex-section { padding: 22px 24px; border-radius: 20px; border: 1px solid #e2ede8; box-shadow: 0 8px 24px rgba(22, 78, 62, .05); margin-bottom: 18px; }
.ex-sec-head { margin-bottom: 14px; align-items: flex-end; }
.ex-sec-head h3 { margin: 0; font-size: 20px; color: #1d3b33; }
.ex-kicker-green { display: block; font-size: 11px; font-weight: 750; letter-spacing: 2px; color: #398372; margin-bottom: 3px; }
.ex-refresh { min-height: 36px; padding: 0 14px; font-size: 13px; }
.ex-empty { padding: 28px 0 12px; text-align: center; color: #93a59c; font-size: 13.5px; }
.ex-empty span { display: inline-grid; place-items: center; width: 42px; height: 42px; margin-bottom: 7px; border-radius: 13px; background: #eaf5ef; color: #2c7a60; font-weight: 800; font-size: 18px; }
.ex-empty p { margin: 0; }

.ex-pool-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.ex-card { padding: 15px 16px; border: 1px solid #e2ece7; border-radius: 15px; background: #fbfdfc; display: flex; flex-direction: column; }
.ex-card.overdue { border-color: #f0c9c4; background: #fffafa; }
.ex-card-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; }
.ex-card-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.ex-card-title strong { font-size: 15.5px; color: #21382f; }
.ex-cat { padding: 2px 8px; border-radius: 6px; font-size: 11.5px; font-weight: 700; background: #eaf5ef; color: #24755a; }
.ex-cat.cat-1 { background: #fdf0e2; color: #b3702a; }
.ex-cat.cat-2 { background: #f2eef9; color: #7458a8; }
.ex-cat.cat-3 { background: #e8f1fb; color: #3d6ba0; }
.ex-cat.cat-4 { background: #f4f1ee; color: #7c6a58; }
.ex-count { flex: 0 0 auto; padding: 3px 9px; border-radius: 999px; background: #e8f4ef; color: #1f6b57; font-size: 11.5px; font-weight: 700; font-variant-numeric: tabular-nums; }
.ex-count.danger { background: #fdeceb; color: #a83d38; }
.ex-content { margin: 8px 0; font-size: 13px; line-height: 1.65; color: #5a6f66; }
.ex-meta { display: flex; flex-wrap: wrap; gap: 4px 14px; font-size: 12px; color: #8a9a92; line-height: 1.6; }
.ex-card-foot { display: flex; justify-content: space-between; align-items: center; gap: 10px; margin-top: auto; padding-top: 12px; }
.ex-contact { font-size: 12.5px; color: #4e6a5d; }
.ex-accept-btn { min-height: 36px; padding: 0 16px; font-size: 13px; border-radius: 9px; }

.ex-filters { display: inline-flex; padding: 3px; border-radius: 10px; background: #eef4f1; }
.ex-filter { padding: 6px 12px; border: 0; border-radius: 8px; background: transparent; color: #63766d; font-size: 12.5px; font-weight: 600; cursor: pointer; }
.ex-filter.on { background: #fff; color: #1f6b57; box-shadow: 0 2px 8px rgba(30, 80, 64, .12); }
.ex-mine-list { display: flex; flex-direction: column; gap: 12px; }
.ex-mine-card { padding: 15px 16px; border: 1px solid #e2ece7; border-radius: 15px; background: #fbfdfc; }
.ex-dispatch { padding: 1px 7px; border-radius: 6px; background: #eef2f5; color: #5b6f7c; }
.ex-record { margin-top: 10px; padding: 10px 12px; border-radius: 11px; background: #edf6f1; color: #2c6350; font-size: 13px; line-height: 1.65; }
.ex-record b { display: block; color: #1f6b57; font-size: 12px; margin-bottom: 2px; }
.ex-record p { margin: 0 0 6px; }
.ex-record small { color: #7c9489; font-size: 11.5px; }
.ex-serving-actions { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-top: 11px; flex-wrap: wrap; }
.ex-hint { font-size: 12.5px; color: #8a6524; }
.ex-waiting { margin-top: 10px; padding: 8px 11px; border-radius: 9px; background: #fdf7ec; color: #8a6524; font-size: 12.5px; }
.ex-evaluated { margin-top: 10px; padding: 8px 11px; border-radius: 9px; background: #fff8ec; border: 1px solid #f2e3c4; color: #8a6b2a; font-size: 13px; }
.ex-evaluated small { color: #a08b5e; margin-left: 5px; }
.ex-stars { margin-right: 5px; color: #e0a23a; letter-spacing: 1px; }
.ex-avg { margin-left: 8px; font-size: 12.5px; font-weight: 600; color: #8a9a92; }
.ex-growth { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; padding: 20px 24px; border-radius: 20px; background: linear-gradient(120deg, #f1f9f5, #e7f4ee); border: 1px solid #d8ebe1; box-shadow: 0 8px 24px rgba(22, 78, 62, .05); margin-bottom: 18px; }
.ex-growth-main { min-width: 0; }
.ex-growth h3 { margin: 0 0 4px; font-size: 20px; color: #1d3b33; }
.ex-growth h3 b { color: #1f6b57; font-size: 24px; }
.ex-growth p { margin: 0; font-size: 13px; color: #7d9188; line-height: 1.6; }
.ex-proof-open { min-height: 42px; padding: 0 20px; font-size: 14px; border-radius: 12px; flex: 0 0 auto; }
.ex-proof-box { position: relative; overflow: hidden; margin: 6px 0 16px; padding: 22px 20px; border-radius: 14px; border: 2px solid #d8be7c; background: linear-gradient(160deg, #fffdf6, #fbf5e6); text-align: center; color: #4a3d2a; }
.ex-proof-water { position: absolute; right: 12px; bottom: 8px; font-size: 26px; font-weight: 800; color: rgba(184, 134, 11, .12); letter-spacing: 3px; pointer-events: none; }
.ex-proof-box > b { display: block; margin-bottom: 10px; font-size: 22px; color: #8b0000; letter-spacing: 3px; }
.ex-proof-box p { margin: 5px 0; font-size: 14px; line-height: 1.7; }
.ex-proof-box p b { color: #1f6b57; }
.ex-proof-empty { margin-top: 10px !important; color: #a4602a; font-size: 12.5px !important; }

.ex-modal-mask { position: fixed; inset: 0; z-index: 90; display: flex; align-items: center; justify-content: center; background: rgba(20, 40, 34, .42); padding: 16px; }
.ex-modal { width: 100%; max-width: 520px; padding: 22px 24px; border-radius: 20px; background: #fff; box-shadow: 0 24px 60px rgba(15, 40, 32, .24); }
.ex-modal h3 { margin: 0 0 4px; font-size: 20px; color: #1d3b33; }
.ex-modal-sub { margin: 0 0 14px; font-size: 13px; color: #7f9088; }
.ex-modal .field { margin-bottom: 13px; }
.ex-modal .field label { font-size: 13px; margin-bottom: 5px; color: #4e635a; }
.ex-area { min-height: 84px; padding: 10px 13px; resize: vertical; line-height: 1.6; font-size: 14px; border-radius: 10px; }
.ex-modal-foot { display: flex; justify-content: flex-end; gap: 10px; margin-top: 4px; }

@media (max-width: 980px) {
  .ex-pool-grid { grid-template-columns: 1fr; }
  .ex-stats { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 600px) {
  .ex-stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
