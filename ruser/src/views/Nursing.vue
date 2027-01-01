<template>
  <div class="page nh-page">
    <div class="nh-hero">
      <div class="nh-hero-main">
        <span class="nh-kicker">家门口的社区嵌入式养老服务中心</span>
        <h2 class="nh-title">社区养老</h2>
        <p v-if="center" class="nh-lead">{{ center.intro }}</p>
        <div class="nh-hero-badges">
          <span>食堂管吃</span>
          <span>邻里互助管帮</span>
          <span>养老中心管照护</span>
        </div>
      </div>
      <div v-if="center" class="nh-hero-card">
        <div class="nh-hero-card-title">{{ center.name }}</div>
        <div class="nh-hero-tagline">{{ center.tagline }}</div>
        <div class="nh-hero-meta">
          <span><b>地址</b>{{ center.address }}</span>
          <span><b>电话</b>{{ center.phone }}</span>
        </div>
      </div>
    </div>

    <!-- 停水停电紧急提醒：兜底横幅，点击前往 便民信息 → 通知公告 -->
    <outage-banner />

    <div class="card nh-tabs">
      <button v-for="t in tabs" :key="t.key" type="button" class="nh-tab" :class="{ on: tab === t.key }" @click="switchTab(t.key)">
        {{ t.label }}<em v-if="t.badge">{{ t.badge }}</em>
      </button>
    </div>

    <div v-if="toast.text" class="nh-toast" :class="toast.type">{{ toast.text }}</div>

    <div v-if="loading" class="card muted">正在加载社区养老服务…</div>

    <template v-else>
      <!-- ============ 服务清单 ============ -->
      <section v-if="tab === 'services'">
        <div class="nh-section-head">
          <h3>社区养老服务清单</h3>
          <p>由社区嵌入式养老服务中心统一提供，包含日间照料、助浴、康复护理、助餐、陪伴读报与短期喘息服务；点击卡片即可预约。</p>
        </div>
        <div class="nh-service-grid">
          <article v-for="(s, idx) in services" :key="s.id" class="card nh-service-card" :class="'svc-tone-' + (idx % 6)">
            <div class="nh-service-top">
              <span class="nh-icon">{{ s.icon || s.name.slice(0, 1) }}</span>
              <div class="nh-service-title">
                <h4>{{ s.name }}</h4>
                <small>社区养老服务中心 · {{ s.category }}</small>
              </div>
            </div>
            <span class="nh-duration">{{ s.duration }}</span>
            <p class="nh-service-content">{{ s.content }}</p>
            <div class="nh-detail-line"><b>适合人群</b><span>{{ s.suitable }}</span></div>
            <div class="nh-detail-line notice"><b>注意事项</b><span>{{ s.notice }}</span></div>
            <div class="nh-service-foot">
              <button type="button" class="btn primary nh-book-btn" @click="bookService(s)">预约服务</button>
            </div>
          </article>
        </div>
        <p v-if="!services.length" class="card muted">服务清单暂未发布，请联系社区管理员。</p>
      </section>

      <!-- ============ 预约服务 ============ -->
      <section v-if="tab === 'book'">
        <div class="card nh-form-card">
          <div class="nh-section-head">
            <h3>预约服务</h3>
            <p>选择服务项目、服务时间与到点/上门方式，提交后由社区管理员确认，中心按约定执行并记录签到与小结。</p>
          </div>

          <div class="nh-book-steps">
            <span class="on"><i>1</i>选服务</span><em></em>
            <span class="on"><i>2</i>填时间与方式</span><em></em>
            <span><i>3</i>管理员确认</span><em></em>
            <span><i>4</i>中心执行签到</span><em></em>
            <span><i>5</i>评价入档</span>
          </div>

          <div v-if="!linkedElderly.length" class="nh-warn">
            当前账号未绑定老人档案，暂不能预约服务，请联系社区网格员核对手机号。
          </div>

          <div class="nh-form-grid">
            <label class="nh-field">
              <span>老人档案</span>
              <select class="input" v-model="form.elderlyId">
                <option value="">请选择老人</option>
                <option v-for="e in linkedElderly" :key="e.id" :value="String(e.id)">{{ e.name }}（{{ e.relation }}）</option>
              </select>
            </label>
            <label class="nh-field">
              <span>服务项目</span>
              <select class="input" v-model="form.serviceId" @change="onServiceChange">
                <option value="">请选择服务项目</option>
                <option v-for="s in services" :key="s.id" :value="String(s.id)">{{ s.name }} · {{ s.duration }}</option>
              </select>
            </label>
            <div class="nh-field nh-field-full">
              <span>服务方式</span>
              <div class="nh-mode-row">
                <label v-for="m in serveModes" :key="m" class="nh-mode" :class="{ on: form.serveMode === m, disabled: isRespite && m === '上门服务' }">
                  <input type="radio" :value="m" v-model="form.serveMode" :disabled="isRespite && m === '上门服务'" />
                  <span>{{ m }}</span>
                  <small>{{ m === '到点服务' ? '到社区养老服务中心接受服务' : '中心安排人员上门服务' }}</small>
                </label>
              </div>
              <small v-if="isRespite" class="nh-hint">喘息服务为短期托养，需到中心接受服务。</small>
            </div>
            <label class="nh-field">
              <span>{{ isRespite ? '托养开始日期' : '服务日期' }}</span>
              <input class="input" type="date" v-model="form.serviceDate" :min="today" />
            </label>
            <label v-if="isRespite" class="nh-field">
              <span>托养结束日期</span>
              <input class="input" type="date" v-model="form.endDate" :min="form.serviceDate || today" />
              <small class="nh-hint" v-if="respiteDays > 0">共 {{ respiteDays }} 天（单次不超过 30 天）</small>
            </label>
            <label class="nh-field">
              <span>服务时段</span>
              <select class="input" v-model="form.timeSlot">
                <option v-for="t in timeSlots" :key="t" :value="t">{{ t }}</option>
              </select>
            </label>
            <label class="nh-field">
              <span>联系人</span>
              <input class="input" v-model="form.contactName" maxlength="50" placeholder="家属或本人姓名" />
            </label>
            <label class="nh-field">
              <span>联系电话</span>
              <input class="input" v-model="form.contactPhone" maxlength="20" placeholder="用于确认与上门联系" />
            </label>
          </div>

          <label class="nh-field nh-field-full nh-note-field">
            <span>备注（可选）</span>
            <textarea class="input" rows="2" v-model="form.note" maxlength="300" placeholder="如老人行动情况、特殊饮食、上门注意事项等"></textarea>
          </label>

          <div v-if="selectedService" class="nh-selected">
            <b>已选：{{ selectedService.name }}</b>
            <span>时长：{{ selectedService.duration }}</span>
            <span>方式：{{ form.serveMode }}</span>
          </div>

          <div class="nh-form-actions">
            <button type="button" class="btn primary big" :disabled="submitting || !linkedElderly.length" @click="submitVisit">
              {{ submitting ? '提交中…' : '提交预约' }}
            </button>
            <button type="button" class="btn" @click="switchTab('services')">返回服务清单</button>
          </div>
        </div>

        <div class="card nh-flow-card">
          <h4>服务闭环</h4>
          <div class="nh-flow">
            <span>① 家属选服务</span><i>→</i>
            <span>② 填时间 / 到点或上门</span><i>→</i>
            <span>③ 管理员确认</span><i>→</i>
            <span>④ 中心执行签到</span><i>→</i>
            <span>⑤ 服务记录与小结</span><i>→</i>
            <span>⑥ 家属评价</span><i>→</i>
            <span>⑦ 写入老人档案</span>
          </div>
        </div>
      </section>

      <!-- ============ 我的预约 ============ -->
      <section v-if="tab === 'visits'">
        <div class="nh-section-head">
          <h3>我的预约与服务记录</h3>
          <p>状态流转：待确认 → 已安排 → 服务中 → 已完成 → 已评价；服务完成后可对本次服务进行评价。</p>
        </div>
        <div v-if="!myVisits.length" class="card nh-empty">
          还没有预约记录，先到「服务清单」选择需要的服务，或直接去「预约服务」提交申请。
        </div>
        <div v-for="v in myVisits" :key="v.id" class="card nh-visit-card" :class="'visit-' + statusClass(v.status)">
          <div class="nh-visit-head">
            <div>
              <h4>{{ v.service_name }} <small class="nh-serve-mode">{{ v.serve_mode }}</small></h4>
              <span class="muted">{{ v.elderly_name }} · 预约单号 #{{ v.id }}</span>
            </div>
            <span class="nh-status" :class="statusClass(v.status)">{{ v.status }}</span>
          </div>

          <div v-if="v.status === '已取消'" class="nh-cancel-box">
            已取消：{{ v.review_note || '管理员已取消预约' }}<span v-if="v.reviewed_by">（{{ v.reviewed_by }}）</span>
          </div>
          <div v-else class="nh-steps">
            <template v-for="(step, idx) in visitSteps" :key="step">
              <div class="nh-step" :class="{ done: stepDone(v, step), current: v.status === step }">
                <i></i><span>{{ step }}</span>
              </div>
              <em v-if="idx < visitSteps.length - 1" :class="{ done: stepDone(v, visitSteps[idx + 1]) }">→</em>
            </template>
          </div>

          <div class="nh-visit-info">
            <span>服务时间：{{ v.service_date }}<template v-if="v.end_date"> 至 {{ v.end_date }}</template> {{ v.time_slot }}</span>
            <span>联系人：{{ v.contact_name }}（{{ v.contact_phone }}）</span>
            <span v-if="v.note">备注：{{ v.note }}</span>
          </div>

          <div v-if="v.review_note || v.service_record || v.service_summary" class="nh-trace-list">
            <div v-if="v.review_note" class="nh-trace-line">
              <b>管理员确认</b><span>{{ v.review_note }}</span><small v-if="v.confirmed_at">{{ v.confirmed_at }}<template v-if="v.reviewed_by"> · {{ v.reviewed_by }}</template></small>
            </div>
            <div v-if="v.service_record" class="nh-trace-line">
              <b>服务签到</b><span>{{ v.service_record }}</span><small v-if="v.visited_at">{{ v.visited_at }}</small>
            </div>
            <div v-if="v.service_summary" class="nh-trace-line">
              <b>服务小结</b><span>{{ v.service_summary }}</span><small v-if="v.completed_at">{{ v.completed_at }}<template v-if="v.completed_by"> · {{ v.completed_by }}</template></small>
            </div>
          </div>

          <div v-if="v.status === '已完成'" class="nh-eval-box">
            <div class="nh-eval-title">服务已完成，请为本次服务打分并写下评价</div>
            <div class="nh-stars">
              <button v-for="n in 5" :key="n" type="button" :class="{ on: evalOf(v.id).rating >= n }" @click="evalOf(v.id).rating = n">★</button>
              <span>{{ evalOf(v.id).rating ? evalOf(v.id).rating + ' 星' : '点击评分' }}</span>
            </div>
            <textarea class="input" rows="2" maxlength="300" v-model="evalOf(v.id).evaluate" placeholder="请写下对本次服务的评价（必填）"></textarea>
            <button type="button" class="btn primary nh-eval-submit" :disabled="evalSubmitting === v.id" @click="submitEval(v)">
              {{ evalSubmitting === v.id ? '提交中…' : '提交评价' }}
            </button>
          </div>
          <div v-if="v.status === '已评价' && v.evaluate" class="nh-eval-done">
            <b>我的评价：</b><span class="nh-stars-text">{{ '★'.repeat(v.rating || 0) }}</span>
            <span>{{ v.evaluate }}</span>
            <small v-if="v.evaluated_at">{{ v.evaluated_at }}</small>
          </div>
        </div>
      </section>

      <!-- ============ 政策速查 ============ -->
      <section v-if="tab === 'policy'">
        <div class="card nh-policy-form">
          <div class="nh-section-head">
            <h3>政策速查</h3>
            <p>纯查询工具：按老人年龄和身体状态筛选包头市现行养老政策（参考包头市民政局公开信息），不申请、不缴费，具体以包头市民政局、旗县区民政局最新公告为准。</p>
          </div>
          <div class="nh-form-grid">
            <label class="nh-field">
              <span>老人年龄（周岁）</span>
              <input class="input" type="number" min="0" max="120" v-model="policyQuery.age" placeholder="例如 80" />
            </label>
            <label class="nh-field">
              <span>身体状态</span>
              <select class="input" v-model="policyQuery.condition">
                <option v-for="c in conditions" :key="c" :value="c">{{ c }}</option>
              </select>
            </label>
            <div class="nh-field nh-field-btn">
              <button type="button" class="btn primary" :disabled="policyLoading" @click="queryPolicies">
                {{ policyLoading ? '查询中…' : '查询可享受政策' }}
              </button>
            </div>
          </div>
        </div>

        <div v-if="policyDone" class="nh-policy-result">
          <p class="nh-policy-summary">共匹配到 {{ policies.length }} 条政策（年龄 {{ policyQuery.age }} 周岁 · {{ policyQuery.condition }}）</p>
          <div v-if="!policies.length" class="card muted">暂无匹配政策，可调整年龄或身体状态后重试。</div>
          <article v-for="p in policies" :key="p.id" class="card nh-policy-card">
            <div class="nh-policy-head">
              <span class="nh-policy-icon">{{ p.icon || '政' }}</span>
              <div><h4>{{ p.title }}</h4><small>{{ p.category }} · 适用 {{ p.age_min }}-{{ p.age_max }} 周岁 · {{ p.suitable_statuses }}</small></div>
            </div>
            <div class="nh-policy-line"><b>政策简介</b><span>{{ p.summary }}</span></div>
            <div class="nh-policy-line"><b>待遇标准</b><span>{{ p.benefit }}</span></div>
            <div class="nh-policy-line"><b>所需材料</b><span>{{ p.materials }}</span></div>
            <div class="nh-policy-line"><b>办理渠道</b><span>{{ p.channel }}</span></div>
            <div v-if="p.notice" class="nh-policy-line"><b>温馨提示</b><span>{{ p.notice }}</span></div>
          </article>
        </div>
      </section>

      <!-- ============ 老人档案 ============ -->
      <section v-if="tab === 'archive'">
        <div class="nh-section-head">
          <h3>老人档案 · 服务打通</h3>
          <p>食堂助餐、邻里互助、社区养老服务统一挂在同一份老人档案下，三个板块成套闭环。</p>
        </div>
        <div v-if="!linkedElderly.length" class="card muted">当前账号未绑定老人档案，暂无法查看服务档案。</div>
        <template v-else>
          <div class="card nh-archive-bar">
            <label>选择老人档案</label>
            <select class="input" v-model="archiveElderlyId" @change="loadArchive">
              <option v-for="e in linkedElderly" :key="e.id" :value="String(e.id)">{{ e.name }}（{{ e.relation }}）</option>
            </select>
            <button type="button" class="btn" :disabled="archiveLoading" @click="loadArchive">{{ archiveLoading ? '加载中…' : '刷新档案' }}</button>
          </div>

          <div v-if="archiveLoading" class="card muted">正在读取老人服务档案…</div>
          <template v-else-if="archive">
            <div class="nh-archive-elder card">
              <span class="nh-avatar">{{ (archive.elderly.name || '老').slice(0, 1) }}</span>
              <div>
                <b>{{ archive.elderly.name }}</b>
                <span class="muted"> {{ archive.elderly.gender }} · {{ archive.elderly.age }} 岁 · {{ archive.elderly.livingStatus }}</span>
                <p class="muted">{{ archive.elderly.address }} · {{ archive.elderly.phone }}</p>
              </div>
            </div>

            <div class="nh-archive-stats">
              <div class="card tone-canteen"><strong>{{ archive.summary.canteenTotal }}</strong><span>社区食堂 · 助餐记录</span><small>已评价 {{ archive.summary.canteenEvaluated }} 条</small></div>
              <div class="card tone-neighbor"><strong>{{ archive.summary.neighborTotal }}</strong><span>邻里互助 · 求助记录</span><small>已完成 {{ archive.summary.neighborDone }} 条</small></div>
              <div class="card tone-nursing"><strong>{{ archive.summary.nursingTotal }}</strong><span>社区养老 · 服务记录</span><small>已评价 {{ archive.summary.nursingEvaluated }} 条</small></div>
            </div>

            <div class="nh-archive-grid">
              <div class="card nh-archive-col">
                <h5>社区食堂 · 助餐记录</h5>
                <div v-if="!archive.canteenOrders.length" class="nh-empty small">暂无助餐记录</div>
                <div v-for="o in archive.canteenOrders" :key="o.id" class="nh-record">
                  <div class="nh-record-head"><b>{{ o.meal_time }} · {{ o.order_type === 'DELIVERY' ? '送餐上门' : '到店就餐' }}</b><span class="nh-mini-tag">{{ o.status }}</span></div>
                  <p>{{ o.items_text || '餐品明细见订单' }}</p>
                  <small>{{ o.created_at }} · ¥{{ Number(o.total_amount || 0).toFixed(2) }}</small>
                  <p v-if="o.evaluate" class="nh-record-eval">评价：{{ '★'.repeat(o.rating || 0) }} {{ o.evaluate }}</p>
                </div>
              </div>
              <div class="card nh-archive-col">
                <h5>邻里互助 · 求助记录</h5>
                <div v-if="!archive.neighborRequests.length" class="nh-empty small">暂无互助记录</div>
                <div v-for="r in archive.neighborRequests" :key="r.id" class="nh-record">
                  <div class="nh-record-head"><b>{{ r.category }} · {{ r.title }}</b><span class="nh-mini-tag">{{ r.status }}</span></div>
                  <p>求助人：{{ r.requester_name }}（{{ r.proxy_type }}）
                    <template v-if="r.expert_name"> · 服务能人：{{ r.expert_name }}</template>
                  </p>
                  <small>{{ r.created_at }}</small>
                  <p v-if="r.evaluate" class="nh-record-eval">评价：{{ '★'.repeat(r.rating || 0) }} {{ r.evaluate }}</p>
                </div>
              </div>
              <div class="card nh-archive-col">
                <h5>社区养老服务 · 预约与评价</h5>
                <div v-if="!archive.nursingVisits.length" class="nh-empty small">暂无养老服务记录</div>
                <div v-for="v in archive.nursingVisits" :key="v.id" class="nh-record">
                  <div class="nh-record-head"><b>{{ v.service_name }} · {{ v.serve_mode }}</b><span class="nh-mini-tag">{{ v.status }}</span></div>
                  <p>服务时间：{{ v.service_date }}<template v-if="v.end_date"> 至 {{ v.end_date }}</template> {{ v.time_slot }}</p>
                  <p v-if="v.service_record">签到：{{ v.service_record }}</p>
                  <p v-if="v.service_summary">服务小结：{{ v.service_summary }}</p>
                  <small>{{ v.created_at }} · 联系人：{{ v.contact_name }}</small>
                  <p v-if="v.evaluate" class="nh-record-eval">评价：{{ '★'.repeat(v.rating || 0) }} {{ v.evaluate }}</p>
                </div>
              </div>
            </div>
          </template>
        </template>
      </section>
    </template>
  </div>
