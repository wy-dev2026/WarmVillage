<template>
  <div class="page home-page" :class="'home-' + persona">
    <div v-if="loading" class="home-loading">
      <span class="loading-dot"></span>
      正在为您准备首页…
    </div>

    <template v-else>
      <section v-if="isElder" class="elder-hero">
        <div>
          <span class="hero-eyebrow">长辈关怀模式</span>
          <h1>您好，{{ displayName }}</h1>
          <p>点击下面的大卡片，就能使用服务并听到朗读。</p>
        </div>
        <div class="peace-seal" aria-hidden="true">
          <strong>平安</strong>
          <span>社区一直在您身边</span>
        </div>
      </section>

      <section v-else class="home-hero">
        <span class="hero-eyebrow">{{ isFamily ? '家属关怀首页' : '社区生活服务' }}</span>
        <h1>{{ isFamily ? '家人的平安，随时看得见' : '邻里相伴，让生活更有温度' }}</h1>
        <p>{{ isFamily ? '先看老人今日状态，再办理社区服务。' : '邻里互助、便民服务和社区活动，都在这里。' }}</p>
        <div class="hero-person">
          <span class="hero-avatar">{{ displayName.slice(0, 1) }}</span>
          <span>{{ displayName }}，欢迎回来</span>
        </div>
      </section>

      <section v-if="showReport" class="daily-report-section" :class="'dr-' + persona">
        <div class="dr-head">
          <div>
            <span class="section-kicker">智能日报</span>
            <h2>{{ isElder ? '我的专属智能日报' : '家人智能日报' }}</h2>
          </div>
          <div class="dr-dates" role="tablist" aria-label="选择日报日期">
            <button v-for="d in dateOptions" :key="d.date" type="button" class="dr-date"
                    :class="{ on: reportDate === d.date }" @click="loadReports(d.date)">{{ d.label }}</button>
          </div>
        </div>

        <div v-if="reportLoading" class="card dr-status">正在为您整理智能日报…</div>
        <div v-else-if="reportError" class="card dr-status err">
          {{ reportError }}
          <button type="button" class="dr-link-btn" @click="loadReports(reportDate)">重试</button>
        </div>
        <div v-else-if="!reports.length" class="card dr-status">
          {{ isElder ? '暂未找到您的老人档案，请联系社区网格员核对手机号。' : '暂未找到绑定的老人档案，日报暂无内容。' }}
        </div>

        <template v-else>
          <article v-if="isElder && primaryReport" class="card dr-card dr-elder-card"
                   :class="'risk-' + riskClass(primaryReport.riskLevel)">
            <div class="dr-card-head">
              <div class="dr-title-wrap">
                <span class="dr-avatar">{{ (primaryReport.elderlyName || '我').slice(0, 1) }}</span>
                <div>
                  <strong class="dr-name">{{ primaryReport.elderlyName || displayName }}的智能日报</strong>
                  <small class="dr-date-text">{{ reportDateLabel }}</small>
                </div>
              </div>
              <span class="dr-risk" :class="'risk-' + riskClass(primaryReport.riskLevel)">{{ primaryReport.riskLevel }}</span>
            </div>
            <p class="dr-summary dr-elder-summary">{{ primaryReport.summary }}</p>
            <div class="dr-tags">
              <span v-for="t in primaryReport.tags" :key="t.key" class="dr-tag" :class="'state-' + t.state">
                <i class="dr-tag-icon" aria-hidden="true">{{ tagIcon(t.state) }}</i>
                <span class="dr-tag-label">{{ t.label }}</span>
                <b>{{ t.text }}</b>
              </span>
            </div>
            <div v-if="consumptionBrief(primaryReport)" class="dr-elder-line">{{ consumptionBrief(primaryReport) }}</div>
            <div v-if="primaryReport.advice && primaryReport.advice.length" class="dr-elder-advice">
              <span>提醒</span>
              <ul>
                <li v-for="(a, i) in primaryReport.advice.slice(0, 2)" :key="i">{{ a }}</li>
              </ul>
            </div>
            <div class="dr-actions">
              <button type="button" class="dr-speak-btn" @click="speakReport(primaryReport)">朗读日报</button>
              <button type="button" class="dr-detail-btn" @click="openReport(primaryReport)">查看详情</button>
            </div>
          </article>

          <div v-else-if="!isElder" class="dr-family-list">
            <article v-for="r in sortedReports" :key="r.elderlyId" class="card dr-card dr-family-card"
                     :class="'risk-' + riskClass(r.riskLevel)">
              <div class="dr-card-head">
                <div class="dr-title-wrap">
                  <span class="dr-avatar">{{ (r.elderlyName || '老').slice(0, 1) }}</span>
                  <div>
                    <strong class="dr-name">{{ r.relation && r.relation !== '本人' ? r.relation + ' · ' : '' }}{{ r.elderlyName }}</strong>
                    <small class="dr-date-text">{{ reportDateLabel }}</small>
                  </div>
                </div>
                <span class="dr-risk" :class="'risk-' + riskClass(r.riskLevel)">{{ r.riskLevel }}</span>
              </div>
              <p class="dr-summary">{{ r.summary }}</p>
              <div class="dr-tags compact">
                <span v-for="t in r.tags" :key="t.key" class="dr-tag" :class="'state-' + t.state">
                  <i class="dr-tag-icon" aria-hidden="true">{{ tagIcon(t.state) }}</i>
                  <span class="dr-tag-label">{{ t.label }}</span>
                  <b>{{ t.text }}</b>
                </span>
              </div>
              <div class="dr-family-foot">
                <span class="dr-family-cost">
                  今日食堂消费 <b>¥{{ money(r.consumption && r.consumption.totalAmount) }}</b>
                  · 养老预约 {{ countNursing(r) }} 项
                  <template v-if="r.consumption && r.consumption.reservations && r.consumption.reservations.length">
                    · 食堂预约 {{ r.consumption.reservations.length }} 项
                  </template>
                </span>
                <button type="button" class="dr-detail-btn small" @click="openReport(r)">查看完整日报</button>
              </div>
            </article>
          </div>
        </template>
      </section>

      <section v-if="isElder" class="today-care-card" aria-label="今日概览">
        <span class="today-care-mark" aria-hidden="true">今</span>
        <div class="today-care-body">
          <span class="section-kicker">今日概览</span>
          <p class="today-care-line">
            <span v-for="(item, idx) in todayOverview" :key="item.key" class="today-care-unit">
              <span v-if="idx > 0" class="today-care-sep" aria-hidden="true">·</span>
              <router-link :to="item.to" class="today-care-item" :class="item.state">{{ item.text }}</router-link>
            </span>
          </p>
          <span class="today-care-hint">点每一项可以直接去办理</span>
        </div>
      </section>

      <section v-if="isElder && unconfirmed" class="elder-reminder">
        <span class="reminder-mark">药</span>
        <div>
          <strong>今天还有吃药提醒未确认</strong>
          <p>请按医嘱服药，确认后告诉家人您已吃药。</p>
        </div>
        <router-link :to="{ path: '/health', query: { tab: 'medicine' } }">去确认</router-link>
      </section>

      <section v-if="isFamily" class="elder-status-card">
        <div class="status-card-head">
          <div>
            <span class="section-kicker">老人状态卡</span>
            <h2>我家老人 · {{ elderStatus.length }} 位</h2>
          </div>
          <span class="status-pill" :class="summary.abnormal || summary.pending ? 'needs-attention' : 'all-safe'">
            {{ summary.pending ? '有待处理事项' : (summary.abnormal ? '有异常待处理' : '目前平安') }}
          </span>
        </div>

        <div class="status-metrics">
          <div class="status-metric call">
            <span>今日通话</span>
            <strong>{{ summary.answered }} / {{ summary.total }}</strong>
            <small>已接通老人</small>
          </div>
          <div class="status-metric abnormal">
            <span>异常事件</span>
            <strong>{{ summary.abnormal }}</strong>
            <small>未关闭异常</small>
          </div>
          <div class="status-metric receipt">
            <span>待社区处理</span>
            <strong>{{ summary.pending }}</strong>
            <small>由社区管理员跟进</small>
          </div>
        </div>

        <div class="status-people">
          <div v-for="e in elderStatus" :key="e.id" class="status-person">
            <div>
              <strong>{{ e.name }}</strong>
              <span>{{ e.address || '住址未填写' }}</span>
            </div>
            <div class="person-tags">
              <span class="mini-tag" :class="e.todayAnswered ? 'safe' : ''">{{ callText(e) }}</span>
              <span v-if="e.pendingCount" class="mini-tag warning">{{ e.pendingCount }} 条待处理</span>
              <span v-else-if="e.abnormalCount" class="mini-tag danger">{{ e.abnormalCount }} 条异常</span>
              <span v-else class="mini-tag safe">暂无异常</span>
            </div>
          </div>
        </div>

        <router-link class="status-detail-link" to="/guardian">
          查看守护详情 <span aria-hidden="true">→</span>
        </router-link>
        <router-link class="status-detail-link" to="/health">
          查看家人血压血糖趋势 <span aria-hidden="true">→</span>
        </router-link>
      </section>

      <section v-if="isElder" class="home-section elder-services">
        <div class="section-heading">
          <div>
            <span class="section-kicker">常用服务</span>
            <h2>您需要什么帮助？</h2>
          </div>
          <span class="voice-tip">点卡片会朗读</span>
        </div>
        <div class="elder-service-grid">
          <button v-for="card in elderCards" :key="card.title" type="button"
                  class="elder-service-card" :class="[card.tone, { 'help-card': card.action === 'help' }]"
                  :disabled="card.action === 'help' && helpSending" @click="activateElderCard(card)">
            <span v-if="card.badge" class="svc-badge">{{ card.badge }}</span>
            <span class="service-icon" aria-hidden="true">{{ card.icon }}</span>
            <span class="service-copy">
              <strong>{{ card.title }}</strong>
              <small>{{ card.action === 'help' && helpSending ? '正在发送求助…' : card.subtitle }}</small>
            </span>
            <span class="card-arrow" aria-hidden="true">→</span>
          </button>
        </div>
        <div v-if="helpResult" class="help-result" :class="{ error: helpError }" role="status">
          {{ helpResult }}
        </div>
      </section>

      <div v-if="helpConfirm" class="help-confirm-mask" role="dialog" aria-modal="true" aria-label="确认紧急求救">
        <div class="help-confirm-box">
          <span class="help-confirm-icon" aria-hidden="true">!</span>
          <h3>确定要紧急求救吗？</h3>
          <p>点击后立即通知社区管理员和网格员。<br />没有紧急情况请点“我再想想”。</p>
          <button type="button" class="help-confirm-ok" :disabled="helpSending" @click="confirmHelp">
            {{ helpSending ? '正在发送求助…' : '确定紧急求救' }}
          </button>
          <button type="button" class="help-confirm-cancel" :disabled="helpSending" @click="helpConfirm = false">我再想想</button>
        </div>
      </div>

      <template v-else>
        <section v-if="!isElder" class="home-section">
          <div class="section-heading">
            <div>
              <span class="section-kicker">{{ isFamily ? '便民与公益' : '公共服务' }}</span>
              <h2>{{ isFamily ? '社区服务' : '你想做什么？' }}</h2>
            </div>
            <span class="section-caption">服务到家，参与有礼</span>
          </div>
          <div class="public-service-grid">
            <router-link v-for="card in publicCards" :key="card.title" :to="card.to"
                         class="public-service-card" :class="card.tone">
              <span v-if="card.badge" class="svc-badge">{{ card.badge }}</span>
              <span class="service-icon" aria-hidden="true">{{ card.icon }}</span>
              <span class="service-copy">
                <strong>{{ card.title }}</strong>
                <small>{{ card.subtitle }}</small>
              </span>
              <span class="card-arrow" aria-hidden="true">→</span>
            </router-link>
          </div>
        </section>

        <section v-if="!isElder" class="card activity-preview">
          <div class="between">
            <div>
              <span class="section-kicker">邻里同乐</span>
              <h3 class="section-card-title">近期社区活动</h3>
            </div>
            <router-link class="text-link" to="/activities">全部活动 →</router-link>
          </div>
          <div v-if="!activities.length" class="empty-state">近期暂无报名中的活动</div>
          <router-link v-for="a in activities" :key="a.id" to="/activities" class="activity-row">
            <span class="activity-date">{{ shortDate(a.startTime) }}</span>
            <span class="activity-info">
              <strong>{{ a.title }}</strong>
              <small>{{ a.place }} · 剩余 {{ a.remain }} 个名额</small>
            </span>
            <span class="activity-go" aria-hidden="true">›</span>
          </router-link>
        </section>

      </template>
    </template>

    <div v-if="activeReport" class="dr-mask" @click.self="closeReport">
      <aside class="dr-drawer" role="dialog" aria-modal="true" :aria-label="(activeReport.elderlyName || '老人') + '的智能日报'">
        <div class="dr-drawer-head">
          <div>
            <span class="section-kicker">专属智能日报</span>
            <h3>{{ (activeReport.relation && activeReport.relation !== '本人' ? activeReport.relation + ' · ' : '') + activeReport.elderlyName }}</h3>
            <small>{{ activeReport.reportDate }} · {{ activeReport.generatedBy === 'AI' ? 'AI 润色生成' : '本地模板生成' }}</small>
          </div>
          <div class="dr-drawer-head-right">
            <span class="dr-risk" :class="'risk-' + riskClass(activeReport.riskLevel)">{{ activeReport.riskLevel }}</span>
            <button type="button" class="dr-close" aria-label="关闭日报" @click="closeReport">×</button>
          </div>
        </div>

        <div class="dr-drawer-body">
          <section class="dr-block dr-overview-block">
            <p class="dr-drawer-summary">{{ activeReport.summary }}</p>
            <div class="dr-dates small">
              <button v-for="d in dateOptions" :key="'dlg-' + d.date" type="button" class="dr-date"
                      :class="{ on: reportDate === d.date }" @click="loadReports(d.date)">{{ d.label }}</button>
            </div>
          </section>

          <section class="dr-block">
            <h4 class="dr-block-title">今日状态</h4>
            <div class="dr-detail-tags">
              <div v-for="t in activeReport.tags" :key="t.key" class="dr-detail-tag" :class="'state-' + t.state">
                <i class="dr-tag-icon" aria-hidden="true">{{ tagIcon(t.state) }}</i>
                <span class="dr-tag-label">{{ t.label }}</span>
                <b>{{ t.text }}</b>
              </div>
            </div>
          </section>

          <section class="dr-block">
            <h4 class="dr-block-title">今日消费与服务</h4>
            <div v-if="!hasConsumptionOrService(activeReport)" class="dr-empty">今天暂时没有消费和服务记录。</div>
            <template v-else>
              <div v-if="activeReport.consumption && activeReport.consumption.orders && activeReport.consumption.orders.length"
                   class="dr-consume-group">
                <div v-for="o in activeReport.consumption.orders" :key="'o' + o.id" class="dr-consume-item">
                  <div class="dr-consume-head">
                    <strong>食堂{{ o.mealTime }} · {{ o.orderTypeText }}</strong>
                    <span class="dr-money">¥{{ money(o.amount) }}</span>
                  </div>
                  <p class="dr-consume-dishes">{{ orderDishes(o) }}</p>
                  <small class="dr-consume-meta">下单 {{ o.createdTime }} · {{ o.payStatus }} · {{ o.status }}</small>
                </div>
              </div>
              <div v-if="activeReport.consumption && activeReport.consumption.reservations && activeReport.consumption.reservations.length"
                   class="dr-consume-group">
                <div v-for="rv in activeReport.consumption.reservations" :key="'rv' + rv.id" class="dr-consume-item">
                  <div class="dr-consume-head">
                    <strong>食堂预约 · {{ rv.dishName }} × {{ rv.quantity }}</strong>
                    <span class="dr-money">¥{{ money(rv.amount) }}</span>
                  </div>
                  <small class="dr-consume-meta">取餐 {{ rv.pickupStart || '—' }} - {{ rv.pickupEnd || '—' }} · {{ rv.status }}</small>
                </div>
              </div>
              <div v-if="activeReport.service && activeReport.service.nursing && activeReport.service.nursing.length"
                   class="dr-consume-group">
                <div v-for="n in activeReport.service.nursing" :key="'n' + n.id" class="dr-consume-item">
                  <div class="dr-consume-head">
                    <strong>养老预约 · {{ n.serviceName }}（{{ n.serveMode }}）</strong>
                    <span class="dr-status-text">{{ n.status }}</span>
                  </div>
                  <small class="dr-consume-meta">
                    {{ n.serviceDate }}<template v-if="n.endDate && n.endDate !== n.serviceDate"> 至 {{ n.endDate }}</template>
                    · {{ n.timeSlot }}<template v-if="n.rating"> · {{ n.rating }} 星 {{ n.evaluate }}</template>
                  </small>
                </div>
              </div>
              <div v-if="activeReport.service && activeReport.service.activities && activeReport.service.activities.length"
                   class="dr-consume-group">
                <div v-for="a in activeReport.service.activities" :key="'a' + a.id" class="dr-consume-item">
                  <div class="dr-consume-head">
                    <strong>活动报名 · {{ a.title }}</strong>
                    <span class="dr-status-text">{{ a.signedToday ? '今日报名' : (a.signinStatus || a.status) }}</span>
                  </div>
                  <small class="dr-consume-meta">{{ a.startTime }} · {{ a.place || '地点待定' }}</small>
                </div>
              </div>
              <div v-if="activeReport.consumption && Number(activeReport.consumption.totalAmount) > 0" class="dr-total-row">
                <span>今日食堂消费合计</span><strong>¥{{ money(activeReport.consumption.totalAmount) }}</strong>
              </div>
              <div v-if="activeReport.consumption && Number(activeReport.consumption.unpaidAmount) > 0" class="dr-total-row unpaid">
                <span>待支付订单</span><strong>¥{{ money(activeReport.consumption.unpaidAmount) }}</strong>
              </div>
            </template>
          </section>

          <section v-if="activeReport.advice && activeReport.advice.length" class="dr-block">
            <h4 class="dr-block-title">智能建议</h4>
            <ul class="dr-list">
              <li v-for="(a, i) in activeReport.advice" :key="i">{{ a }}</li>
            </ul>
          </section>

          <section v-if="activeReport.todos && activeReport.todos.length" class="dr-block">
            <h4 class="dr-block-title">明日提醒</h4>
            <ul class="dr-list">
              <li v-for="(t, i) in activeReport.todos" :key="i">{{ t }}</li>
            </ul>
          </section>

          <section v-if="activeReport.basis && activeReport.basis.length" class="dr-block">
            <details class="dr-basis">
              <summary>查看数据依据（{{ activeReport.basis.length }} 条）</summary>
              <ul class="dr-list basis">
                <li v-for="(b, i) in activeReport.basis" :key="i">{{ b }}</li>
              </ul>
            </details>
          </section>
        </div>

        <div class="dr-drawer-foot">
          <button v-if="isElder" type="button" class="dr-speak-btn" @click="speakReport(activeReport)">朗读日报</button>
          <button type="button" class="dr-detail-btn" @click="closeReport">关闭</button>
        </div>
      </aside>
    </div>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';
