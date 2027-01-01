<template>
  <div class="ci">
    <div class="ci-subtabs">
      <button type="button" class="ci-subtab" :class="{ on: subTab === 'notices' }" @click="switchSub('notices')">
        通知公告<em v-if="activeEmergencyCount">{{ activeEmergencyCount }}</em>
      </button>
      <button type="button" class="ci-subtab" :class="{ on: subTab === 'phones' }" @click="switchSub('phones')">
        便民电话
      </button>
    </div>

    <!-- ============ 通知公告（含停水停电） ============ -->
    <template v-if="subTab === 'notices'">
      <div class="ci-type-row">
        <button v-for="t in noticeTypes" :key="t" type="button" class="ci-type-pill" :class="{ on: typeFilter === t }" @click="typeFilter = t">
          {{ t }}
        </button>
      </div>

      <div v-if="noticesLoading" class="card muted">正在加载通知公告…</div>
      <div v-else-if="!filteredNotices.length" class="card muted">暂无{{ typeFilter === '全部' ? '' : typeFilter }}公告。</div>
      <div v-else class="ci-notice-list">
        <article
          v-for="n in filteredNotices"
          :key="n.id"
          class="card ci-notice"
          :class="{
            'is-emergency': isActiveEmergency(n),
            'is-expired': noticeState(n) === 'expired'
          }"
        >
          <div class="ci-notice-head">
            <div class="ci-notice-tags">
              <span v-if="n.level" class="ci-level" :class="'lv-' + levelClass(n.level)">{{ n.level }}</span>
              <span class="ci-ntype">{{ n.type || '社区通知' }}</span>
              <span v-if="n.pinned" class="ci-pin">置顶</span>
              <span v-if="noticeState(n) === 'expired'" class="ci-state expired">已结束</span>
              <span v-else-if="noticeState(n) === 'upcoming'" class="ci-state upcoming">{{ remainText(n) }}</span>
              <span v-else-if="remainText(n)" class="ci-state active">{{ remainText(n) }}</span>
            </div>
            <button type="button" class="ci-speak" :class="{ on: speakingKey === 'notice-' + n.id }" @click="toggleSpeak('notice-' + n.id, noticeSpeech(n))">
              {{ speakingKey === 'notice-' + n.id ? '停止朗读' : '读给我听' }}
            </button>
          </div>

          <h4 class="ci-notice-title">{{ n.title }}</h4>

          <div class="ci-notice-meta">
            <span v-if="n.area"><b>影响范围</b>{{ n.area }}</span>
            <span v-if="effStart(n) || effEnd(n)"><b>生效时间</b>{{ rangeText(n) }}</span>
            <span v-if="n.issuer">{{ n.issuer }}</span>
            <span v-if="pubOf(n)">发布于 {{ pubOf(n) }}</span>
          </div>

          <p class="ci-notice-content" :class="{ collapsed: expandedId !== n.id }">{{ n.content || '暂无详细内容' }}</p>
          <button v-if="(n.content || '').length > 90" type="button" class="ci-expand" @click="expandedId = expandedId === n.id ? null : n.id">
            {{ expandedId === n.id ? '收起' : '展开全文' }}
          </button>
        </article>
      </div>
    </template>

    <!-- ============ 便民电话 ============ -->
    <template v-else>
      <div class="card ci-emergency-card">
        <div class="ci-emergency-head">
          <h4>紧急求助电话</h4>
          <small>遇到紧急情况请直接拨打，并在电话中说明所在楼栋单元</small>
        </div>
        <div class="ci-emergency-grid">
          <a v-for="e in emergencyNumbers" :key="e.phone" class="ci-emergency-item" :href="'tel:' + e.phone">
            <strong>{{ e.phone }}</strong>
            <span>{{ e.name }}</span>
            <small>{{ e.desc }}</small>
          </a>
        </div>
        <div class="ci-emergency-actions">
          <button type="button" class="ci-speak" :class="{ on: speakingKey === 'emergency' }" @click="toggleSpeak('emergency', emergencySpeech)">
            {{ speakingKey === 'emergency' ? '停止朗读' : '读给我听' }}
          </button>
        </div>
      </div>

      <div class="ci-phone-toolbar">
        <div class="ci-phone-search">
          <input v-model.trim="contactQuery" maxlength="40" placeholder="搜索名称、电话、单位或服务内容" />
        </div>
        <div class="ci-type-row">
          <button v-for="c in contactCategories" :key="c" type="button" class="ci-type-pill" :class="{ on: contactCategory === c }" @click="contactCategory = c">
            {{ c }}
          </button>
        </div>
      </div>

      <div v-if="contactsLoading && !contacts.length" class="card muted">正在加载便民电话…</div>
      <div v-else-if="!filteredContacts.length" class="card muted">没有找到符合条件的便民电话，可更换分类或关键词。</div>
      <div v-else class="ci-contact-grid">
        <article v-for="c in filteredContacts" :key="c.id" class="card ci-contact">
          <div class="ci-contact-head">
            <div>
              <span class="ci-ctag">{{ c.category || '社区服务' }}</span>
              <h4>{{ c.name }}</h4>
            </div>
            <button type="button" class="ci-speak" :class="{ on: speakingKey === 'contact-' + c.id }" @click="toggleSpeak('contact-' + c.id, contactSpeech(c))">
              {{ speakingKey === 'contact-' + c.id ? '停止朗读' : '读给我听' }}
            </button>
          </div>
          <a class="ci-phone-big" :href="'tel:' + (c.phone || '')">{{ c.phone }}</a>
          <div class="ci-contact-info">
            <p v-if="c.org"><b>所属单位</b>{{ c.org }}</p>
            <p v-if="c.service_area"><b>服务范围/时段</b>{{ c.service_area }}</p>
            <p v-if="c.remark"><b>服务内容</b>{{ c.remark }}</p>
          </div>
          <a class="btn primary ci-call-btn" :href="'tel:' + (c.phone || '')">一键拨打</a>
        </article>
      </div>
    </template>
  </div>
