<template>
  <div class="page nb-page">
    <header class="nb-head">
      <div class="nb-head-copy">
        <h2 class="nb-title">居民点单 · 社区派单 · 能人接单</h2>
        <p class="nb-sub">便民求助找能人 · 公共报修找网格员 · 按距离排序，谁顺手谁来接</p>
      </div>
      <div class="nb-head-actions">
        <button type="button" class="nb-tts" :class="{ on: reading }" @click="toggleRead">
          <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M4 9v6h4l5 4V5L8 9H4Z" />
            <path v-if="!reading" d="M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12" />
            <path v-else d="m16 9 5 6m0-6-5 6" />
          </svg>
          {{ reading ? '停止朗读' : '读给我听' }}
        </button>
        <button type="button" class="nb-publish" @click="openForm(true)">＋ 发布求助</button>
      </div>
    </header>

    <div class="nb-tabs">
      <button v-for="t in tabs" :key="t.key" type="button" class="nb-tab" :class="{ on: tab === t.key }" @click="switchTab(t.key)">
        {{ t.label }}<i v-if="t.count > 0">{{ t.count }}</i>
      </button>
    </div>

    <div v-if="toast.text" class="nb-toast" :class="toast.type">{{ toast.text }}</div>

    <!-- ============ 互助广场 ============ -->
    <section v-if="tab === 'board'">
      <div class="nb-toolbar">
        <div class="nb-search">
          <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
            <circle cx="11" cy="11" r="7" /><path d="m20 20-3.2-3.2" />
          </svg>
          <input v-model="search" placeholder="搜一搜：借梯子、陪诊、修灯泡……" maxlength="60" />
        </div>
        <div class="nb-filter-group">
          <button v-for="f in statusFilters" :key="f" type="button" class="nb-filter" :class="{ on: statusFilter === f }" @click="statusFilter = f">{{ f }}</button>
        </div>
        <select class="nb-sort" v-model="sortBy">
          <option value="最新发布">最新发布</option>
          <option value="距离最近">距离最近</option>
        </select>
      </div>

      <div class="nb-cat-row">
        <button type="button" class="nb-cat-pill" :class="{ on: categoryFilter === '全部' }" @click="categoryFilter = '全部'">全部</button>
        <button v-for="c in boardCats" :key="c.k" type="button" class="nb-cat-pill" :class="{ on: categoryFilter === c.k }" @click="categoryFilter = c.k">
          <i :class="'pill-' + catIndex(c.k)">{{ c.i }}</i>{{ c.k }}
        </button>
      </div>

      <div v-if="!filteredBoard.length" class="card nb-empty">
        <span class="nb-empty-icon">帮</span>
        <p>暂时没有符合条件的求助，换个筛选条件看看，或者发布一条新的求助。</p>
      </div>
      <div v-else class="nb-board-grid">
        <article v-for="(r, idx) in filteredBoard" :key="r.id" class="card nb-board-card">
          <div class="nb-bc-head">
            <div class="nb-person">
              <span class="nb-avatar" :class="'av-' + (idx % 6)">{{ (r.requester_name || '邻').slice(0, 1) }}</span>
              <div class="nb-person-info">
                <strong>{{ r.requester_name || '社区居民' }}</strong>
                <small>{{ buildingOf(r) }} · 发布 {{ timeAgo(r.created_at) }}</small>
              </div>
            </div>
            <span class="nb-pill" :class="boardStatusClass(r)">{{ boardStatusLabel(r) }}</span>
          </div>

          <h3 class="nb-bc-title">{{ r.title }}</h3>
          <p class="nb-bc-content">{{ r.content }}</p>

          <div class="nb-bc-tags">
            <span class="nb-tag cat" :class="'cat-' + catIndex(r.category)">{{ r.category }}</span>
            <span v-if="r.is_public_repair" class="nb-tag urgent">加急</span>
            <span class="nb-tag free">无偿帮忙</span>
            <span v-if="r.expert_name" class="nb-tag helper">能人 {{ r.expert_name }}</span>
            <span v-else-if="r.grid_name" class="nb-tag helper grid">网格员 {{ r.grid_name }}</span>
          </div>

          <div class="nb-bc-foot">
            <div class="nb-bc-meta">
              <span><i class="dot"></i>{{ buildingOf(r) }}</span>
              <span>{{ viewsOf(r) }} 人已看</span>
            </div>
            <button type="button" class="nb-bc-btn" :class="{ accept: boardAction(r).enabled }" :disabled="!boardAction(r).enabled" @click="handleBoardAction(r)">
              {{ boardAction(r).label }}
            </button>
          </div>
        </article>
      </div>
    </section>

    <!-- ============ 我的求助 ============ -->
    <section v-else-if="tab === 'mine'">
      <div class="nb-mine-summary card">
        <div class="nb-ms-stats">
          <div><strong>{{ mineStats.total }}</strong><span>我的求助</span></div>
          <div><strong>{{ mineStats.doing }}</strong><span>进行中</span></div>
          <div><strong>{{ mineStats.done }}</strong><span>已完成</span></div>
          <div><strong>{{ mineStats.pending }}</strong><span>待确认</span></div>
        </div>
        <button type="button" class="nb-publish" @click="openForm(true)">＋ 发布求助</button>
      </div>

      <div v-if="!list.length" class="card nb-empty">
        <span class="nb-empty-icon">点</span>
        <p>你还没有发布过求助。需要邻居搭把手时，点右上角“发布求助”，选择类型并写清需求即可。</p>
      </div>

      <div v-else class="nb-mine-list">
        <article v-for="r in list" :key="r.id" class="card nb-mine-card">
          <div class="nb-mc-head">
            <h3 class="nb-mc-title">{{ r.title }}</h3>
            <span class="nb-pill" :class="mineStatusClass(r)">{{ statusLabel(r) }}</span>
          </div>
          <p v-if="r.content" class="nb-mc-content">{{ r.content }}</p>
          <div class="nb-mc-meta">
            <span>编号 {{ r.request_no }}</span>
            <span>{{ r.category }}</span>
            <span>期望：{{ r.preferred_time || '尽快' }}</span>
            <span>发布：{{ timeAgo(r.created_at) }}</span>
          </div>

          <div v-if="r.status !== '已驳回'" class="nb-progress">
            <template v-for="(s, idx) in mineSteps(r)" :key="s.label + idx">
              <div class="nb-pstep" :class="{ done: idx < stepDoneCount(r) }">
                <i>{{ idx < stepDoneCount(r) ? '✓' : idx + 1 }}</i>
                <span>{{ s.label }}</span>
              </div>
              <em v-if="idx < mineSteps(r).length - 1" :class="{ done: idx < stepDoneCount(r) - 1 }"></em>
            </template>
          </div>

          <div v-if="r.status === '已驳回'" class="nb-reject">
            <b>已驳回</b>{{ r.reject_reason || '不符合互助范围' }}
            <button type="button" class="nb-reapply" @click="reapply(r)">修改后重新发起</button>
          </div>
          <div v-else class="nb-trace">
            <span class="nb-trace-dot" :class="mineStatusClass(r)"></span>
            <span class="nb-trace-text">{{ mineTrace(r) }}</span>
            <span v-if="r.status === '待接单'" class="nb-trace-count" :class="{ overdue: overdueOf(r) }">
              {{ overdueOf(r) ? '超时未接，等待管理员派单' : '等待接单 ' + countdownOf(r) }}
            </span>
          </div>

          <div v-if="r.before_photo || r.after_photo" class="nb-shots">
            <figure v-if="r.before_photo">
              <img :src="photoUrl(r.before_photo)" alt="现场照片" />
              <figcaption>现场照片</figcaption>
            </figure>
            <figure v-if="r.after_photo">
              <img :src="photoUrl(r.after_photo)" alt="处理完成照片" />
              <figcaption>处理完成照片</figcaption>
            </figure>
          </div>

          <div v-if="r.service_record && !r.is_public_repair" class="nb-result">
            <b>服务记录</b>{{ r.service_record }}
            <p v-if="r.service_summary">小结：{{ r.service_summary }}</p>
          </div>
          <div v-if="r.is_public_repair && r.handle_note" class="nb-result">
            <b>处理说明</b>{{ r.handle_note }}
          </div>

          <div v-if="r.status === '已完成' && r.rating" class="nb-evaluated">
            <span class="nb-stars-show">{{ '★'.repeat(Number(r.rating || 5)) }}{{ '☆'.repeat(5 - Number(r.rating || 5)) }}</span>
            <span>{{ r.evaluate || '已完成服务并评价' }}</span>
            <small v-if="r.confirmed_at">{{ r.confirmed_at }}</small>
          </div>

          <div v-if="r.status === '待确认'" class="nb-confirm">
            <p class="nb-confirm-tip">{{ r.is_public_repair ? '网格员已回传处理照片，请确认问题是否解决并评价。' : '社区能人已提交服务记录，请确认服务是否完成并评价。' }}</p>
            <button v-if="evalId !== r.id" type="button" class="nb-small-btn primary" @click="openEval(r)">确认完成并评价</button>
            <div v-else class="nb-eval-box">
              <div class="nb-stars">
                <button v-for="n in 5" :key="n" type="button" class="nb-star" :class="{ on: n <= evalForm.rating }" @click="evalForm.rating = n">★</button>
                <span>{{ evalForm.rating }} 星</span>
              </div>
              <input class="input" v-model="evalForm.evaluate" maxlength="300" placeholder="说说这次互助服务怎么样（选填）" />
              <div class="nb-eval-actions">
                <button type="button" class="nb-small-btn primary" :disabled="saving" @click="submitConfirm(r)">提交确认与评价</button>
                <button type="button" class="nb-small-btn" @click="evalId = 0">取消</button>
              </div>
            </div>
          </div>
        </article>
      </div>
    </section>

    <!-- ============ 热心能人 ============ -->
    <section v-else-if="tab === 'experts'">
      <div class="nb-rank-title"><span>本月热心能人榜</span></div>
      <div v-if="!experts.length" class="card nb-empty">
        <span class="nb-empty-icon">能</span>
        <p>暂无在岗社区能人。</p>
      </div>
      <div v-else class="nb-expert-grid">
        <article v-for="(e, idx) in experts" :key="e.id" class="card nb-expert-card">
          <span class="nb-ex-avatar" :class="'av-' + (idx % 6)">{{ (e.name || '能').slice(0, 1) }}</span>
          <h3>{{ e.name }}</h3>
          <p class="nb-ex-skills">{{ expertSkills(e) }}</p>
          <div class="nb-ex-divider"></div>
          <div class="nb-ex-stats">
            <div><strong>{{ expertHours(e) }}</strong><span>公益时长</span></div>
            <div><strong>{{ e.finished || 0 }}</strong><span>服务次数</span></div>
            <div><strong>{{ expertRating(e) }}</strong><span>评分</span></div>
          </div>
        </article>
      </div>
    </section>

    <!-- ============ 公共空间 ============ -->
    <section v-else-if="tab === 'space'">
      <public-space-panel />
    </section>

    <!-- ============ 发布求助弹窗 ============ -->
    <div v-if="showForm" class="nb-modal-mask" @click.self="showForm = false">
      <div class="nb-modal">
        <div class="nb-modal-head">
          <div>
            <h3>{{ form.category === '公共报修' ? '公共报修（随手拍）' : '发布求助' }}</h3>
            <p>居民点单 · 社区派单 · 能人接单；便民求助为无偿帮扶。</p>
          </div>
          <button type="button" class="nb-modal-close" aria-label="关闭" @click="showForm = false">×</button>
        </div>

        <div class="nb-modal-body">
          <div v-if="isFamily" class="nb-field">
            <label>为谁求助</label>
            <select class="input" v-model.number="form.elderlyId" @change="onElderlyChange">
              <option :value="0">为本人发起</option>
              <option v-for="e in linkedElderly" :key="e.id" :value="e.id">{{ e.name }}（{{ e.relation }}）</option>
            </select>
            <p v-if="form.elderlyId" class="nb-proxy-hint">将以「家属代发」方式，由 {{ me.name }} 帮 {{ selectedElderly ? selectedElderly.name : '老人' }} 发布求助</p>
            <p v-else class="nb-proxy-hint">为本人发起，也可以选择上述已绑定老人由家属代发</p>
          </div>
          <div v-else-if="isElder && linkedElderly.length" class="nb-field">
            <label>求助人</label>
            <div class="nb-readonly">本人 · {{ linkedElderly[0].name }}</div>
          </div>
          <div v-else-if="me.role === 'GRID'" class="nb-field">
            <label>代发说明</label>
            <div class="nb-readonly">网格员请使用管理端「邻里互助」页面为老人代发求助</div>
          </div>

          <div class="nb-field">
            <label>求助类型</label>
            <div class="nb-cats">
              <button v-for="c in cats" :key="c.k" type="button" class="nb-cat-chip" :class="{ on: form.category === c.k }" @click="form.category = c.k">
                <span :class="'pill-' + catIndex(c.k)">{{ c.i }}</span>{{ c.k }}
              </button>
            </div>
            <p v-if="form.category === '公共报修'" class="nb-proxy-hint">公共报修由管理员受理后派给网格员处理，请上传清晰的现场照片。</p>
          </div>

          <div v-if="form.category === '公共报修'" class="nb-field">
            <label>现场照片（必填）</label>
            <div class="nb-upload">
              <label class="nb-upload-box">
                <input type="file" accept="image/*" @change="onBeforePhoto" />
                <img v-if="form.beforePhoto" :src="photoUrl(form.beforePhoto)" alt="现场照片" />
                <span v-else>点击上传或拍摄现场照片</span>
              </label>
              <button v-if="form.beforePhoto" type="button" class="nb-clear-photo" @click="form.beforePhoto = ''">重新上传</button>
              <p v-if="uploading" class="nb-proxy-hint">照片上传中…</p>
            </div>
          </div>

          <div class="nb-field">
            <label>{{ form.category === '公共报修' ? '报修标题' : '求助标题' }}</label>
            <input class="input" v-model="form.title" :placeholder="form.category === '公共报修' ? '例如：3 号楼 2 单元楼道灯不亮' : '例如：厨房水龙头滴水需要维修'" maxlength="120" />
          </div>

          <div class="nb-field">
            <div class="nb-label-row">
              <label>详细说明</label>
              <button type="button" class="nb-voice-btn" :class="{ on: voiceListening }" :disabled="voiceBusy" @click="toggleVoice">
                {{ voiceListening ? '停止录音' : (voiceBusy ? '识别中…' : '语音转文字') }}
              </button>
            </div>
            <textarea class="input nb-area" v-model="form.content" :placeholder="form.category === '公共报修' ? '说明具体位置、损坏情况和安全隐患' : '说明具体情况和需要注意的事项（也可点上方语音转文字）'" maxlength="500"></textarea>
            <p v-if="voiceTip" class="nb-voice-tip">{{ voiceTip }}</p>
          </div>

          <div class="nb-field">
            <label>地址</label>
            <input class="input" v-model="form.address" :placeholder="form.category === '公共报修' ? '公共区域位置，如：3 号楼 2 单元楼道' : '楼栋、单元、门牌号'" maxlength="200" />
          </div>

          <div class="nb-field">
            <label>期望时间</label>
            <div class="nb-times">
              <button v-for="t in quickTimes" :key="t" type="button" class="nb-time-chip" :class="{ on: form.preferredTime === t }" @click="form.preferredTime = t">{{ t }}</button>
            </div>
          </div>

          <div class="nb-field">
            <label>联系电话</label>
            <input class="input" v-model="form.contactPhone" maxlength="20" placeholder="方便管理员或能人联系您" />
          </div>

          <p class="nb-hint">便民求助流程：待审核 → 待接单 → 服务中 → 待确认 → 已完成；公共报修：待审核 → 网格员处理中 → 待确认 → 已完成。</p>
          <p class="nb-hint">邻里互助为无偿帮扶，适合小修小补、顺路搭手；如需专业付费服务，请到「社区养老」预约服务中心服务。</p>
        </div>

        <div class="nb-modal-foot">
          <button type="button" class="nb-small-btn" @click="showForm = false">取消</button>
          <button type="button" class="nb-publish" :disabled="saving || uploading" @click="submit">
            {{ saving ? '提交中…' : (form.category === '公共报修' ? '提交报修' : '提交求助') }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import api, { serverContext } from '../api';
import { createRecorder } from '../voice';
import PublicSpacePanel from '../components/PublicSpacePanel.vue';

export default {
  name: 'NeighborPage',
  components: { PublicSpacePanel },
  data() {
    return {
      tab: 'board',
      list: [],
      board: [],
      experts: [],
      stats: { total: 0, doing: 0, done: 0, rejected: 0 },
      linkedElderly: [],
      me: { id: 0, name: '', phone: '', role: '' },
      search: '',
      statusFilter: '全部',
      sortBy: '最新发布',
      categoryFilter: '全部',
      statusFilters: ['全部', '待认领', '进行中', '已完成'],
      showForm: false,
      saving: false,
      uploading: false,
      voiceListening: false,
      voiceBusy: false,
      voiceTip: '',
      toast: { text: '', type: '' },
      reading: false,
      now: Date.now(),
      cats: [
        { k: '维修', i: '修' },
        { k: '陪诊', i: '医' },
        { k: '理发', i: '剪' },
        { k: '代买', i: '买' },
        { k: '陪伴', i: '陪' },
        { k: '物品借用', i: '借' },
        { k: '其他', i: '助' },
        { k: '公共报修', i: '报' }
      ],
      quickTimes: ['尽快上门', '今天上午', '今天下午', '明天上午', '明天下午'],
      form: { elderlyId: 0, category: '维修', title: '', content: '', address: '', preferredTime: '', contactPhone: '', beforePhoto: '', relatedHotspotId: 0 },
      evalId: 0,
      evalForm: { rating: 5, evaluate: '' }
    };
  },
  computed: {
    isElder() { return this.me.role === 'ELDER'; },
    isFamily() { return this.me.role === 'FAMILY'; },
    isProxyRole() { return this.isFamily || this.me.role === 'GRID'; },
    selectedElderly() {
      return (this.linkedElderly || []).find(e => Number(e.id) === Number(this.form.elderlyId)) || null;
    },
    boardCats() {
      return this.cats.filter(c => c.k !== '其他');
    },
    tabs() {
      return [
        { key: 'board', label: '互助广场', count: this.board.length },
        { key: 'mine', label: '我的求助', count: this.list.length },
        { key: 'experts', label: '热心能人', count: 0 },
        { key: 'space', label: '公共空间', count: 0 }
      ];
    },
    mineStats() {
      return {
        total: Number(this.stats.total || this.list.length || 0),
        doing: Number(this.stats.doing || 0),
        done: Number(this.stats.done || 0),
        pending: this.list.filter(r => r.status === '待确认').length
      };
    },
    filteredBoard() {
      const kw = String(this.search || '').trim().toLowerCase();
      let rows = this.board.filter(r => {
        if (this.categoryFilter !== '全部' && r.category !== this.categoryFilter) { return false; }
        if (this.statusFilter === '待认领' && r.status !== '待接单') { return false; }
        if (this.statusFilter === '进行中' && !(r.status === '服务中' || r.status === '待确认')) { return false; }
        if (this.statusFilter === '已完成' && r.status !== '已完成') { return false; }
        if (kw) {
          const text = [r.title, r.content, r.requester_name, r.address, r.category].join(' ').toLowerCase();
          if (text.indexOf(kw) < 0) { return false; }
        }
        return true;
      });
      rows = rows.slice();
      if (this.sortBy === '距离最近') {
        rows.sort((a, b) => this.distanceOf(a) - this.distanceOf(b));
      } else {
        rows.sort((a, b) => Number(b.id) - Number(a.id));
      }
      return rows;
    }
  },
  created() {
    this.recorder = createRecorder({
      onTip: (text) => { this.voiceTip = text; },
      onAutoStop: () => { if (this.voiceListening) { this.finishVoice(); } }
    });
  },
  async mounted() {
    await this.load();
    if (this.$route.query.tab === 'space') { this.tab = 'space'; }
    this.applyHazardPrefill();
    this._timer = setInterval(() => { this.now = Date.now(); }, 1000);
  },
  watch: {
    '$route.query'(q) {
      if (q && q.tab === 'space') { this.tab = 'space'; }
      if (q && q.repair === '1') { this.applyHazardPrefill(); }
    }
  },
  beforeUnmount() {
    clearInterval(this._timer);
    if (this.voiceListening) { this.finishVoice(); }
    if (this.reading && window.speechSynthesis) { window.speechSynthesis.cancel(); }
  },
  methods: {
    switchTab(key) {
      this.tab = key;
      const cur = this.$route.query || {};
      const wantTab = key === 'space';
      if (wantTab !== (cur.tab === 'space') || cur.repair === '1') {
        this.$router.replace({ path: '/neighbor', query: wantTab ? { tab: 'space' } : {} }).catch(() => {});
      }
    },
    async load() {
      try {
        const res = await api.get('/neighbor/requests');
        const d = res.data || {};
        this.list = (d.list || []).map(r => ({ ...r, _deadline: Date.now() + Number(r.remain_seconds || 0) * 1000 }));
        this.board = (d.board || []).map(r => ({ ...r, _deadline: Date.now() + Number(r.remain_seconds || 0) * 1000 }));
        this.experts = d.experts || [];
        this.stats = d.stats || this.stats;
        this.linkedElderly = d.linkedElderly || [];
        this.me = d.me || this.me;
        if (this.isFamily && this.linkedElderly.length && !this._defaulted && !this.form.elderlyId) {
          this._defaulted = true;
          this.form.elderlyId = this.linkedElderly[0].id;
          this.onElderlyChange();
        }
        if (!this.form.contactPhone) {
          this.form.contactPhone = this.me.phone || '';
        }
        if (!this.form.address && this.isElder && this.linkedElderly.length) {
          this.form.address = this.linkedElderly[0].address || '';
          this.form.contactPhone = this.linkedElderly[0].phone || this.form.contactPhone;
        }
      } catch (e) {
        this.showToast(e.message, 'err');
      }
    },
    showToast(text, type) {
      this.toast = { text, type: type || 'ok' };
      clearTimeout(this._toastTimer);
      this._toastTimer = setTimeout(() => { this.toast = { text: '', type: '' }; }, 2800);
    },
    applyHazardPrefill() {
      let data = null;
      try {
        const raw = sessionStorage.getItem('wv_hazard_prefill');
        if (raw) {
          data = JSON.parse(raw);
          sessionStorage.removeItem('wv_hazard_prefill');
        }
      } catch (e) {
        data = null;
      }
      if (!data) { return; }
      if (this.me && (this.me.role === 'GRID' || this.me.role === 'EXPERT')) { return; }
      this.form.category = '公共报修';
      this.form.title = String(data.title || '').slice(0, 120);
      this.form.content = String(data.content || '').slice(0, 500);
      this.form.address = String(data.address || '').slice(0, 200);
      this.form.relatedHotspotId = Number(data.hotspotId) || 0;
      this.form.beforePhoto = '';
      this._reapplying = false;
      this.showForm = true;
    },
    openForm(reset) {
      if (reset && !this._reapplying) {
        this.form.title = '';
        this.form.content = '';
        this.form.preferredTime = '';
        this.form.beforePhoto = '';
        this.form.category = '维修';
        this.form.relatedHotspotId = 0;
      }
      this._reapplying = false;
      this.showForm = true;
    },
    timeAgo(str) {
      if (!str) { return '刚刚'; }
      const t = new Date(String(str).replace(/-/g, '/')).getTime();
      if (isNaN(t)) { return String(str).slice(5, 16); }
      const sec = Math.max(0, Math.floor((Date.now() - t) / 1000));
      if (sec < 60) { return '刚刚'; }
      if (sec < 3600) { return Math.floor(sec / 60) + ' 分钟前'; }
      if (sec < 86400) { return Math.floor(sec / 3600) + ' 小时前'; }
      if (sec < 86400 * 7) { return Math.floor(sec / 86400) + ' 天前'; }
      return String(str).slice(5, 10);
    },
    buildingOf(r) {
      const addr = String((r && r.address) || '');
      const m = addr.match(/(\d+)\s*(?:号楼|栋|单元)/);
      if (m) { return m[1] + ' 号楼'; }
      if (addr.indexOf('公共') >= 0 || addr.indexOf('广场') >= 0 || addr.indexOf('南门') >= 0) { return '社区公共区域'; }
      return '社区';
    },
    distanceOf(r) {
      const myAddr = (this.linkedElderly[0] && this.linkedElderly[0].address) || '';
      const my = myAddr.match(/(\d+)\s*(?:号楼|栋)/);
      const other = String((r && r.address) || '').match(/(\d+)\s*(?:号楼|栋)/);
      const id = Number((r && r.id) || 1);
      if (my && other) {
        const diff = Math.abs(Number(my[1]) - Number(other[1]));
        return Math.max(40, diff * 45 + (id % 4) * 10 + 20);
      }
      return 80 + ((id * 37) % 260);
    },
    viewsOf(r) {
      const id = Number((r && r.id) || 1);
      return 2 + (id % 6);
    },
    catIndex(c) {
      return Math.max(0, this.cats.findIndex(x => x.k === c));
    },
    photoUrl(url) {
      if (!url) { return ''; }
      if (url.indexOf('/uploads/') === 0) { return serverContext + url; }
      return url;
    },
    boardStatusLabel(r) {
      if (r.status === '待接单') { return '待认领'; }
      if (r.status === '服务中') { return r.is_public_repair ? '处理中' : '进行中'; }
      if (r.status === '待确认') { return '待确认'; }
      if (r.status === '已完成') { return '已完成'; }
      return r.status;
    },
    boardStatusClass(r) {
      if (r.status === '待接单') { return 'open'; }
      if (r.status === '服务中' || r.status === '待确认') { return 'doing'; }
      if (r.status === '已完成') { return 'done'; }
      return 'open';
    },
    boardAction(r) {
      if (r.mine) { return { label: '查看进度', enabled: true }; }
      if (r.status === '待接单') {
        if (r.is_public_repair) { return { label: '等待网格员', enabled: false }; }
        return { label: '我来帮忙', enabled: true };
      }
      if (r.status === '已完成') { return { label: '已完成', enabled: false }; }
      if (r.is_public_repair) { return { label: '网格员处理中', enabled: false }; }
      return { label: '已有人接单', enabled: false };
    },
    handleBoardAction(r) {
      if (r.mine) {
        this.tab = 'mine';
        window.scrollTo({ top: 0, behavior: 'smooth' });
        return;
      }
      if (r.status === '待接单' && !r.is_public_repair) {
        this.showToast('便民求助由社区能人接单，如需帮忙请联系社区管理员登记为社区能人后，在能人工作台接单', 'ok');
      }
    },
    mineSteps(r) {
      if (r.is_public_repair) {
        return [{ label: '已提交' }, { label: '网格员处理中' }, { label: '待确认' }, { label: '已完成' }];
      }
      if (r.status === '待审核') {
        return [{ label: '已提交' }, { label: '待审核' }, { label: '待派单' }, { label: '服务中' }, { label: '已完成' }];
      }
      return [{ label: '已提交' }, { label: '已派单' }, { label: '服务中' }, { label: '待确认' }, { label: '已完成' }];
    },
    stepDoneCount(r) {
      if (r.is_public_repair) {
        if (r.status === '待审核') { return 1; }
        if (r.status === '服务中') { return 2; }
        if (r.status === '待确认') { return 3; }
        if (r.status === '已完成') { return 4; }
        return 1;
      }
      const map = { 待审核: 1, 待接单: 2, 服务中: 3, 待确认: 4, 已完成: 5 };
      return map[r.status] || 1;
    },
    mineStatusClass(r) {
      if (r.status === '已完成') { return 'done'; }
      if (r.status === '已驳回') { return 'rejected'; }
      if (r.status === '待审核') { return 'wait'; }
      if (r.status === '待接单') { return this.overdueOf(r) ? 'rejected' : 'open'; }
      if (r.status === '待确认') { return 'doing'; }
      return 'doing';
    },
    statusLabel(r) {
      if (r.is_public_repair && r.status === '服务中') { return '处理中 · 网格员'; }
      if (r.status === '待接单' && this.overdueOf(r)) { return '超时未接 · 待管理员派单'; }
      return r.status;
    },
    overdueOf(r) {
      if (r.status !== '待接单') { return false; }
      return this.now >= Number(r._deadline || 0);
    },
    countdownOf(r) {
      const sec = Math.max(0, Math.ceil((Number(r._deadline || 0) - this.now) / 1000));
      const m = Math.floor(sec / 60);
      const s = sec % 60;
      return String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
    },
    mineTrace(r) {
      const stars = r.rating ? ('· ' + '★'.repeat(Number(r.rating || 5)) + ' 已评价') : '';
      if (r.status === '待审核') {
        return r.is_public_repair ? '已提交，等待管理员审核受理后派给网格员处理' : '已提交，等待网格员审核通过后派单给热心能人';
      }
      if (r.status === '待接单') {
        return this.overdueOf(r) ? '超时未接，已转管理员兜底派单' : '已审核通过，等待热心能人接单';
      }
      if (r.status === '服务中') {
        if (r.is_public_repair) {
          return '网格员 ' + (r.grid_name || '') + ' 已受理' + (r.handle_note ? ' · ' + r.handle_note : '');
        }
        return '能人 ' + (r.expert_name || '') + ' 已接单' + (r.dispatch_type ? ' · ' + r.dispatch_type : '') + (r.service_record ? ' · 服务记录已上传' : '');
      }
      if (r.status === '待确认') {
        return r.is_public_repair ? '网格员已回传处理照片，请确认问题是否解决并评价' : '能人 ' + (r.expert_name || '') + ' 已提交服务记录，请确认完成并评价';
      }
      if (r.status === '已完成') {
        if (r.is_public_repair) {
          return '网格员 ' + (r.grid_name || '') + ' 已处理完成 ' + stars;
        }
        return '能人 ' + (r.expert_name || '') + ' 已服务' + (r.service_summary ? ' · ' + r.service_summary : '') + (r.rating ? ' ' + stars : '');
      }
      if (r.status === '已驳回') {
        return '已驳回：' + (r.reject_reason || '不符合互助范围');
      }
      return r.status || '';
    },
    expertSkills(e) {
      const arr = String((e && e.skills) || '').split(',').map(s => s.trim()).filter(Boolean);
      return arr.length ? arr.join(' · ') : '社区热心居民';
    },
    expertHours(e) {
      const h = Number((e && e.hours) || 0);
      return (Math.round(h * 10) / 10) + 'h';
    },
    expertRating(e) {
      if (e && e.avg_rating !== null && e.avg_rating !== undefined && e.avg_rating !== '') {
        return Number(e.avg_rating).toFixed(1);
      }
      return '—';
    },
    toggleRead() {
      if (!window.speechSynthesis || typeof window.SpeechSynthesisUtterance === 'undefined') {
        this.showToast('当前浏览器不支持语音朗读', 'err');
        return;
      }
      if (this.reading) {
        window.speechSynthesis.cancel();
        this.reading = false;
        return;
      }
      let text = '';
      if (this.tab === 'board') {
        text = '互助广场，共 ' + this.filteredBoard.length + ' 条求助。';
        text += this.filteredBoard.slice(0, 4).map(r => r.title + '，' + (r.content || '') + '，' + this.boardStatusLabel(r)).join('。');
      } else if (this.tab === 'mine') {
        text = '我的求助，共 ' + this.list.length + ' 条，进行中 ' + this.mineStats.doing + ' 条，已完成 ' + this.mineStats.done + ' 条。';
        text += this.list.slice(0, 4).map(r => r.title + '，' + this.statusLabel(r) + '，' + this.mineTrace(r)).join('。');
      } else {
        text = '本月热心能人榜，共 ' + this.experts.length + ' 位在岗能人。';
        text += this.experts.map(e => e.name + '，擅长' + this.expertSkills(e) + '，公益时长 ' + this.expertHours(e) + '，服务 ' + (e.finished || 0) + ' 次，评分 ' + this.expertRating(e)).join('。');
      }
      const u = new window.SpeechSynthesisUtterance(text);
      u.lang = 'zh-CN';
      u.rate = 0.95;
      u.onend = () => { this.reading = false; };
      u.onerror = () => { this.reading = false; };
      window.speechSynthesis.cancel();
      window.speechSynthesis.speak(u);
      this.reading = true;
    },
    async toggleVoice() {
      if (this.voiceListening) {
        await this.finishVoice();
        return;
      }
      if (this.voiceBusy) { return; }
      this.voiceTip = '';
      try {
        await this.recorder.start();
        this.voiceListening = true;
      } catch (e) {
        this.voiceListening = false;
        this.voiceTip = e.message || '无法访问麦克风，请检查浏览器权限';
      }
    },
    async finishVoice() {
      if (!this.voiceListening) { return; }
      this.voiceListening = false;
      this.voiceBusy = true;
      this.voiceTip = '正在识别…';
      try {
        const text = await this.recorder.stop();
        if (text) {
          const cur = String(this.form.content || '').trim();
          const joined = cur ? cur + (/[。！？；，、,.!?;]$/.test(cur) ? '' : '。') + text : text;
          this.form.content = joined.slice(0, 500);
          this.showToast('语音已转为文字，可继续修改');
        }
      } catch (e) {
        this.voiceTip = e.message || '语音识别失败，请重试';
      } finally {
        this.voiceBusy = false;
      }
    },
    onElderlyChange() {
      const e = this.selectedElderly;
      if (e) {
        if (e.address) { this.form.address = e.address; }
        if (e.phone) { this.form.contactPhone = e.phone; }
      }
    },
    async onBeforePhoto(e) {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (!file) { return; }
      if (!/^image\//.test(file.type)) {
        this.showToast('请选择图片文件（jpg/png）', 'err');
        return;
      }
      if (file.size > 5 * 1024 * 1024) {
        this.showToast('图片不能超过 5MB', 'err');
        return;
      }
      const fd = new FormData();
      fd.append('file', file);
      this.uploading = true;
      try {
        const res = await api.post('/upload', fd);
        if (res.code && res.code !== 0) { throw new Error(res.msg || '照片上传失败'); }
        this.form.beforePhoto = (res.data && res.data.url) || '';
        if (!this.form.beforePhoto) { throw new Error('照片上传失败，请重试'); }
        this.showToast('现场照片已上传');
      } catch (err) {
        this.showToast(err.message || '照片上传失败', 'err');
      } finally {
        this.uploading = false;
      }
    },
    async submit() {
      if (this.saving || this.uploading) { return; }
      if (this.me.role === 'GRID') {
        this.showToast('网格员请使用管理端「邻里互助」页面代发求助', 'err');
        return;
      }
      if (!String(this.form.title || '').trim()) {
        this.showToast(this.form.category === '公共报修' ? '请填写报修标题' : '请填写求助标题', 'err');
        return;
      }
      if (!String(this.form.contactPhone || '').trim()) {
        this.showToast('请填写联系电话', 'err');
        return;
      }
      if (this.form.category === '公共报修' && !this.form.beforePhoto) {
        this.showToast('公共报修请先上传现场照片（随手拍）', 'err');
        return;
      }
      this.saving = true;
      try {
        const payload = { action: 'create', ...this.form };
        if (!this.isProxyRole) { payload.elderlyId = 0; }
        const res = await api.post('/neighbor/action', payload);
        if (res.code && res.code !== 0) { throw new Error(res.msg || '提交失败'); }
        this.showToast(this.form.category === '公共报修' ? '报修已提交，等待社区管理员受理派单' : '求助已提交，等待社区管理员审核');
        this.form.title = '';
        this.form.content = '';
        this.form.preferredTime = '';
        this.form.beforePhoto = '';
        this.form.relatedHotspotId = 0;
        this.showForm = false;
        await this.load();
        this.tab = 'mine';
        window.scrollTo({ top: 0, behavior: 'smooth' });
      } catch (e) {
        this.showToast(e.message, 'err');
      } finally {
        this.saving = false;
      }
    },
    openEval(r) {
      this.evalId = r.id;
      this.evalForm = { rating: 5, evaluate: '' };
    },
    async submitConfirm(r) {
      if (this.saving) { return; }
      this.saving = true;
      try {
        const res = await api.post('/neighbor/action', {
          action: 'confirm', id: r.id, rating: this.evalForm.rating, evaluate: this.evalForm.evaluate
        });
        this.showToast(res.msg || '已确认完成并评价');
        this.evalId = 0;
        await this.load();
      } catch (e) {
        this.showToast(e.message, 'err');
      } finally {
        this.saving = false;
      }
    },
    reapply(r) {
      this.form.category = r.category || '维修';
      this.form.title = r.title || '';
      this.form.content = r.content || '';
      this.form.address = r.address || '';
      this.form.preferredTime = r.preferred_time || '';
      this.form.beforePhoto = r.before_photo || '';
      this.form.contactPhone = r.contact_phone || this.form.contactPhone;
      if (this.isFamily && r.elderly_id) { this.form.elderlyId = r.elderly_id; }
      this._reapplying = true;
      this.showForm = true;
      this.showToast('已填入原求助内容，修改后点击「提交求助」即可重新发起');
    }
  }
};
</script>

<style scoped>
.nb-page { padding-bottom: 48px; }

/* ============ 顶部标题与操作 ============ */
.nb-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px 20px;
  margin-bottom: 14px;
}
.nb-head-copy { min-width: 0; }
.nb-title { margin: 0 0 6px; font-size: 26px; font-weight: 800; color: #1c4335; letter-spacing: 0.6px; line-height: 1.3; }
.nb-sub { margin: 0; font-size: 13.5px; color: #7a8b82; line-height: 1.6; }
.nb-head-actions { display: flex; align-items: center; gap: 10px; }
.nb-tts {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 14px;
  border-radius: 10px;
  border: 1px solid #dfe8e3;
  background: #fff;
  color: #486556;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(38, 91, 66, 0.04);
  transition: all 0.15s ease;
}
.nb-tts:hover { border-color: #a9cbb9; color: #256148; }
.nb-tts.on { border-color: #3f916c; background: #eef8f2; color: #1f6848; }
.nb-publish {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 10px 17px;
  border: 0;
  border-radius: 10px;
  background: linear-gradient(135deg, #2f7d5c 0%, #3b946c 100%);
  color: #fff;
  font-size: 13.5px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 5px 14px rgba(47, 125, 92, 0.26);
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.nb-publish:hover { transform: translateY(-1px); box-shadow: 0 8px 18px rgba(47, 125, 92, 0.3); }
.nb-publish:disabled { opacity: 0.65; cursor: not-allowed; transform: none; }

/* ============ 标签页 ============ */
.nb-tabs {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 5px;
  margin-bottom: 16px;
  border-radius: 12px;
  background: #fff;
  border: 1px solid #e5ede8;
  box-shadow: 0 3px 12px rgba(38, 91, 66, 0.045);
}
.nb-tab {
  border: 0;
  background: transparent;
  padding: 8px 15px;
  border-radius: 9px;
  font-size: 13.5px;
  font-weight: 600;
  color: #63756b;
  cursor: pointer;
  transition: all 0.15s ease;
}
.nb-tab:hover { background: #f2f8f4; color: #2b6249; }
.nb-tab.on { background: #e6f4ec; color: #1f6447; font-weight: 800; }
.nb-tab i {
  display: inline-block;
  min-width: 18px;
  margin-left: 5px;
  padding: 0 5px;
  border-radius: 999px;
  background: #2f7d5c;
  color: #fff;
  font-size: 11px;
  font-style: normal;
  line-height: 17px;
  text-align: center;
}
.nb-tab:not(.on) i { background: #7f9c8c; }

.nb-toast {
  position: fixed;
  top: 92px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 90;
  max-width: 72vw;
  padding: 12px 20px;
  border-radius: 11px;
  background: #e7f5ed;
  color: #1f6b4f;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.6;
  box-shadow: 0 10px 28px rgba(24, 70, 55, 0.16);
}
.nb-toast.err { background: #fde9e7; color: #a83d38; }

/* ============ 互助广场工具栏 ============ */
.nb-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 12px;
  background: #fff;
  border: 1px solid #e6eee9;
  box-shadow: 0 3px 12px rgba(38, 91, 66, 0.04);
}
.nb-search {
  flex: 1 1 260px;
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 220px;
  padding: 0 11px;
  height: 36px;
  border-radius: 9px;
  background: #f6f9f7;
  border: 1px solid #e4ede7;
  color: #8a9b91;
}
.nb-search input { flex: 1; min-width: 0; border: 0; outline: none; background: transparent; font-size: 13px; color: #34483c; }
.nb-search input::placeholder { color: #9aa9a1; }
.nb-filter-group { display: inline-flex; gap: 2px; padding: 3px; border-radius: 9px; background: #f5f8f6; }
.nb-filter {
  border: 0;
  background: transparent;
  padding: 5px 11px;
  border-radius: 7px;
  font-size: 12.5px;
  color: #677a6f;
  cursor: pointer;
  font-weight: 600;
}
.nb-filter.on { background: #fff; color: #206247; box-shadow: 0 1px 4px rgba(38, 91, 66, 0.1); }
.nb-sort {
  height: 36px;
  padding: 0 10px;
  border-radius: 9px;
  border: 1px solid #e0eae4;
  background: #fff;
  color: #50655a;
  font-size: 12.5px;
  outline: none;
  cursor: pointer;
}

.nb-cat-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 16px; }
.nb-cat-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px 6px 7px;
  border-radius: 999px;
  border: 1px solid #e3ece6;
  background: #fff;
  color: #586c61;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
}
.nb-cat-pill:first-child { padding: 6px 14px; }
.nb-cat-pill:hover { border-color: #aacdbb; color: #256148; }
.nb-cat-pill.on { background: linear-gradient(135deg, #2f7d5c, #3b946c); border-color: transparent; color: #fff; box-shadow: 0 4px 10px rgba(47, 125, 92, 0.22); }
.nb-cat-pill i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 21px;
  height: 21px;
  border-radius: 50%;
  background: #eef5f0;
  color: #3a6d53;
  font-size: 11px;
  font-style: normal;
  font-weight: 800;
}
.nb-cat-pill.on i { background: rgba(255, 255, 255, 0.22); color: #fff; }
.nb-cat-pill i.pill-1 { background: #eaf3fb; color: #3d6ba0; }
.nb-cat-pill i.pill-2 { background: #fdf0e2; color: #b3702a; }
.nb-cat-pill i.pill-3 { background: #f2eef9; color: #7458a8; }
.nb-cat-pill i.pill-4 { background: #f8f0e2; color: #996f33; }
.nb-cat-pill i.pill-5 { background: #f4ecf0; color: #9a5a72; }
.nb-cat-pill i.pill-7 { background: #fdeceb; color: #b34c45; }
.nb-cat-pill.on i { background: rgba(255, 255, 255, 0.22); color: #fff; }

/* ============ 互助广场卡片 ============ */
.nb-board-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 15px; }
.nb-board-card {
  display: flex;
  flex-direction: column;
  padding: 17px 18px 14px;
  border-radius: 14px;
  border: 1px solid #e7efe9;
  box-shadow: 0 4px 16px rgba(38, 91, 66, 0.05);
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}
.nb-board-card:hover { transform: translateY(-2px); box-shadow: 0 10px 24px rgba(38, 91, 66, 0.1); }
.nb-bc-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.nb-person { display: flex; align-items: center; gap: 10px; min-width: 0; }
.nb-avatar, .nb-ex-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  border-radius: 50%;
  color: #fff;
  font-weight: 800;
  background: linear-gradient(135deg, #d9a05a, #c9863e);
}
.nb-avatar { width: 38px; height: 38px; font-size: 15px; }
.av-0 { background: linear-gradient(135deg, #dca45f, #c8863d); }
.av-1 { background: linear-gradient(135deg, #5da6b8, #448ca0); }
.av-2 { background: linear-gradient(135deg, #9886c4, #7e6bb0); }
.av-3 { background: linear-gradient(135deg, #63ad8f, #469577); }
.av-4 { background: linear-gradient(135deg, #d48a8c, #c56d70); }
.av-5 { background: linear-gradient(135deg, #c5a14e, #b38c36); }
.nb-person-info { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.nb-person-info strong { font-size: 13.5px; color: #2c4236; line-height: 1.4; }
.nb-person-info small { font-size: 11.5px; color: #8b9a92; }
.nb-pill { flex-shrink: 0; padding: 3px 10px; border-radius: 999px; font-size: 11.5px; font-weight: 700; }
.nb-pill.open { background: #e6f5ec; color: #21714a; }
.nb-pill.doing { background: #e9f2fd; color: #3468a0; }
.nb-pill.done { background: #eef1ef; color: #77867d; }
.nb-pill.wait { background: #fff4e2; color: #98651f; }
.nb-pill.rejected { background: #fdecea; color: #a8423a; }
.nb-bc-title { margin: 11px 0 5px; font-size: 15.5px; font-weight: 800; color: #243e31; line-height: 1.45; }
.nb-bc-content {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: #586a60;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.nb-bc-tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
.nb-tag { padding: 2px 8px; border-radius: 5px; font-size: 11.5px; font-weight: 600; line-height: 1.6; }
.nb-tag.cat { background: #eef6f1; color: #367057; }
.nb-tag.cat.cat-1 { background: #eaf3fb; color: #3d6ba0; }
.nb-tag.cat.cat-2 { background: #fdf0e2; color: #b3702a; }
.nb-tag.cat.cat-3 { background: #f2eef9; color: #7458a8; }
.nb-tag.cat.cat-7 { background: #fdeceb; color: #b34c45; }
.nb-tag.free { background: #f3f6f4; color: #6c7d73; }
.nb-tag.urgent { background: #fdeceb; color: #b34c45; }
.nb-tag.helper { background: #eef6f1; color: #31705a; }
.nb-tag.helper.grid { background: #eaf3fb; color: #3d6ba0; }
.nb-bc-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
  padding-top: 11px;
  border-top: 1px solid #eef3f0;
}
.nb-board-card .nb-bc-foot { margin-top: 12px; }
.nb-bc-meta { display: flex; flex-wrap: wrap; gap: 4px 12px; font-size: 11.5px; color: #8b9b92; }
.nb-bc-meta .dot { display: inline-block; width: 6px; height: 6px; margin-right: 4px; border-radius: 50%; background: #e07a6a; vertical-align: 1px; }
.nb-bc-btn {
  padding: 6px 14px;
  border-radius: 8px;
  border: 1px solid #dbe6df;
  background: #f2f4f3;
  color: #99a59e;
  font-size: 12.5px;
  font-weight: 600;
  cursor: default;
}
.nb-bc-btn.accept {
  border-color: #3f916c;
  background: #fff;
  color: #21714a;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.15s ease;
}
.nb-bc-btn.accept:hover { background: #2f7d5c; color: #fff; box-shadow: 0 4px 10px rgba(47, 125, 92, 0.22); }

/* ============ 我的求助 ============ */
.nb-mine-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  margin-bottom: 15px;
  border-radius: 14px;
}
.nb-ms-stats { display: flex; flex-wrap: wrap; gap: 12px 32px; }
.nb-ms-stats div { display: flex; flex-direction: column; gap: 1px; }
.nb-ms-stats strong { font-size: 23px; font-weight: 800; color: #274a39; line-height: 1.2; }
.nb-ms-stats span { font-size: 12px; color: #84948b; }
.nb-mine-list { display: flex; flex-direction: column; gap: 14px; }
.nb-mine-card { padding: 17px 19px 15px; border-radius: 14px; border: 1px solid #e7efe9; box-shadow: 0 4px 16px rgba(38, 91, 66, 0.05); }
.nb-mc-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.nb-mc-title { margin: 0; font-size: 16px; font-weight: 800; color: #243e31; line-height: 1.45; }
.nb-mc-content { margin: 6px 0 0; font-size: 13px; line-height: 1.65; color: #586a60; }
.nb-mc-meta { display: flex; flex-wrap: wrap; gap: 4px 16px; margin-top: 8px; font-size: 12px; color: #8b9b92; }
.nb-progress {
  display: flex;
  align-items: flex-start;
  gap: 0;
  margin: 15px 0 4px;
  padding: 11px 8px 8px;
  border-top: 1px solid #eef3f0;
}
.nb-pstep { display: flex; flex-direction: column; align-items: center; gap: 6px; width: 66px; flex-shrink: 0; font-size: 11.5px; color: #8e9d94; text-align: center; }
.nb-pstep i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #eef2f0;
  color: #a0ada5;
  font-size: 11px;
  font-style: normal;
  font-weight: 700;
}
.nb-pstep.done { color: #267653; font-weight: 600; }
.nb-pstep.done i { background: #4a9d78; color: #fff; font-size: 12px; }
.nb-progress em { flex: 1; height: 2px; margin-top: 10px; border-radius: 2px; background: #e7eeea; }
.nb-progress em.done { background: #86c1a5; }
.nb-trace {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
  margin-top: 10px;
  padding: 8px 11px;
  border-radius: 9px;
  background: #f7faf8;
  border: 1px solid #e9f0eb;
  font-size: 12.3px;
  color: #586c60;
  line-height: 1.6;
}
.nb-trace-dot { width: 7px; height: 7px; border-radius: 50%; background: #4a9d78; flex-shrink: 0; }
.nb-trace-dot.wait, .nb-trace-dot.open { background: #d79a3f; }
.nb-trace-dot.rejected { background: #c95b53; }
.nb-trace-dot.doing { background: #4d86b5; }
.nb-trace-text { flex: 1 1 180px; }
.nb-trace-count { padding: 1px 7px; border-radius: 5px; background: #fff4e2; color: #94601d; font-weight: 600; font-variant-numeric: tabular-nums; }
.nb-trace-count.overdue { background: #fdecea; color: #a8423a; }
.nb-reject { margin-top: 10px; padding: 9px 11px; border-radius: 9px; background: #fdf0ef; border: 1px solid #f2d4d1; color: #9d443d; font-size: 12.8px; line-height: 1.65; }
.nb-reject b { margin-right: 7px; }
.nb-reapply { margin-left: 9px; padding: 2px 9px; border: 1px solid #dfa39e; border-radius: 6px; background: #fff; color: #a8423a; font-size: 12px; cursor: pointer; }
.nb-shots { display: flex; flex-wrap: wrap; gap: 10px; margin: 10px 0 2px; }
.nb-shots figure { margin: 0; }
.nb-shots img { display: block; width: 132px; height: 92px; object-fit: cover; border-radius: 9px; border: 1px solid #dce9e3; background: #f0f6f3; }
.nb-shots figcaption { margin-top: 3px; font-size: 11px; color: #7e9188; }
.nb-result { margin-top: 9px; padding: 9px 11px; border-radius: 9px; background: #f1f8f4; border: 1px solid #dfede5; color: #38614e; font-size: 12.8px; line-height: 1.65; }
.nb-result b { margin-right: 7px; color: #276148; }
.nb-result p { margin: 3px 0 0; }
.nb-evaluated { display: flex; flex-wrap: wrap; align-items: baseline; gap: 5px; margin-top: 9px; padding: 8px 11px; border-radius: 9px; background: #fffaf0; border: 1px solid #f0e2c4; font-size: 12.8px; color: #876628; }
.nb-evaluated small { margin-left: auto; color: #a39376; font-size: 11.5px; }
.nb-stars-show { color: #dfa13b; letter-spacing: 1px; }
.nb-confirm { margin-top: 11px; }
.nb-confirm-tip { margin: 0 0 8px; font-size: 12.8px; color: #5c7064; line-height: 1.6; }
.nb-eval-box { padding: 12px; border-radius: 11px; background: #fffaf0; border: 1px solid #f0e2c4; }
.nb-stars { display: flex; align-items: center; gap: 3px; margin-bottom: 8px; font-size: 12.5px; color: #806c3e; }
.nb-star { border: 0; background: transparent; color: #dfd5be; font-size: 23px; cursor: pointer; line-height: 1; padding: 0 2px; transition: transform 0.12s ease; }
.nb-star:hover { transform: scale(1.12); }
.nb-star.on { color: #e0a23a; }
.nb-eval-box .input { width: 100%; box-sizing: border-box; min-height: 40px; padding: 8px 11px; margin-bottom: 9px; border-radius: 9px; border: 1px solid #e9dcc0; background: #fffdf9; font-size: 13px; }
.nb-eval-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.nb-small-btn { padding: 8px 15px; border-radius: 9px; border: 1px solid #dbe6df; background: #fff; color: #51695c; font-size: 13px; font-weight: 600; cursor: pointer; }
.nb-small-btn.primary { border-color: #2f7d5c; background: linear-gradient(135deg, #2f7d5c, #3b946c); color: #fff; box-shadow: 0 4px 10px rgba(47, 125, 92, 0.2); }
.nb-small-btn:disabled { opacity: 0.65; cursor: not-allowed; }

/* ============ 热心能人 ============ */
.nb-rank-title { margin: 2px 0 14px; }
.nb-rank-title span { display: inline-block; padding: 7px 16px; border-radius: 10px; background: #fff; border: 1px solid #e3ece6; color: #2f6149; font-size: 13.5px; font-weight: 700; box-shadow: 0 3px 10px rgba(38, 91, 66, 0.04); }
.nb-expert-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr)); gap: 16px; }
.nb-expert-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 24px 18px 20px;
  border-radius: 14px;
  border: 1px solid #e7efe9;
  text-align: center;
  box-shadow: 0 4px 16px rgba(38, 91, 66, 0.05);
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}
.nb-expert-card:hover { transform: translateY(-3px); box-shadow: 0 12px 26px rgba(38, 91, 66, 0.1); }
.nb-ex-avatar { width: 54px; height: 54px; font-size: 22px; margin-bottom: 10px; box-shadow: 0 6px 14px rgba(38, 91, 66, 0.14); }
.nb-expert-card h3 { margin: 0 0 4px; font-size: 16px; font-weight: 800; color: #263f33; }
.nb-ex-skills { margin: 0; min-height: 20px; font-size: 12.5px; color: #3d8a68; font-weight: 600; line-height: 1.55; }
.nb-ex-divider { width: 78%; height: 1px; margin: 14px 0 12px; background: #e9f0eb; }
.nb-ex-stats { display: flex; justify-content: center; gap: 26px; width: 100%; }
.nb-ex-stats div { display: flex; flex-direction: column; gap: 2px; }
.nb-ex-stats strong { font-size: 18px; font-weight: 800; color: #274a39; line-height: 1.25; }
.nb-ex-stats span { font-size: 11.5px; color: #899990; }

/* ============ 空状态 ============ */
.nb-empty { padding: 30px 18px; text-align: center; color: #788a80; font-size: 13.5px; line-height: 1.7; border-radius: 14px; border: 1px dashed #d2e0d6; background: linear-gradient(180deg, #fbfdfb, #fff); }
.nb-empty-icon { display: inline-flex; align-items: center; justify-content: center; width: 44px; height: 44px; margin-bottom: 8px; border-radius: 13px; background: #eaf5ef; color: #2c7a60; font-weight: 800; font-size: 19px; }
.nb-empty p { margin: 0 auto; max-width: 420px; }

/* ============ 发布求助弹窗 ============ */
.nb-modal-mask {
  position: fixed;
  inset: 0;
  z-index: 120;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 42px 16px;
  overflow-y: auto;
  background: rgba(20, 43, 34, 0.44);
  backdrop-filter: blur(2px);
}
.nb-modal {
  width: 100%;
  max-width: 620px;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 24px 60px rgba(15, 42, 31, 0.26);
  overflow: hidden;
}
.nb-modal-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 18px 20px 14px; border-bottom: 1px solid #edf3ef; background: linear-gradient(135deg, #f4faf6, #fff); }
.nb-modal-head h3 { margin: 0 0 3px; font-size: 18px; font-weight: 800; color: #244435; }
.nb-modal-head p { margin: 0; font-size: 12.5px; color: #7f9087; line-height: 1.55; }
.nb-modal-close { width: 30px; height: 30px; border: 0; border-radius: 8px; background: #eef4f0; color: #5d7366; font-size: 20px; line-height: 1; cursor: pointer; flex-shrink: 0; }
.nb-modal-close:hover { background: #e3ede7; color: #2f5c47; }
.nb-modal-body { padding: 16px 20px 14px; max-height: 68vh; overflow-y: auto; }
.nb-modal-foot { display: flex; justify-content: flex-end; gap: 10px; padding: 13px 20px; border-top: 1px solid #edf3ef; background: #fbfdfc; }
.nb-field { margin-bottom: 13px; }
.nb-field > label { display: block; margin-bottom: 6px; font-size: 13px; font-weight: 600; color: #40584b; }
.nb-field .input { width: 100%; box-sizing: border-box; min-height: 40px; padding: 8px 11px; border-radius: 9px; border: 1px solid #dbe6df; background: #fbfdfc; color: #33483c; font-size: 13.5px; font-family: inherit; }
.nb-field .input:focus { outline: none; border-color: #4f9a73; background: #fff; box-shadow: 0 0 0 3px rgba(79, 154, 115, 0.12); }
.nb-area { min-height: 84px; padding: 9px 12px; resize: vertical; line-height: 1.65; }
.nb-label-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 6px; }
.nb-label-row label { margin: 0; font-size: 13px; font-weight: 600; color: #40584b; }
.nb-voice-btn { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px; border-radius: 999px; border: 1px solid #cfe3d8; background: #f3faf6; color: #1f6b57; font-size: 12px; font-weight: 600; cursor: pointer; }
.nb-voice-btn:hover { background: #e6f4ec; }
.nb-voice-btn.on { border-color: #c65a57; background: #fdeeed; color: #b44542; }
.nb-voice-btn:disabled { opacity: 0.65; cursor: not-allowed; }
.nb-voice-tip { margin: 6px 0 0; font-size: 12px; line-height: 1.5; color: #7d9188; }
.nb-cats { display: grid; grid-template-columns: repeat(auto-fit, minmax(120px, 1fr)); gap: 7px; }
.nb-cat-chip { display: flex; align-items: center; justify-content: center; gap: 5px; padding: 8px 6px; border: 1px solid #d7e4de; border-radius: 9px; background: #fff; color: #557066; font-size: 12.5px; cursor: pointer; }
.nb-cat-chip span { display: inline-flex; align-items: center; justify-content: center; width: 19px; height: 19px; border-radius: 50%; background: #eef5f0; color: #398372; font-size: 11px; font-weight: 800; }
.nb-cat-chip.on { background: #2f7d5c; border-color: #2f7d5c; color: #fff; font-weight: 700; }
.nb-cat-chip.on span { background: rgba(255, 255, 255, 0.22); color: #fff; }
.nb-times { display: flex; flex-wrap: wrap; gap: 6px; }
.nb-time-chip { padding: 6px 11px; border: 1px solid #d7e4de; border-radius: 8px; background: #fff; color: #557066; font-size: 12.5px; cursor: pointer; }
.nb-time-chip.on { background: #e8f4ef; border-color: #2f8a72; color: #1f6b57; font-weight: 650; }
.nb-upload { display: flex; flex-wrap: wrap; align-items: flex-start; gap: 8px; }
.nb-upload-box { position: relative; flex: 1; min-height: 84px; display: flex; align-items: center; justify-content: center; overflow: hidden; padding: 8px; border: 1.5px dashed #b9d4c8; border-radius: 11px; background: #f8fcfa; color: #4a8571; font-size: 13px; font-weight: 600; cursor: pointer; text-align: center; }
.nb-upload-box:hover { border-color: #4ca88a; background: #f1faf6; }
.nb-upload-box input { position: absolute; inset: 0; opacity: 0; cursor: pointer; }
.nb-upload-box img { max-width: 100%; max-height: 130px; border-radius: 8px; display: block; }
.nb-clear-photo { align-self: flex-start; padding: 6px 10px; border: 1px solid #d8e6df; border-radius: 8px; background: #fff; color: #547366; font-size: 12px; cursor: pointer; }
.nb-readonly { padding: 10px 12px; border-radius: 9px; background: #f2f7f4; color: #2c6350; font-size: 13.5px; font-weight: 650; line-height: 1.6; }
.nb-proxy-hint { margin: 6px 0 0; font-size: 12px; line-height: 1.55; color: #8a7a55; }
.nb-hint { margin: 7px 0 0; font-size: 12px; line-height: 1.65; color: #93a49b; }

@media (max-width: 860px) {
  .nb-board-grid { grid-template-columns: 1fr; }
}
@media (max-width: 640px) {
  .nb-title { font-size: 22px; }
  .nb-tabs { width: 100%; box-sizing: border-box; overflow-x: auto; flex-wrap: nowrap; }
  .nb-tab { white-space: nowrap; }
  .nb-toolbar { padding: 8px; }
  .nb-filter-group { width: 100%; overflow-x: auto; }
  .nb-sort { flex: 1; }
  .nb-progress { overflow-x: auto; padding-bottom: 4px; }
  .nb-pstep { width: 58px; }
  .nb-modal-mask { padding: 16px 10px; }
  .nb-modal-body { max-height: 72vh; }
}
:global(.elder-mode) .nb-title { font-size: 34px; }
:global(.elder-mode) .nb-sub, :global(.elder-mode) .nb-bc-content, :global(.elder-mode) .nb-mc-content { font-size: 19px; }
:global(.elder-mode) .nb-bc-title, :global(.elder-mode) .nb-mc-title { font-size: 22px; }
</style>