import { sendHelp as requestHelp } from '../sos';
import { activeOutageNotices } from '../outage';

function todayStr(offset) {
  const d = new Date();
  if (offset) { d.setDate(d.getDate() + offset); }
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}

export default {
  data() {
    return {
      loading: true,
      profile: {},
      activities: [],
      elderStatus: [],
      unconfirmed: false,
      todayState: { call: 'pending', bp: 'todo', lunch: 'todo', signed: 0, open: 0 },
      canteenToday: { date: '', dishes: [] },
      helpSending: false,
      helpResult: '',
      helpError: false,
      helpConfirm: false,
      reports: [],
      reportDate: todayStr(0),
      reportLoading: false,
      reportError: '',
      activeReport: null,
      notices: [],
      now: Date.now()
    };
  },
  computed: {
    user() { return store.user || {}; },
    displayName() { return this.user.realName || this.user.username || '居民'; },
    isElder() { return this.user.role === 'ELDER'; },
    linkedElderly() { return this.profile.linkedElderly || []; },
    isFamily() { return this.user.role === 'FAMILY' && this.linkedElderly.length > 0; },
    persona() { return this.isElder ? 'elder' : (this.isFamily ? 'family' : 'youth'); },
    showReport() { return this.isElder || this.isFamily; },
    dateOptions() {
      const arr = [];
      for (let i = 0; i < 7; i++) {
        const date = todayStr(-i);
        let label;
        if (i === 0) { label = '今天'; }
        else if (i === 1) { label = '昨天'; }
        else {
          const p = date.split('-');
          label = Number(p[1]) + '/' + Number(p[2]);
        }
        arr.push({ date, label });
      }
      return arr;
    },
    sortedReports() {
      const rank = { '有异常': 0, '需关注': 1, '平稳': 2 };
      return [...this.reports].sort((a, b) => {
        const ra = rank[a.riskLevel] === undefined ? 2 : rank[a.riskLevel];
        const rb = rank[b.riskLevel] === undefined ? 2 : rank[b.riskLevel];
        return ra - rb;
      });
    },
    primaryReport() { return this.reports.length ? this.reports[0] : null; },
    reportDateLabel() {
      const p = String(this.reportDate || '').split('-');
      if (p.length !== 3) { return this.reportDate || ''; }
      const label = Number(p[1]) + '月' + Number(p[2]) + '日';
      return this.reportDate === todayStr(0) ? '今天 · ' + label : label;
    },
    summary() {
      return this.elderStatus.reduce((s, e) => {
        s.answered += e.todayAnswered ? 1 : 0;
        s.abnormal += e.abnormalCount;
        s.pending += e.pendingCount;
        return s;
      }, { answered: 0, total: this.elderStatus.length, abnormal: 0, pending: 0 });
    },
    todayOverview() {
      const s = this.todayState;
      const callText = s.call === 'answered'
        ? '今天问安已接通'
        : (s.call === 'missed' ? '今天问安未接通' : '今天问安还没接通');
      const activityText = s.signed > 0
        ? `已报名 ${s.signed} 个活动`
        : (s.open > 0 ? `${s.open} 个活动报名中` : '近期暂无社区活动');
      return [
        {
          key: 'call', to: '/guardian', text: callText,
          state: s.call === 'answered' ? 'done' : (s.call === 'missed' ? 'warn' : 'todo')
        },
        {
          key: 'bp', to: '/health', text: s.bp === 'done' ? '血压已记录' : '血压该记录了',
          state: s.bp === 'done' ? 'done' : 'todo'
        },
        {
          key: 'lunch', to: '/canteen', text: s.lunch === 'done' ? '午餐已订' : '午餐还没订',
          state: s.lunch === 'done' ? 'done' : 'todo'
        },
        {
          key: 'activity', to: '/activities', text: activityText,
          state: s.signed > 0 ? 'done' : 'neutral'
        }
      ];
    },
    canteenSummary() {
      const dishes = this.canteenToday.dishes || [];
      if (!dishes.length) { return ''; }
      const lunch = dishes.filter(d => d.meal_type === '午餐');
      const dinner = dishes.filter(d => d.meal_type === '晚餐');
      const pick = lunch.length ? lunch : dinner;
      const names = [];
      pick.forEach(d => { if (names.length < 3 && !names.includes(d.name)) { names.push(d.name); } });
      const more = pick.length > names.length;
      const countText = lunch.length && dinner.length
        ? `今日午餐 ${lunch.length} 道 · 晚餐 ${dinner.length} 道`
        : `今日${lunch.length ? '午餐' : '晚餐'} ${pick.length} 道`;
      return `${countText}：${names.join('、')}${more ? ' 等' : ''}`;
    },
    canteenSubtitle() {
      return this.canteenSummary || '今日菜单待发布，可到店就餐或送餐上门';
    },
    outageCount() {
      return activeOutageNotices(this.notices, this.now).length;
    },
    convenienceSubtitle() {
      if (this.outageCount > 0) {
        return `停水停电紧急通知 ${this.outageCount} 条 · 便民电话一键拨打`;
      }
      return '社区通知公告 · 便民电话一键拨打';
    },
    publicCards() {
      return [
        { title: '社区食堂', subtitle: this.canteenSubtitle, icon: '餐', tone: 'tone-green', to: '/canteen' },
        { title: '社区养老', subtitle: '社区嵌入式养老服务中心：日间照料、助浴、康复、助餐、陪伴读报、喘息服务', icon: '养', tone: 'tone-blue', to: '/nursing' },
        { title: '便民信息', subtitle: this.convenienceSubtitle, icon: '便', tone: 'tone-green', to: '/convenience', badge: this.outageCount ? String(this.outageCount) : '' },
        { title: '邻里互助', subtitle: '居民点单、社区派单、能人接单', icon: '帮', tone: 'tone-orange', to: '/neighbor' },
        { title: '社区活动', subtitle: '义诊、课堂、兴趣活动', icon: '活', tone: 'tone-orange', to: '/activities' },
        { title: '智能客服', subtitle: '语音提问，政策一问就懂', icon: '问', tone: 'tone-purple', to: '/smartqa' }
      ];
    },
    elderCards() {
      return [
        {
          title: '社区食堂', subtitle: this.canteenSubtitle, icon: '餐', tone: 'tone-orange', to: '/canteen',
          speech: `社区食堂。${this.canteenSummary ? this.canteenSummary + '。' : ''}点进去可以选菜订餐，到店就餐或者送餐上门。`
        },
        {
          title: '便民信息', subtitle: this.convenienceSubtitle, icon: '便', tone: 'tone-green', to: '/convenience',
          badge: this.outageCount ? String(this.outageCount) : '',
          speech: '便民信息。查看社区通知公告、停水停电提醒，还可以查询并一键拨打便民电话。'
        },
        { title: '邻里互助', subtitle: '有事点单，社区能人上门帮忙', icon: '帮', tone: 'tone-orange', to: '/neighbor', speech: '邻里互助。家里有维修、陪诊、理发等难事，可以点单求助，社区能人上门帮忙。' },
        { title: '健康中心', subtitle: '吃药闹钟 + 血压血糖趋势', icon: '康', tone: 'tone-green', to: '/health', speech: '健康中心。设置吃药闹钟，录入血压血糖，查看变化趋势。' },
        { title: '平安守护', subtitle: '查看每日问安和异常消息', icon: '安', tone: 'tone-green', to: '/guardian', speech: '平安守护。查看每日问安和异常消息。' },
        { title: '智能客服', subtitle: '按住说话，问政策办事', icon: '问', tone: 'tone-purple', to: '/smartqa', speech: '智能客服。说出您的问题，我帮您查政策、讲流程。' },
        { title: '一键求助', subtitle: '有紧急情况，点这里通知社区', icon: '助', tone: 'tone-red', action: 'help', speech: '一键求助。正在通知社区管理员，请保持电话畅通。' }
      ];
    }
  },
  async mounted() {
    this.loadOutageNotices();
    this._noticeTimer = setInterval(() => { this.now = Date.now(); }, 30000);
    const menuTask = this.loadTodayMenu();
    try {
      const p = await api.get('/user/profile');
      this.profile = p.data || {};
      const reportTask = this.showReport ? this.loadReports(this.reportDate) : Promise.resolve();
      if (this.isElder) {
        const r = await api.get('/user/reminders').catch(() => null);
        this.unconfirmed = !!(r && r.data && r.data.unconfirmedMedicineToday);
        await this.loadTodayOverview();
      } else {
        if (this.isFamily) { await this.loadElderStatus(); }
        const a = await api.get('/activities', { status: '报名中' }).catch(() => ({ data: [] }));
        this.activities = (a.data || []).slice(0, 3);
      }
      await menuTask;
      await reportTask;
    } catch (e) {
      this.helpResult = e.message;
      this.helpError = true;
    } finally {
      this.loading = false;
    }
  },
  beforeUnmount() {
    clearInterval(this._noticeTimer);
  },
  methods: {
    async loadOutageNotices() {
      try {
        const res = await api.get('/notices');
        this.notices = res.data || [];
        this.now = Date.now();
      } catch (e) {
        this.notices = [];
      }
    },
    async loadTodayMenu() {
      const res = await api.get('/canteen/menu').catch(() => ({ data: {} }));
      const d = res.data || {};
      this.canteenToday = { date: d.date || '', dishes: d.dishes || [] };
    },
    async loadTodayOverview() {
      const elder = this.profile.elderly || this.linkedElderly[0] || {};
      const elderId = elder.id || 0;
      const healthParams = { days: 1 };
      if (elderId) { healthParams.elderlyId = elderId; }
      const callParams = elderId ? { elderlyId: elderId } : {};
      const [calls, health, orders, acts] = await Promise.all([
        api.get('/guardian/calls', callParams).catch(() => ({ data: [] })),
        api.get('/user/health-metrics', healthParams).catch(() => ({ data: {} })),
        api.get('/canteen/orders').catch(() => ({ data: {} })),
        api.get('/activities', { status: '' }).catch(() => ({ data: [] }))
      ]);
      const callList = (calls.data || []).filter(c => this.isToday(c.startTime || c.createdAt));
      let callState = 'pending';
      if (callList.some(c => c.answerType && c.answerType !== '未接听')) {
        callState = 'answered';
      } else if (callList.some(c => c.answerType === '未接听')) {
        callState = 'missed';
      }
      const records = (health.data && health.data.records) || [];
      const bpDone = records.some(r => r.metricType === '血压' && this.isToday(r.measureTime));
      const orderList = (orders.data && orders.data.list) || [];
      const lunchDone = orderList.some(o => this.isToday(o.created_at)
        && o.meal_time === '午餐' && o.status !== '已取消');
      const actList = Array.isArray(acts.data) ? acts.data : [];
      this.todayState = {
        call: callState,
        bp: bpDone ? 'done' : 'todo',
        lunch: lunchDone ? 'done' : 'todo',
        signed: actList.filter(a => a.signed).length,
        open: actList.filter(a => a.status === '报名中' && Number(a.remain) > 0).length
      };
    },
    async loadElderStatus() {
      this.elderStatus = await Promise.all(this.linkedElderly.map(async e => {
        const [calls, events] = await Promise.all([
          api.get('/guardian/calls', { elderlyId: e.id }).catch(() => ({ data: [] })),
          api.get('/guardian/events', { elderlyId: e.id }).catch(() => ({ data: [] }))
        ]);
        const todayCalls = (calls.data || []).filter(c => this.isToday(c.startTime || c.createdAt));
        const list = events.data || [];
        return {
          ...e,
          todayCalls,
          todayAnswered: todayCalls.some(c => c.answerType && c.answerType !== '未接听'),
          abnormalCount: list.filter(ev => Number(ev.level) > 1 && ev.status !== '已关闭').length,
          pendingCount: list.filter(ev => ev.status === '待回执').length
        };
      }));
    },
    isToday(value) {
      if (!value) { return false; }
      const d = new Date();
      const today = d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
      return String(value).slice(0, 10) === today;
    },
    callText(e) {
      if (!e.todayCalls.length) { return '今日暂未外呼'; }
      return e.todayAnswered ? '今日已接通' : '今日未接通';
    },
    shortDate(value) {
      if (!value) { return '近期'; }
      const text = String(value);
      return text.length >= 10 ? text.slice(5, 10).replace('-', '/') : text;
    },
    async loadReports(date) {
      if (!this.isElder && !this.isFamily) { return; }
      this.reportDate = date || this.reportDate || todayStr(0);
      this.reportLoading = true;
      this.reportError = '';
      try {
        const res = await api.get('/daily-reports', { date: this.reportDate });
        const list = (res.data && res.data.list) || [];
        this.reports = list;
        if (this.activeReport) {
          const keepId = Number(this.activeReport.elderlyId);
          this.activeReport = list.find(r => Number(r.elderlyId) === keepId) || null;
        }
      } catch (e) {
        this.reports = [];
        this.reportError = e.message || '日报加载失败';
        this.activeReport = null;
      } finally {
        this.reportLoading = false;
      }
    },
    openReport(report) { this.activeReport = report; },
    closeReport() { this.activeReport = null; },
    riskClass(level) {
      if (level === '有异常') { return 'alert'; }
      if (level === '需关注') { return 'warn'; }
      return 'ok';
    },
    tagIcon(state) {
      if (state === 'ok') { return '✓'; }
      if (state === 'alert') { return '!!'; }
      if (state === 'warn') { return '!'; }
      return '…';
    },
    money(v) { return Number(v || 0).toFixed(2); },
    countNursing(report) { return ((report.service && report.service.nursing) || []).length; },
    orderDishes(order) {
      return (order.items || []).map(it => it.dishName + '×' + it.quantity).join('、');
    },
    consumptionBrief(report) {
      const c = report.consumption || {};
      const bits = [];
      if (c.orders && c.orders.length) {
        const o = c.orders[0];
        bits.push(o.mealTime + '点了' + this.orderDishes(o) + '，共 ¥' + this.money(o.amount)
          + '（' + o.payStatus + ' · ' + o.status + '）');
        if (c.orders.length > 1) { bits.push('另有 ' + (c.orders.length - 1) + ' 笔食堂订单'); }
      }
      if (c.reservations && c.reservations.length) {
        const rv = c.reservations.find(x => x.status !== '已取消') || c.reservations[0];
        bits.push('食堂预约' + rv.dishName + '×' + rv.quantity + '（' + rv.status + '）');
      }
      if (Number(c.totalAmount) > 0) {
        bits.push('今日食堂消费 ¥' + this.money(c.totalAmount));
      }
      return bits.join('；');
    },
    hasConsumptionOrService(report) {
      const c = report.consumption || {};
      const s = report.service || {};
      return !!((c.orders && c.orders.length) || (c.reservations && c.reservations.length)
        || (s.nursing && s.nursing.length) || (s.activities && s.activities.length));
    },
    speakReport(report) {
      if (!report) { return; }
      const parts = [];
      parts.push((report.elderlyName || '您') + '的智能日报，' + this.reportDateLabel + '，状态' + report.riskLevel + '。');
      if (report.summary) { parts.push(report.summary); }
      if (report.consumption && Number(report.consumption.totalAmount) > 0) {
        parts.push('今日食堂消费合计 ' + this.money(report.consumption.totalAmount) + ' 元。');
      }
      if (report.advice && report.advice.length) {
        parts.push('建议：' + report.advice.join('；') + '。');
      }
      if (report.todos && report.todos.length) {
        parts.push('明日提醒：' + report.todos.join('；'));
      }
      this.speak(parts.join(' '));
    },
    speak(text) {
      if (!window.speechSynthesis || !text) { return; }
      window.speechSynthesis.cancel();
      const utterance = new SpeechSynthesisUtterance(text);
      utterance.lang = 'zh-CN';
      utterance.rate = 0.86;
      window.speechSynthesis.speak(utterance);
    },
    async activateElderCard(card) {
      this.speak(card.speech);
      if (card.action === 'help') {
        // 先弹出确认框，避免误触直接发出紧急求救
        this.helpResult = '';
        this.helpError = false;
        this.helpConfirm = true;
      } else {
        this.$router.push(card.to);
      }
    },
    async confirmHelp() {
      this.helpConfirm = false;
      await this.sendHelp();
      if (this.helpResult) { this.$el.scrollIntoView({ behavior: 'smooth', block: 'center' }); }
    },
    async sendHelp() {
      const elderly = this.profile.elderly || {};
      if (!elderly.id) {
        this.helpResult = '未找到您的老人档案，请联系社区网格员。';
        this.helpError = true;
        return;
      }
      this.helpSending = true;
      this.helpResult = '';
      const r = await requestHelp(this.profile);
      this.helpResult = r.msg;
      this.helpError = !r.ok;
      if (r.ok) { this.speak(r.msg); } else { this.speak('求助发送失败，请立即拨打社区电话。'); }
      this.helpSending = false;
    }
  }
};
</script>