</template>

<script>
import api from '../api';

function parseTimeLocal(str) {
  if (!str) { return 0; }
  const t = new Date(String(str).replace(/-/g, '/')).getTime();
  return isNaN(t) ? 0 : t;
}
function getEffStart(n) {
  return (n && (n.effectiveStart || n.effective_start)) || '';
}
function getEffEnd(n) {
  return (n && (n.effectiveEnd || n.effective_end)) || '';
}
function getPubDate(n) {
  return (n && (n.pubDate || n.pub_date)) || '';
}

export default {
  name: 'ConvenienceInfo',
  props: {
    notices: { type: Array, default: () => [] },
    noticesLoading: { type: Boolean, default: false },
    focusSub: { type: String, default: 'notices' }
  },
  data() {
    return {
      subTab: 'notices',
      typeFilter: '全部',
      noticeTypes: ['全部', '停水停电', '社区通知', '政策宣传', '反诈科普', '政策文件'],
      expandedId: null,
      now: Date.now(),
      contacts: [],
      contactsLoaded: false,
      contactsLoading: false,
      contactQuery: '',
      contactCategory: '全部',
      speakingKey: '',
      emergencyNumbers: [
        { phone: '119', name: '火警', desc: '火灾、被困救援' },
        { phone: '110', name: '报警', desc: '治安、人身安全求助' },
        { phone: '120', name: '急救', desc: '突发疾病、外伤急救' },
        { phone: '12345', name: '政务服务热线', desc: '政务咨询与投诉建议' }
      ]
    };
  },
  computed: {
    filteredNotices() {
      const list = (this.notices || []).filter(n => this.typeFilter === '全部' || n.type === this.typeFilter);
      const weight = (n) => {
        const st = this.noticeState(n);
        if (st === 'expired') { return 9; }
        if (n.pinned) { return 0; }
        if (n.level === '紧急') { return 1; }
        if (n.level === '重要') { return 2; }
        if (st === 'active') { return 3; }
        return 4;
      };
      return list.slice().sort((a, b) => {
        const wa = weight(a);
        const wb = weight(b);
        if (wa !== wb) { return wa - wb; }
        const ta = parseTimeLocal(getEffStart(a)) || parseTimeLocal(getPubDate(a));
        const tb = parseTimeLocal(getEffStart(b)) || parseTimeLocal(getPubDate(b));
        return tb - ta || Number(b.id) - Number(a.id);
      });
    },
    activeEmergencyCount() {
      return (this.notices || []).filter(n => this.isActiveEmergency(n)).length;
    },
    contactCategories() {
      const base = ['全部', '社区服务', '医疗健康', '生活服务', '维修开锁', '其他'];
      (this.contacts || []).forEach(c => {
        const cat = c.category || '社区服务';
        if (base.indexOf(cat) < 0) { base.push(cat); }
      });
      return base;
    },
    filteredContacts() {
      const kw = (this.contactQuery || '').toLowerCase();
      return (this.contacts || []).filter(c => {
        if (this.contactCategory !== '全部' && (c.category || '社区服务') !== this.contactCategory) { return false; }
        if (!kw) { return true; }
        const hay = [c.name, c.phone, c.org, c.service_area, c.remark, c.category].join(' ').toLowerCase();
        return hay.indexOf(kw) >= 0;
      });
    },
    emergencySpeech() {
      return '紧急求助电话：火警 119，报警 110，急救 120，政务服务热线 12345。';
    }
  },
  watch: {
    focusSub(val) {
      if (val) { this.subTab = val; }
      if (val === 'phones') { this.ensureContacts(); }
    }
  },
  mounted() {
    this._timer = setInterval(() => { this.now = Date.now(); }, 1000);
  },
  beforeUnmount() {
    clearInterval(this._timer);
    this.stopSpeak();
  },
  methods: {
    showNotices() {
      this.subTab = 'notices';
    },
    switchSub(key) {
      this.subTab = key;
      if (key === 'phones') { this.ensureContacts(); }
    },
    async ensureContacts() {
      if (this.contactsLoaded || this.contactsLoading) { return; }
      this.contactsLoading = true;
      try {
        const res = await api.get('/convenience/contacts');
        this.contacts = res.data || [];
        this.contactsLoaded = true;
      } catch (e) {
        this.$emit('toast', e.message || '便民电话加载失败', 'err');
      } finally {
        this.contactsLoading = false;
      }
    },
    parseTime(str) {
      return parseTimeLocal(str);
    },
    effStart(n) { return getEffStart(n); },
    effEnd(n) { return getEffEnd(n); },
    pubOf(n) { return getPubDate(n); },
    noticeState(n) {
      const now = this.now;
      const start = parseTimeLocal(getEffStart(n));
      const end = parseTimeLocal(getEffEnd(n));
      if (end && now > end) { return 'expired'; }
      if (start && now < start) { return 'upcoming'; }
      if (end || start) { return 'active'; }
      return 'normal';
    },
    isActiveEmergency(n) {
      if (!n || n.type !== '停水停电') { return false; }
      const st = this.noticeState(n);
      return st === 'active' || st === 'normal';
    },
    fmtRemain(ms) {
      const sec = Math.max(0, Math.floor(ms / 1000));
      const d = Math.floor(sec / 86400);
      const h = Math.floor((sec % 86400) / 3600);
      const m = Math.floor((sec % 3600) / 60);
      if (d > 0) { return d + ' 天 ' + h + ' 小时'; }
      if (h > 0) { return h + ' 小时 ' + m + ' 分'; }
      if (m > 0) { return m + ' 分钟'; }
      return '不足 1 分钟';
    },
    remainText(n) {
      const now = this.now;
      const start = parseTimeLocal(getEffStart(n));
      const end = parseTimeLocal(getEffEnd(n));
      if (end && now <= end && (!start || now >= start)) { return '距结束 ' + this.fmtRemain(end - now); }
      if (start && now < start) { return '距开始 ' + this.fmtRemain(start - now); }
      return '';
    },
    rangeText(n) {
      const s = getEffStart(n) ? String(getEffStart(n)).slice(5) : '';
      const e = getEffEnd(n) ? String(getEffEnd(n)).slice(5) : '';
      if (s && e) { return s + ' 至 ' + e; }
      if (s) { return s + ' 起'; }
      if (e) { return '至 ' + e; }
      return '';
    },
    levelClass(level) {
      if (level === '紧急') { return 'urgent'; }
      if (level === '重要') { return 'important'; }
      return 'normal';
    },
    noticeSpeech(n) {
      const parts = [];
      parts.push((n.level || '') + (n.type || '') + '：' + (n.title || ''));
      if (n.area) { parts.push('影响范围：' + n.area); }
      if (getEffStart(n) || getEffEnd(n)) { parts.push('生效时间：' + this.rangeText(n)); }
      if (n.content) { parts.push(n.content); }
      if (n.issuer) { parts.push('发布单位：' + n.issuer); }
      return parts.join('。');
    },
    contactSpeech(c) {
      const parts = [c.name || ''];
      if (c.phone) { parts.push('电话：' + String(c.phone).replace(/-/g, ' ')); }
      if (c.org) { parts.push('所属单位：' + c.org); }
      if (c.service_area) { parts.push('服务时间：' + c.service_area); }
      if (c.remark) { parts.push(c.remark); }
      return parts.join('。');
    },
    toggleSpeak(key, text) {
      if (this.speakingKey === key) {
        this.stopSpeak();
        return;
      }
      if (!window.speechSynthesis) {
        this.$emit('toast', '当前浏览器不支持语音朗读', 'err');
        return;
      }
      window.speechSynthesis.cancel();
      const u = new SpeechSynthesisUtterance(text);
      u.lang = 'zh-CN';
      u.rate = 0.9;
      u.onend = () => { if (this.speakingKey === key) { this.speakingKey = ''; } };
      u.onerror = () => { if (this.speakingKey === key) { this.speakingKey = ''; } };
      this.speakingKey = key;
      window.speechSynthesis.speak(u);
    },
    stopSpeak() {
      this.speakingKey = '';
      if (window.speechSynthesis) { window.speechSynthesis.cancel(); }
    }
  }
};
</script>