</template>

<script>
import api from '../api';
import OutageBanner from '../components/OutageBanner.vue';

function pad(n) { return n < 10 ? '0' + n : '' + n; }
function dateStr(offsetDays) {
  const d = new Date();
  d.setDate(d.getDate() + (offsetDays || 0));
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
}

export default {
  name: 'NursingPage',
  components: { OutageBanner },
  data() {
    const start = dateStr(1);
    return {
      loading: true,
      tab: 'services',
      center: null,
      services: [],
      myVisits: [],
      linkedElderly: [],
      me: { name: '', phone: '' },
      serveModes: ['到点服务', '上门服务'],
      timeSlots: ['上午 09:00-11:00', '下午 14:30-16:30', '全天 08:30-17:00'],
      conditions: ['自理', '半失能', '失能', '术后康复'],
      today: dateStr(0),
      toast: { text: '', type: 'ok' },
      submitting: false,
      evalSubmitting: 0,
      evalForms: {},
      visitSteps: ['待确认', '已安排', '服务中', '已完成', '已评价'],
      form: {
        elderlyId: '',
        serviceId: '',
        serveMode: '到点服务',
        serviceDate: start,
        endDate: dateStr(3),
        timeSlot: '上午 09:00-11:00',
        contactName: '',
        contactPhone: '',
        note: ''
      },
      policyQuery: { age: '', condition: '自理' },
      policyLoading: false,
      policyDone: false,
      policies: [],
      archiveElderlyId: '',
      archiveLoading: false,
      archive: null
    };
  },
  computed: {
    selectedService() {
      if (!this.form.serviceId) { return null; }
      return this.services.find(s => String(s.id) === String(this.form.serviceId)) || null;
    },
    isRespite() {
      return !!(this.selectedService && String(this.selectedService.name).indexOf('喘息') >= 0);
    },
    respiteDays() {
      const s = this.form.serviceDate;
      const e = this.form.endDate;
      if (!s || !e) { return 0; }
      const sd = new Date(s + 'T00:00:00');
      const ed = new Date(e + 'T00:00:00');
      if (isNaN(sd.getTime()) || isNaN(ed.getTime()) || ed < sd) { return 0; }
      return Math.round((ed - sd) / 86400000) + 1;
    },
    tabs() {
      return [
        { key: 'services', label: '服务清单' },
        { key: 'book', label: '预约服务' },
        { key: 'visits', label: '我的预约', badge: this.myVisits.length ? String(this.myVisits.length) : '' },
        { key: 'policy', label: '政策速查' },
        { key: 'archive', label: '老人档案' }
      ];
    }
  },
  mounted() {
    this.load();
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
    switchTab(key) {
      this.tab = key;
      window.scrollTo({ top: 0, behavior: 'smooth' });
      if (key === 'archive' && this.archiveElderlyId && !this.archive) {
        this.loadArchive();
      }
    },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/nursing/home');
        const d = res.data || {};
        this.center = d.center || null;
        this.services = d.services || [];
        this.myVisits = d.visits || [];
        this.linkedElderly = d.linkedElderly || [];
        this.me = d.me || { name: '', phone: '' };
        if (d.serveModes && d.serveModes.length) { this.serveModes = d.serveModes; }
        if (d.timeSlots && d.timeSlots.length) { this.timeSlots = d.timeSlots; }
        if (!this.form.contactName) { this.form.contactName = this.me.name || ''; }
        if (!this.form.contactPhone) { this.form.contactPhone = this.me.phone || ''; }
        if (this.linkedElderly.length && !this.form.elderlyId) {
          this.form.elderlyId = String(this.linkedElderly[0].id);
          if (!this.archiveElderlyId) { this.archiveElderlyId = String(this.linkedElderly[0].id); }
        }
        this.myVisits.forEach(v => {
          if (!this.evalForms[v.id]) {
            const rating = v.rating || 5;
            this.evalForms[v.id] = { rating: rating, evaluate: '' };
          }
        });
        if (this.tab === 'archive' && this.archiveElderlyId) { this.loadArchive(); }
      } catch (e) {
        this.showToast(e.message || '加载失败', 'err');
      } finally {
        this.loading = false;
      }
    },
    bookService(s) {
      this.form.serviceId = String(s.id);
      this.onServiceChange();
      this.tab = 'book';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    },
    onServiceChange() {
      const s = this.selectedService;
      if (!s) { return; }
      if (String(s.name).indexOf('喘息') >= 0) {
        this.form.serveMode = '到点服务';
        this.form.timeSlot = '全天 08:30-17:00';
        if (!this.form.endDate || this.form.endDate < this.form.serviceDate) {
          this.form.endDate = dateStr(3);
        }
      } else if (this.form.serveMode === '到点服务') {
        this.form.timeSlot = '上午 09:00-11:00';
      }
    },
    async submitVisit() {
      if (this.submitting) { return; }
      const f = this.form;
      if (!f.elderlyId) { this.showToast('请选择老人档案', 'err'); return; }
      if (!f.serviceId) { this.showToast('请选择服务项目', 'err'); return; }
      if (!f.serveMode) { this.showToast('请选择服务方式', 'err'); return; }
      if (!f.serviceDate) { this.showToast('请选择服务日期', 'err'); return; }
      if (this.isRespite && !f.endDate) { this.showToast('请选择托养结束日期', 'err'); return; }
      if (this.isRespite && this.respiteDays > 30) { this.showToast('单次喘息托养一般不超过 30 天', 'err'); return; }
      if (!f.contactName) { this.showToast('请填写联系人', 'err'); return; }
      if (!/^\d{6,20}$/.test(f.contactPhone || '')) { this.showToast('请填写正确的联系电话', 'err'); return; }
      this.submitting = true;
      try {
        const payload = {
          action: 'visit/create',
          elderlyId: Number(f.elderlyId),
          serviceId: Number(f.serviceId),
          serveMode: f.serveMode,
          serviceDate: f.serviceDate,
          endDate: this.isRespite ? f.endDate : '',
          timeSlot: f.timeSlot,
          contactName: f.contactName,
          contactPhone: f.contactPhone,
          note: f.note
        };
        await api.post('/nursing/action', payload);
        this.showToast('预约已提交，等待社区管理员确认', 'ok');
        this.form.serviceId = '';
        this.form.note = '';
        await this.load();
        this.tab = 'visits';
        window.scrollTo({ top: 0, behavior: 'smooth' });
      } catch (e) {
        this.showToast(e.message || '提交失败', 'err');
      } finally {
        this.submitting = false;
      }
    },
    evalOf(id) {
      if (!this.evalForms[id]) {
        this.$set ? this.$set(this.evalForms, id, { rating: 5, evaluate: '' }) : (this.evalForms[id] = { rating: 5, evaluate: '' });
      }
      return this.evalForms[id];
    },
    async submitEval(v) {
      const f = this.evalOf(v.id);
      if (!f.rating) { this.showToast('请选择 1-5 星评分', 'err'); return; }
      if (!f.evaluate || !f.evaluate.trim()) { this.showToast('请填写服务评价', 'err'); return; }
      this.evalSubmitting = v.id;
      try {
        await api.post('/nursing/action', { action: 'visit/evaluate', id: v.id, rating: f.rating, evaluate: f.evaluate.trim() });
        this.showToast('评价已提交，已写入老人档案', 'ok');
        await this.load();
      } catch (e) {
        this.showToast(e.message || '评价失败', 'err');
      } finally {
        this.evalSubmitting = 0;
      }
    },
    statusClass(status) {
      if (status === '已评价' || status === '已完成') { return 'ok'; }
      if (status === '已取消') { return 'muted'; }
      if (status === '服务中') { return 'active'; }
      if (status === '已安排') { return 'scheduled'; }
      return 'pending';
    },
    stepDone(v, step) {
      const order = this.visitSteps;
      const cur = order.indexOf(v.status);
      const idx = order.indexOf(step);
      if (v.status === '已取消' || cur < 0 || idx < 0) { return false; }
      return cur >= idx;
    },
    async queryPolicies() {
      const age = String(this.policyQuery.age || '').trim();
      if (!/^\d+$/.test(age) || Number(age) < 0 || Number(age) > 120) {
        this.showToast('请填写 0-120 周岁之间的年龄', 'err');
        return;
      }
      this.policyLoading = true;
      try {
        const res = await api.get('/policy/query', { age: Number(age), condition: this.policyQuery.condition });
        const d = res.data || {};
        this.policies = d.policies || [];
        this.policyDone = true;
      } catch (e) {
        this.showToast(e.message || '查询失败', 'err');
      } finally {
        this.policyLoading = false;
      }
    },
    async loadArchive() {
      if (!this.archiveElderlyId) { return; }
      this.archiveLoading = true;
      try {
        const res = await api.get('/elderly/records', { elderlyId: this.archiveElderlyId });
        this.archive = res.data || null;
      } catch (e) {
        this.showToast(e.message || '档案加载失败', 'err');
      } finally {
        this.archiveLoading = false;
      }
    }
  }
};
</script>