<style scoped>
.svc-badge {
  position: absolute; top: 12px; right: 12px; z-index: 1;
  min-width: 22px; height: 22px; padding: 0 7px; box-sizing: border-box;
  display: inline-grid; place-items: center;
  border-radius: 999px; background: #d9382f; color: #fff;
  font-size: 12.5px; font-weight: 800; font-style: normal; line-height: 1;
  box-shadow: 0 2px 8px rgba(190, 55, 40, 0.28);
}
.elder-service-card .svc-badge { top: 16px; right: 16px; min-width: 28px; height: 28px; font-size: 16px; }
.honor-board { margin-top: 16px; }
.honor-row { display: flex; align-items: center; gap: 10px; padding: 9px 0; border-top: 1px solid #eef2f0; }
.honor-rank {
  width: 22px; height: 22px; border-radius: 50%; background: #f0f7f3; color: #2f7a55;
  font-size: 12px; display: flex; align-items: center; justify-content: center;
}
.honor-name { flex: 1; color: #1d3b33; }
.honor-name small { color: #8aa397; }
.honor-hours { color: #2f7a55; font-weight: 600; font-size: 13px; }

.today-care-card {
  display: flex; align-items: flex-start; gap: 16px;
  margin-top: 22px; padding: 20px 22px;
  border: 2px solid #cfe5da; border-radius: 18px;
  background: #f1faf5; color: #214a3d;
}
.today-care-mark {
  flex: 0 0 auto; width: 52px; height: 52px;
  display: grid; place-items: center; border-radius: 15px;
  background: #2f8972; color: #fff; font-size: 25px; font-weight: 800;
}
.today-care-body { min-width: 0; flex: 1; }
.today-care-body .section-kicker { color: #2f7a66; font-size: 15px; }
.today-care-line {
  margin: 6px 0 0; display: flex; flex-wrap: wrap; align-items: center;
  gap: 4px 2px; font-size: 21px; line-height: 1.85; font-weight: 650;
}
.today-care-unit { display: inline-flex; align-items: center; gap: 2px; }
.today-care-sep { margin: 0 8px; color: #9db8ad; font-weight: 700; }
.today-care-item {
  color: #1f6b57; text-decoration: none;
  border-bottom: 2px solid transparent; transition: border-color .15s ease;
}
.today-care-item:hover { border-bottom-color: #2f8972; }
.today-care-item.done { color: #4f7768; font-weight: 600; }
.today-care-item.todo { color: #a76212; }
.today-care-item.warn { color: #b23e38; }
.today-care-item.neutral { color: #456b5f; }
.today-care-hint { display: block; margin-top: 4px; font-size: 15px; color: #769187; }

/* ---------- 智能日报 ---------- */
.daily-report-section { margin-top: 22px; }
.dr-head { display: flex; justify-content: space-between; align-items: flex-end; gap: 12px; flex-wrap: wrap; margin-bottom: 12px; }
.dr-head h2 { margin: 4px 0 0; font-size: 22px; color: #21382f; }
.dr-dates { display: flex; flex-wrap: wrap; gap: 6px; }
.dr-date { padding: 6px 12px; border: 1px solid #dbe8e2; border-radius: 999px; background: #fff; color: #557066; font-size: 12.5px; font-weight: 650; cursor: pointer; }
.dr-date.on { background: #1f6b57; border-color: #1f6b57; color: #fff; }
.dr-dates.small .dr-date { font-size: 12px; padding: 5px 10px; }
.dr-status { padding: 20px 22px; color: #7f9489; font-size: 14px; }
.dr-status.err { color: #b4423e; }
.dr-link-btn { margin-left: 8px; border: 0; background: none; color: #1f6b57; font-weight: 700; text-decoration: underline; cursor: pointer; }
.dr-card { padding: 20px 22px; border: 1px solid #dfeae4; border-left: 5px solid #4ca88a; border-radius: 18px; background: #fff; box-shadow: 0 10px 26px rgba(28, 72, 58, .06); }
.dr-card.risk-warn { border-left-color: #d79a3c; }
.dr-card.risk-alert { border-left-color: #c4554d; background: #fffafa; }
.dr-card-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.dr-title-wrap { display: flex; align-items: center; gap: 11px; min-width: 0; }
.dr-avatar { flex: 0 0 auto; width: 42px; height: 42px; display: grid; place-items: center; border-radius: 50%; background: #e8f4ee; color: #1f6b57; font-size: 18px; font-weight: 800; }
.dr-name { display: block; font-size: 17px; color: #1d3b33; line-height: 1.4; }
.dr-date-text { display: block; margin-top: 2px; font-size: 12px; color: #84978e; }
.dr-risk { flex: 0 0 auto; padding: 4px 12px; border-radius: 999px; font-size: 12.5px; font-weight: 750; }
.dr-risk.risk-ok { background: #e5f5ed; color: #247657; }
.dr-risk.risk-warn { background: #fff2d9; color: #9b681c; }
.dr-risk.risk-alert { background: #fde9e7; color: #b4423e; }
.dr-summary { margin: 12px 0 0; font-size: 15px; line-height: 1.75; color: #35524a; }
.dr-elder-summary { font-size: 20px; line-height: 1.8; font-weight: 600; color: #23483d; }
.dr-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px; }
.dr-tag { display: inline-flex; align-items: center; gap: 6px; padding: 6px 11px; border-radius: 10px; background: #f2f7f4; border: 1px solid #e3ede8; font-size: 13px; color: #355647; }
.dr-tag-icon { display: inline-grid; place-items: center; width: 18px; height: 18px; border-radius: 50%; font-style: normal; font-size: 11px; font-weight: 800; background: #dbe8e2; color: #557066; }
.dr-tag-label { color: #7c9086; font-size: 12px; }
.dr-tag b { font-weight: 700; }
.dr-tag.state-ok .dr-tag-icon { background: #d7efe2; color: #1f6b4f; }
.dr-tag.state-warn { background: #fff7e8; border-color: #f2e3c4; }
.dr-tag.state-warn .dr-tag-icon { background: #f6dca9; color: #8a5a16; }
.dr-tag.state-alert { background: #fdeceb; border-color: #f4cfcc; }
.dr-tag.state-alert .dr-tag-icon { background: #f2bcb8; color: #8f2d28; }
.dr-tag.state-pending .dr-tag-icon { background: #e3ebef; color: #5a7381; }
.dr-elder-line { margin-top: 14px; padding: 12px 14px; border-radius: 12px; background: #fff8ee; border: 1px solid #f1e3ca; color: #7a531f; font-size: 15px; line-height: 1.7; }
.dr-elder-advice { margin-top: 12px; padding: 12px 14px; border-radius: 12px; background: #f2f8f5; border: 1px solid #dfece5; display: flex; gap: 10px; align-items: flex-start; }
.dr-elder-advice > span { flex: 0 0 auto; padding: 2px 8px; border-radius: 7px; background: #1f6b57; color: #fff; font-size: 12px; font-weight: 700; margin-top: 2px; }
.dr-elder-advice ul { margin: 0; padding-left: 18px; font-size: 15px; line-height: 1.75; color: #325246; }
.dr-actions { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 16px; }
.dr-speak-btn, .dr-detail-btn { min-height: 44px; padding: 0 20px; border-radius: 12px; font-size: 15px; font-weight: 750; cursor: pointer; }
.dr-speak-btn { border: 1px solid #2f8972; background: #fff; color: #1f6b57; }
.dr-detail-btn { border: 0; background: #1f6b57; color: #fff; }
.dr-detail-btn.small { min-height: 38px; padding: 0 15px; font-size: 13px; border-radius: 10px; }
.dr-family-list { display: flex; flex-direction: column; gap: 14px; }
.dr-family-foot { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 14px; }
.dr-family-cost { font-size: 13px; color: #6d8277; line-height: 1.6; }
.dr-family-cost b { color: #c2672c; font-size: 15px; }

.dr-mask { position: fixed; inset: 0; z-index: 100; background: rgba(20, 42, 35, .42); display: flex; justify-content: flex-end; }
.dr-drawer { width: min(520px, 100%); height: 100%; background: #fff; display: flex; flex-direction: column; box-shadow: -18px 0 50px rgba(18, 45, 36, .22); }
.dr-drawer-head { display: flex; justify-content: space-between; gap: 12px; padding: 20px 22px 16px; border-bottom: 1px solid #e8f0ec; }
.dr-drawer-head h3 { margin: 4px 0 3px; font-size: 21px; color: #1d3b33; }
.dr-drawer-head small { font-size: 12px; color: #84978e; }
.dr-drawer-head-right { display: flex; align-items: flex-start; gap: 8px; }
.dr-close { border: 0; background: #f2f7f4; width: 32px; height: 32px; border-radius: 50%; font-size: 22px; line-height: 1; color: #6d8277; cursor: pointer; }
.dr-drawer-body { flex: 1; overflow-y: auto; padding: 18px 22px 22px; }
.dr-block { padding: 14px 0; border-bottom: 1px solid #eef4f1; }
.dr-block:last-child { border-bottom: 0; }
.dr-block-title { margin: 0 0 10px; font-size: 14px; font-weight: 750; color: #2f6f5c; letter-spacing: .5px; }
.dr-overview-block { padding-top: 0; }
.dr-drawer-summary { margin: 0 0 12px; font-size: 16px; line-height: 1.85; color: #2d4a41; }
.dr-detail-tags { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.dr-detail-tag { display: flex; align-items: center; gap: 7px; padding: 9px 11px; border-radius: 11px; background: #f5f9f7; border: 1px solid #e4eee9; font-size: 13.5px; color: #355647; }
.dr-detail-tag.state-warn { background: #fff8eb; border-color: #f1e2c5; }
.dr-detail-tag.state-alert { background: #fdeeed; border-color: #f4cfcc; }
.dr-detail-tag b { margin-left: auto; font-weight: 700; text-align: right; }
.dr-consume-group + .dr-consume-group { margin-top: 10px; }
.dr-consume-item { padding: 10px 12px; border-radius: 11px; background: #f6faf8; border: 1px solid #e8f0ec; margin-top: 8px; }
.dr-consume-head { display: flex; justify-content: space-between; gap: 10px; align-items: baseline; font-size: 14px; color: #2b463c; }
.dr-money { color: #c2672c; font-weight: 800; white-space: nowrap; }
.dr-status-text { color: #1f6b57; font-size: 12.5px; font-weight: 700; white-space: nowrap; }
.dr-consume-dishes { margin: 5px 0 3px; font-size: 13.5px; color: #4f665c; line-height: 1.6; }
.dr-consume-meta { display: block; font-size: 12px; color: #84978e; line-height: 1.55; }
.dr-total-row { display: flex; justify-content: space-between; align-items: center; margin-top: 10px; padding: 10px 12px; border-radius: 10px; background: #fff8ee; color: #7a531f; font-size: 13.5px; }
.dr-total-row strong { font-size: 18px; color: #c2672c; }
.dr-total-row.unpaid { background: #fff4f2; color: #a4403b; }
.dr-total-row.unpaid strong { font-size: 15px; color: #a4403b; }
.dr-list { margin: 0; padding-left: 20px; font-size: 14px; line-height: 1.8; color: #3b574c; }
.dr-list li + li { margin-top: 4px; }
.dr-list.basis { margin-top: 8px; font-size: 12.5px; color: #71857b; }
.dr-empty { padding: 12px; text-align: center; border-radius: 10px; background: #f5f9f7; color: #8ea197; font-size: 13px; }
.dr-basis summary { font-size: 13px; font-weight: 700; color: #2f6f5c; cursor: pointer; }
.dr-drawer-foot { display: flex; justify-content: flex-end; gap: 10px; padding: 14px 22px; border-top: 1px solid #e8f0ec; background: #fbfdfc; }

:global(.elder-mode) .dr-elder-summary { font-size: 22px; line-height: 1.85; }
:global(.elder-mode) .dr-tag { font-size: 17px; padding: 9px 12px; }
:global(.elder-mode) .dr-tag-label { font-size: 15px; }
:global(.elder-mode) .dr-elder-line, :global(.elder-mode) .dr-elder-advice ul { font-size: 18px; }
:global(.elder-mode) .dr-speak-btn, :global(.elder-mode) .dr-detail-btn { min-height: 52px; font-size: 20px; padding: 0 24px; }

@media (max-width: 640px) {
  .dr-card { padding: 16px; }
  .dr-elder-summary { font-size: 17px; }
  .dr-detail-tags { grid-template-columns: 1fr; }
  .dr-drawer-head, .dr-drawer-body, .dr-drawer-foot { padding-left: 16px; padding-right: 16px; }
}
</style>