<style scoped>
.ci { display: flex; flex-direction: column; gap: 14px; }
.ci-subtabs {
  display: flex; flex-wrap: wrap; gap: 8px; padding: 6px;
  background: #f3f9f5; border: 1px solid #dcebe2; border-radius: 12px;
}
.ci-subtab {
  flex: 1 1 auto; min-width: 120px; border: 0; background: transparent; cursor: pointer;
  padding: 9px 16px; border-radius: 9px; font-size: 14.5px; font-weight: 700; color: #4f675b;
  transition: all 0.16s ease;
}
.ci-subtab em {
  font-style: normal; margin-left: 5px; padding: 1px 7px; border-radius: 999px;
  background: #d9382f; color: #fff; font-size: 11.5px;
}
.ci-subtab.on { background: #2f7d5c; color: #fff; }
.ci-subtab.on em { background: #fff; color: #d9382f; }

.ci-type-row { display: flex; flex-wrap: wrap; gap: 7px; }
.ci-type-pill {
  border: 1px solid #d9e7de; background: #fff; color: #51685c; cursor: pointer;
  padding: 5px 13px; border-radius: 999px; font-size: 13px; font-weight: 600;
}
.ci-type-pill.on { background: #e7f4ec; border-color: #8cc4a6; color: #1f6145; }

.ci-notice-list { display: flex; flex-direction: column; gap: 12px; }
.ci-notice { padding: 15px 17px; border: 1px solid #e1ece5; }
.ci-notice.is-emergency {
  border-color: #f0b5ad; background: linear-gradient(180deg, #fff7f5 0%, #fff 55%);
  box-shadow: 0 4px 16px rgba(190, 55, 40, 0.1);
}
.ci-notice.is-expired { opacity: 0.62; background: #fafafa; }
.ci-notice-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.ci-notice-tags { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
.ci-level { padding: 2px 9px; border-radius: 6px; font-size: 12px; font-weight: 800; }
.ci-level.lv-urgent { background: #d9382f; color: #fff; }
.ci-level.lv-important { background: #f2a23a; color: #fff; }
.ci-level.lv-normal { background: #e8f1ec; color: #466455; }
.ci-ntype { padding: 2px 9px; border-radius: 6px; background: #eef5fa; color: #2f6285; font-size: 12px; font-weight: 600; }
.ci-pin { padding: 2px 8px; border-radius: 6px; background: #fff3df; color: #a45f0a; font-size: 12px; font-weight: 700; }
.ci-state { padding: 2px 9px; border-radius: 999px; font-size: 12px; font-weight: 700; }
.ci-state.active { background: #fdecea; color: #b3261c; }
.ci-state.upcoming { background: #eef4fb; color: #2b5f8a; }
.ci-state.expired { background: #ececec; color: #777; }
.ci-notice-title { margin: 9px 0 7px; font-size: 18px; color: #213f31; line-height: 1.45; }
.ci-notice.is-emergency .ci-notice-title { color: #9d2219; }
.ci-notice-meta { display: flex; flex-wrap: wrap; gap: 6px 16px; color: #6a7c71; font-size: 12.5px; margin-bottom: 8px; }
.ci-notice-meta b { margin-right: 5px; color: #3c5a4b; font-weight: 700; }
.ci-notice-content { margin: 0; color: #43574b; font-size: 14.5px; line-height: 1.8; white-space: pre-wrap; }
.ci-notice-content.collapsed { display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }
.ci-expand { margin-top: 6px; border: 0; background: transparent; color: #2f7d5c; font-weight: 700; font-size: 13px; cursor: pointer; padding: 0; }

.ci-speak {
  border: 1px solid #cfe1d6; background: #fff; color: #2f6a4e; border-radius: 999px;
  padding: 5px 12px; font-size: 12.5px; font-weight: 700; cursor: pointer; white-space: nowrap;
}
.ci-speak.on { background: #2f7d5c; border-color: #2f7d5c; color: #fff; }

.ci-emergency-card { padding: 16px 17px; border-color: #f3c9b8; background: linear-gradient(180deg, #fff8f4 0%, #fff 100%); }
.ci-emergency-head h4 { margin: 0 0 4px; font-size: 17px; color: #8f2f1f; }
.ci-emergency-head small { color: #8a6a5e; font-size: 12.5px; }
.ci-emergency-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-top: 12px; }
.ci-emergency-item {
  display: flex; flex-direction: column; align-items: center; text-decoration: none;
  padding: 11px 8px; border-radius: 12px; background: #fff; border: 1px solid #f2d6ca;
}
.ci-emergency-item strong { font-size: 24px; color: #c03424; letter-spacing: 0.5px; line-height: 1.2; }
.ci-emergency-item span { margin-top: 3px; font-size: 13.5px; font-weight: 700; color: #5c3a30; }
.ci-emergency-item small { margin-top: 2px; font-size: 11.5px; color: #9a7a6e; text-align: center; line-height: 1.4; }
.ci-emergency-actions { margin-top: 10px; display: flex; justify-content: flex-end; }

.ci-phone-toolbar { display: flex; flex-direction: column; gap: 10px; }
.ci-phone-search input {
  width: 100%; box-sizing: border-box; padding: 11px 14px; border-radius: 11px;
  border: 1px solid #d5e4da; background: #fff; font-size: 15px; color: #2c4437; outline: none;
}
.ci-phone-search input:focus { border-color: #6db08d; box-shadow: 0 0 0 3px rgba(70, 145, 105, 0.12); }

.ci-contact-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.ci-contact { padding: 15px 16px; display: flex; flex-direction: column; gap: 8px; }
.ci-contact-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
.ci-ctag { display: inline-block; padding: 2px 8px; border-radius: 6px; background: #eaf4ee; color: #2f6a4e; font-size: 11.5px; font-weight: 700; }
.ci-contact h4 { margin: 5px 0 0; font-size: 17px; color: #213f31; line-height: 1.4; }
.ci-phone-big { font-size: 25px; font-weight: 800; color: #22624a; text-decoration: none; letter-spacing: 0.5px; line-height: 1.3; }
.ci-contact-info p { margin: 4px 0; font-size: 13px; color: #53675b; line-height: 1.65; }
.ci-contact-info b { display: inline-block; margin-right: 6px; color: #335645; font-weight: 700; }
.ci-call-btn { align-self: flex-start; margin-top: 2px; text-decoration: none; padding: 7px 18px; font-size: 14px; }

@media (max-width: 700px) {
  .ci-emergency-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .ci-contact-grid { grid-template-columns: 1fr; }
  .ci-phone-big { font-size: 23px; }
}
</style>