<style scoped>
.nh-page { padding-bottom: 48px; }

/* ============ 顶部服务中心形象区 ============ */
.nh-hero {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(0, 0.9fr);
  gap: 18px;
  margin-bottom: 16px;
  padding: 22px 24px;
  border-radius: 18px;
  border: 1px solid #dcebe2;
  background: linear-gradient(135deg, #eaf6ef 0%, #f7fbf8 52%, #fff8ec 100%);
  box-shadow: 0 6px 22px rgba(38, 91, 66, 0.07);
  overflow: hidden;
}
.nh-hero::after {
  content: '';
  position: absolute;
  right: -50px;
  top: -70px;
  width: 200px;
  height: 200px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(224, 178, 108, 0.2) 0%, rgba(224, 178, 108, 0) 70%);
  pointer-events: none;
}
.nh-hero-main { position: relative; z-index: 1; min-width: 0; }
.nh-kicker {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
  padding: 4px 12px;
  border-radius: 999px;
  background: rgba(47, 125, 92, 0.1);
  color: #256148;
  font-size: 12.5px;
  font-weight: 700;
  letter-spacing: 0.3px;
}
.nh-kicker::before {
  content: '';
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #2f7d5c;
}
.nh-title {
  margin: 0 0 8px;
  font-size: 27px;
  font-weight: 800;
  color: #1d4734;
  letter-spacing: 1px;
  line-height: 1.25;
}
.nh-lead {
  margin: 0;
  color: #566b5e;
  font-size: 14px;
  line-height: 1.75;
}
.nh-hero-badges { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.nh-hero-badges span {
  padding: 4px 11px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.78);
  border: 1px solid #d9e8de;
  color: #376450;
  font-size: 12px;
  font-weight: 600;
}
.nh-hero-card {
  position: relative;
  z-index: 1;
  align-self: center;
  padding: 15px 16px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.86);
  border: 1px solid rgba(255, 255, 255, 0.9);
  box-shadow: 0 6px 18px rgba(38, 91, 66, 0.08);
  backdrop-filter: blur(4px);
}
.nh-hero-card-title { font-size: 16px; font-weight: 800; color: #244d39; line-height: 1.45; }
.nh-hero-tagline { margin-top: 5px; font-size: 12.5px; color: #3f7b5d; font-weight: 600; line-height: 1.6; }
.nh-hero-meta { display: flex; flex-direction: column; gap: 5px; margin-top: 10px; padding-top: 9px; border-top: 1px dashed #d8e7de; font-size: 12.5px; color: #687a6f; line-height: 1.55; }
.nh-hero-meta b { margin-right: 6px; padding: 1px 6px; border-radius: 5px; background: #eef6f1; color: #3b6c53; font-size: 11.5px; font-weight: 600; }

/* ============ 标签导航 ============ */
.nh-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 6px;
  margin-bottom: 18px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid #e4ede7;
  box-shadow: 0 4px 14px rgba(38, 91, 66, 0.05);
}
.nh-tab {
  border: 0;
  background: transparent;
  padding: 9px 16px;
  border-radius: 10px;
  font-size: 14px;
  font-weight: 600;
  color: #60736a;
  cursor: pointer;
  transition: all 0.16s ease;
}
.nh-tab:hover { background: #f1f7f3; color: #2c654a; }
.nh-tab.on {
  background: linear-gradient(135deg, #2f7d5c 0%, #439a72 100%);
  color: #fff;
  font-weight: 700;
  box-shadow: 0 4px 12px rgba(47, 125, 92, 0.28);
}
.nh-tab em {
  display: inline-block;
  margin-left: 5px;
  padding: 0 6px;
  border-radius: 999px;
  background: #e07a4f;
  color: #fff;
  font-size: 11px;
  font-style: normal;
  line-height: 17px;
}

.nh-toast {
  margin-bottom: 14px;
  padding: 11px 15px;
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 500;
  box-shadow: 0 4px 12px rgba(38, 91, 66, 0.06);
}
.nh-toast.ok { background: #eaf7ee; color: #206744; border: 1px solid #c9e6d3; }
.nh-toast.err { background: #fff3f1; color: #a63f35; border: 1px solid #f1cbc5; }

/* ============ 通用卡片与标题 ============ */
.nh-page .card {
  border-radius: 14px;
  border: 1px solid #e6eee8;
  box-shadow: 0 4px 16px rgba(38, 91, 66, 0.055);
}
.nh-section-head { margin: 2px 0 14px; }
.nh-section-head h3 {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 5px;
  font-size: 18px;
  font-weight: 800;
  color: #284b3a;
  letter-spacing: 0.3px;
}
.nh-section-head h3::before {
  content: '';
  width: 4px;
  height: 17px;
  border-radius: 3px;
  background: linear-gradient(180deg, #3f9a72, #2f7d5c);
}
.nh-section-head p { margin: 0; font-size: 13.5px; color: #6a7b71; line-height: 1.7; }

/* ============ 服务清单卡片 ============ */
.nh-service-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(285px, 1fr)); gap: 16px; }
.nh-service-card {
  --accent: #2f7d5c;
  --accent-soft: #eaf6ef;
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 9px;
  padding: 18px 17px 15px;
  overflow: hidden;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}
.nh-service-card::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  height: 4px;
  background: linear-gradient(90deg, var(--accent), rgba(255, 255, 255, 0.25));
}
.nh-service-card:hover { transform: translateY(-3px); box-shadow: 0 12px 26px rgba(38, 91, 66, 0.11); }
.nh-service-card.svc-tone-1 { --accent: #3d7fa6; --accent-soft: #eaf4fb; }
.nh-service-card.svc-tone-2 { --accent: #7f6aa8; --accent-soft: #f2effa; }
.nh-service-card.svc-tone-3 { --accent: #c0803a; --accent-soft: #fdf4e8; }
.nh-service-card.svc-tone-4 { --accent: #4c8a83; --accent-soft: #eaf6f5; }
.nh-service-card.svc-tone-5 { --accent: #b26a58; --accent-soft: #fbefec; }
.nh-service-top { display: flex; align-items: center; gap: 11px; }
.nh-icon {
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  border-radius: 12px;
  background: var(--accent-soft);
  color: var(--accent);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 800;
}
.nh-service-title { flex: 1; min-width: 0; }
.nh-service-title h4 { margin: 0; font-size: 17px; font-weight: 800; color: #243f32; line-height: 1.4; white-space: normal; }
.nh-service-title small { color: #8b9a92; font-size: 12px; }
.nh-duration {
  display: inline-block;
  align-self: flex-start;
  max-width: 100%;
  box-sizing: border-box;
  padding: 4px 10px;
  border-radius: 7px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.5;
  white-space: normal;
  word-break: break-word;
}
.nh-service-content { margin: 1px 0 0; font-size: 13.5px; line-height: 1.75; color: #4f6258; }
.nh-detail-line {
  display: flex;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 8px;
  background: #f7faf8;
  border-left: 3px solid #d6e8dd;
  font-size: 12.5px;
  line-height: 1.65;
  color: #61736a;
}
.nh-detail-line b { flex-shrink: 0; color: #35664d; font-weight: 700; }
.nh-detail-line.notice { background: #fffaf2; border-left-color: #ebd4aa; }
.nh-detail-line.notice b { color: #8a6627; }
.nh-service-foot { margin-top: auto; padding-top: 7px; }
.nh-book-btn {
  width: 100%;
  padding: 9px 14px;
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 700;
  letter-spacing: 0.5px;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.nh-book-btn:hover { transform: translateY(-1px); box-shadow: 0 6px 14px rgba(47, 125, 92, 0.24); }

/* ============ 预约表单 ============ */
.nh-form-card { padding: 20px 20px 18px; }
.nh-book-steps {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 6px;
  margin: 0 0 15px;
  padding: 9px 12px;
  border-radius: 10px;
  background: #f7faf8;
  border: 1px solid #e8f0eb;
  font-size: 12.5px;
  color: #7b8b83;
}
.nh-book-steps span { display: inline-flex; align-items: center; gap: 5px; padding: 2px 4px; }
.nh-book-steps span i {
  width: 19px;
  height: 19px;
  border-radius: 50%;
  background: #e2eae5;
  color: #7d8c84;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-style: normal;
  font-size: 11px;
  font-weight: 700;
}
.nh-book-steps span.on { color: #2b6048; font-weight: 700; }
.nh-book-steps span.on i { background: #2f7d5c; color: #fff; }
.nh-book-steps em { flex: 1; min-width: 10px; height: 1px; background: #dce6e0; }
.nh-warn {
  margin-bottom: 13px;
  padding: 10px 13px;
  border-radius: 9px;
  background: #fff7e8;
  color: #8a6325;
  font-size: 13.5px;
  border: 1px solid #f0deb8;
  line-height: 1.6;
}
.nh-form-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(245px, 1fr)); gap: 13px 16px; }
.nh-field { display: flex; flex-direction: column; gap: 6px; font-size: 13px; color: #506458; }
.nh-field > span { font-weight: 600; color: #3f584b; }
.nh-field-full { grid-column: 1 / -1; }
.nh-field-btn { justify-content: flex-end; }
.nh-field .input {
  width: 100%;
  box-sizing: border-box;
  padding: 9px 11px;
  border-radius: 9px;
  border: 1px solid #dbe6df;
  background: #fbfdfc;
  color: #33483c;
  font-size: 13.5px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, background 0.15s ease;
}
.nh-field .input:focus,
.nh-note-field .input:focus,
.nh-eval-box .input:focus {
  outline: none;
  border-color: #4f9a73;
  background: #fff;
  box-shadow: 0 0 0 3px rgba(79, 154, 115, 0.13);
}
.nh-hint { font-size: 12px; color: #8a6a33; line-height: 1.5; }
.nh-mode-row { display: flex; flex-wrap: wrap; gap: 10px; }
.nh-mode {
  flex: 1;
  min-width: 195px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  padding: 10px 12px;
  border: 1.5px solid #dfe8e2;
  border-radius: 10px;
  cursor: pointer;
  background: #fbfdfb;
  transition: all 0.15s ease;
}
.nh-mode:hover { border-color: #a9cdb9; }
.nh-mode.on { border-color: #3f916c; background: linear-gradient(135deg, #f0f9f4, #f9fdfb); box-shadow: 0 3px 10px rgba(47, 125, 92, 0.09); }
.nh-mode.disabled { opacity: 0.5; cursor: not-allowed; }
.nh-mode input { margin: 0; accent-color: #2f7d5c; }
.nh-mode span { font-weight: 700; color: #2c5542; font-size: 13.5px; }
.nh-mode small { width: 100%; color: #7c8c83; font-size: 11.5px; line-height: 1.5; }
.nh-note-field { margin-top: 13px; }
.nh-selected {
  display: flex;
  flex-wrap: wrap;
  gap: 7px 16px;
  margin-top: 13px;
  padding: 10px 13px;
  border-radius: 10px;
  background: linear-gradient(90deg, #f1faf5, #fbfdfb);
  border: 1px solid #d9ebe0;
  color: #476253;
  font-size: 13px;
}
.nh-selected b { color: #226044; }
.nh-form-actions { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 15px; }
.nh-form-actions .btn { border-radius: 9px; padding: 9px 18px; font-weight: 600; }

.nh-flow-card { margin-top: 15px; padding: 15px 17px; background: #fbfdfb; }
.nh-flow-card h4 { margin: 0 0 9px; font-size: 14px; color: #355d49; font-weight: 700; }
.nh-flow { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 8px; font-size: 12.5px; color: #5b6f63; }
.nh-flow span { padding: 5px 9px; border-radius: 7px; background: #f1f7f3; color: #426552; font-weight: 500; }
.nh-flow i { color: #adc0b5; font-style: normal; }

/* ============ 空状态 ============ */
.nh-empty {
  padding: 28px 18px;
  color: #6c7c73;
  font-size: 14px;
  text-align: center;
  background: linear-gradient(180deg, #fbfdfb, #fff);
  border: 1px dashed #d3e2d7;
  line-height: 1.7;
}
.nh-empty.small { padding: 10px 0; font-size: 12.5px; text-align: left; border: 0; background: transparent; }

/* ============ 我的预约卡片 ============ */
.nh-visit-card {
  --visit-color: #d99a3f;
  position: relative;
  padding: 17px 19px 16px;
  margin-bottom: 15px;
  border-left: 4px solid var(--visit-color);
  transition: box-shadow 0.18s ease;
}
.nh-visit-card:hover { box-shadow: 0 9px 24px rgba(38, 91, 66, 0.1); }
.nh-visit-card.visit-scheduled { --visit-color: #4d86b5; }
.nh-visit-card.visit-active { --visit-color: #3f9a72; }
.nh-visit-card.visit-ok { --visit-color: #2f8a5f; }
.nh-visit-card.visit-muted { --visit-color: #b4bfb8; }
.nh-visit-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: flex-start; gap: 8px; }
.nh-visit-head h4 { margin: 0 0 4px; font-size: 17px; font-weight: 800; color: #254536; }
.nh-serve-mode {
  display: inline-block;
  margin-left: 7px;
  padding: 2px 9px;
  border-radius: 999px;
  background: #edf4ff;
  color: #3b6b9e;
  font-size: 11.5px;
  font-weight: 600;
  vertical-align: 2px;
}
.nh-status { padding: 4px 12px; border-radius: 999px; font-size: 12.5px; font-weight: 700; }
.nh-status.pending { background: #fff4e2; color: #9a641f; }
.nh-status.scheduled { background: #eaf3ff; color: #2f639c; }
.nh-status.active { background: #e7f7ef; color: #1f7049; }
.nh-status.ok { background: #e4f4ea; color: #1a6540; }
.nh-status.muted { background: #f0f1f0; color: #7d8881; }

.nh-cancel-box { margin: 11px 0 6px; padding: 9px 12px; border-radius: 9px; background: #f6f7f6; color: #768279; font-size: 13px; }
.nh-steps {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 6px;
  margin: 13px 0 9px;
  padding: 9px 11px;
  border-radius: 10px;
  background: #f8faf9;
}
.nh-step { display: inline-flex; align-items: center; gap: 5px; padding: 2px 7px; border-radius: 999px; font-size: 12px; color: #93a198; }
.nh-step i { width: 8px; height: 8px; border-radius: 50%; background: #d3ddd7; display: inline-block; }
.nh-step.done { color: #2f6b4e; background: #edf7f1; font-weight: 600; }
.nh-step.done i { background: #4d9a73; }
.nh-step.current { background: #def0e6; color: #1f5c40; font-weight: 800; box-shadow: 0 0 0 2px rgba(79, 154, 115, 0.18); }
.nh-steps em { flex: 1; min-width: 8px; height: 0; border-top: 2px solid #dfe8e2; font-size: 0; overflow: hidden; color: transparent; }
.nh-steps em.done { border-color: #8fc4a9; }
.nh-visit-info { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: #5d6f65; line-height: 1.65; }

.nh-trace-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
  padding-left: 15px;
  border-left: 2px solid #e1ebe4;
}
.nh-trace-line {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 8px;
  padding: 8px 11px;
  border-radius: 9px;
  background: #f8fbf9;
  font-size: 12.8px;
  color: #56695e;
  line-height: 1.6;
}
.nh-trace-line::before {
  content: '';
  position: absolute;
  left: -21px;
  top: 14px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #5b9d7b;
  box-shadow: 0 0 0 3px #e8f3ec;
}
.nh-trace-line b { padding: 1px 8px; border-radius: 999px; background: #e7f4ec; color: #256146; font-size: 12px; font-weight: 700; }
.nh-trace-line small { color: #8b9a92; font-size: 11.8px; }

.nh-eval-box {
  margin-top: 13px;
  padding: 14px;
  border-radius: 12px;
  background: linear-gradient(135deg, #fffbf1 0%, #fff6e4 100%);
  border: 1px solid #f0dfb8;
}
.nh-eval-title { font-size: 13.5px; font-weight: 700; color: #7c5a1e; margin-bottom: 9px; }
.nh-stars { display: flex; align-items: center; gap: 4px; margin-bottom: 9px; }
.nh-stars button { border: 0; background: transparent; font-size: 25px; color: #dcd5c6; cursor: pointer; padding: 0 2px; transition: transform 0.12s ease, color 0.12s ease; }
.nh-stars button:hover { transform: scale(1.15); }
.nh-stars button.on { color: #e0a23a; text-shadow: 0 2px 6px rgba(224, 162, 58, 0.28); }
.nh-stars span { margin-left: 6px; font-size: 12.5px; color: #8d7a54; }
.nh-eval-box textarea { width: 100%; box-sizing: border-box; margin-bottom: 9px; padding: 9px 11px; border-radius: 9px; border: 1px solid #eadab9; background: #fffdf8; font-family: inherit; font-size: 13.5px; }
.nh-eval-submit {
  padding: 9px 20px;
  border: 0;
  border-radius: 9px;
  background: linear-gradient(135deg, #dd9f40 0%, #c68029 100%);
  color: #fff;
  font-size: 13.5px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(198, 128, 41, 0.22);
}
.nh-eval-submit:hover { filter: brightness(1.04); }
.nh-eval-done {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 6px;
  margin-top: 11px;
  padding: 10px 12px;
  border-radius: 10px;
  background: linear-gradient(90deg, #f0f9f4, #f9fdfb);
  border: 1px solid #d9ebe0;
  color: #41604e;
  font-size: 13px;
  line-height: 1.65;
}
.nh-stars-text { color: #d99a2f; letter-spacing: 1px; }
.nh-eval-done small { color: #8b9b91; }

/* ============ 政策速查 ============ */
.nh-policy-form { padding: 20px 20px 18px; }
.nh-policy-result { margin-top: 14px; }
.nh-policy-summary {
  display: inline-block;
  margin: 0 0 12px;
  padding: 5px 12px;
  border-radius: 999px;
  background: #eef7f2;
  color: #2c6249;
  font-size: 13px;
  font-weight: 600;
}
.nh-policy-card {
  padding: 16px 18px;
  margin-bottom: 13px;
  border-left: 4px solid #e0b460;
  transition: box-shadow 0.18s ease;
}
.nh-policy-card:hover { box-shadow: 0 9px 24px rgba(38, 91, 66, 0.09); }
.nh-policy-head { display: flex; gap: 11px; align-items: center; margin-bottom: 10px; }
.nh-policy-icon {
  width: 40px;
  height: 40px;
  border-radius: 11px;
  background: linear-gradient(135deg, #fff3dd, #ffe8c2);
  color: #9a641f;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  font-weight: 800;
  flex-shrink: 0;
}
.nh-policy-head h4 { margin: 0 0 2px; font-size: 16px; font-weight: 800; color: #2f4e3e; }
.nh-policy-head small { color: #8a988f; font-size: 12px; line-height: 1.5; }
.nh-policy-line { display: flex; gap: 10px; padding: 6px 0; font-size: 13px; line-height: 1.7; color: #53655a; border-top: 1px dashed #eef2ef; }
.nh-policy-line:first-of-type { border-top: 0; }
.nh-policy-line b { flex-shrink: 0; width: 64px; color: #3b6650; font-weight: 700; }

/* ============ 老人档案 ============ */
.nh-archive-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 13px 15px;
  margin-bottom: 13px;
  font-size: 13.5px;
  color: #53665b;
}
.nh-archive-bar label { font-weight: 600; color: #3f584b; }
.nh-archive-bar .input { width: 220px; padding: 8px 11px; border-radius: 9px; border: 1px solid #dbe6df; background: #fbfdfc; }
.nh-archive-bar .btn { border-radius: 9px; padding: 8px 16px; font-weight: 600; }
.nh-archive-elder {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 14px 17px;
  margin-bottom: 13px;
  background: linear-gradient(90deg, #f4faf6, #fff);
}
.nh-avatar {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  background: linear-gradient(135deg, #dff1e7, #eef8f2);
  color: #276046;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
  font-weight: 800;
  flex-shrink: 0;
  box-shadow: inset 0 0 0 1px #cde5d7;
}
.nh-archive-elder p { margin: 2px 0 0; font-size: 12.5px; }
.nh-archive-stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(175px, 1fr)); gap: 12px; margin-bottom: 13px; }
.nh-archive-stats > div { padding: 14px 16px; display: flex; flex-direction: column; gap: 3px; border-top: 4px solid #4f8f70; background: linear-gradient(180deg, #fff, #fbfdfb); }
.nh-archive-stats .tone-canteen { border-top-color: #c88a3d; }
.nh-archive-stats .tone-neighbor { border-top-color: #4d7ea8; }
.nh-archive-stats .tone-nursing { border-top-color: #3f9a72; }
.nh-archive-stats strong { font-size: 27px; font-weight: 800; color: #2b4b3b; line-height: 1.2; }
.nh-archive-stats span { font-size: 13px; color: #4d6355; font-weight: 600; }
.nh-archive-stats small { font-size: 12px; color: #8b9a92; }
.nh-archive-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(265px, 1fr)); gap: 13px; }
.nh-archive-col { padding: 15px 16px; border-top: 3px solid #3f9a72; }
.nh-archive-col:nth-child(1) { border-top-color: #c88a3d; }
.nh-archive-col:nth-child(2) { border-top-color: #4d7ea8; }
.nh-archive-col h5 { margin: 0 0 9px; font-size: 14px; font-weight: 800; color: #335542; padding-bottom: 7px; border-bottom: 1px solid #edf2ee; }
.nh-record { padding: 8px 0; border-bottom: 1px dashed #eaf0ec; font-size: 12.8px; color: #586a60; line-height: 1.65; }
.nh-record:last-child { border-bottom: 0; padding-bottom: 0; }
.nh-record-head { display: flex; justify-content: space-between; gap: 8px; align-items: baseline; }
.nh-record-head b { color: #324f3e; font-size: 13px; }
.nh-mini-tag { flex-shrink: 0; padding: 1px 8px; border-radius: 999px; background: #edf5f0; color: #4f715e; font-size: 11.5px; font-weight: 600; }
.nh-record p { margin: 3px 0 0; }
.nh-record small { color: #8b9a92; font-size: 11.8px; }
.nh-record-eval { color: #946d29; font-weight: 500; }

@media (max-width: 820px) {
  .nh-hero { grid-template-columns: minmax(0, 1fr); padding: 18px 16px; }
  .nh-title { font-size: 23px; }
}
@media (max-width: 640px) {
  .nh-tabs { overflow: visible; flex-wrap: wrap; gap: 4px; padding: 5px; }
  .nh-tab { white-space: nowrap; flex: 1 1 auto; padding: 8px 10px; font-size: 13px; }
  .nh-steps { font-size: 11.5px; padding: 7px 8px; }
  .nh-book-steps { font-size: 11.5px; }
  .nh-book-steps em { display: none; }
  .nh-archive-bar .input { width: 100%; }
  .nh-flow i { display: none; }
}
</style>
