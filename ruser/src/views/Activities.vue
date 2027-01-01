<template>
  <div class="page act-page">
    <header class="act-hero">
      <div class="act-head">
        <span class="act-live"><i></i>社区活动 · 本周</span>
        <h2>社区活动</h2>
        <p>线上学兴趣，线下聚邻里。看完课程直达对应活动报名，到场出示签到码给网格员扫码核销。</p>
      </div>
      <div class="act-stats">
        <div><b>{{ allList.length }}</b><span>全部活动</span></div>
        <div><b>{{ openCount }}</b><span>报名中</span></div>
        <div><b>{{ signedCount }}</b><span>我已报名</span></div>
      </div>
    </header>

    <!-- 顶部主 Tab：兴趣娱乐 / 活动报名 -->
    <div class="act-main-tabs">
      <button :class="{ on: tab === 'course' }" @click="goTab('course')">
        <span class="mt-ico">学</span>兴趣娱乐
      </button>
      <button :class="{ on: tab === 'signup' }" @click="goTab('signup')">
        <span class="mt-ico">聚</span>活动报名
      </button>
    </div>

    <!-- ==================== 兴趣娱乐 Tab ==================== -->
    <section v-show="tab === 'course'" class="course-section">
      <p class="section-tip">挑一个感兴趣的分类，看一节免费入门课，底部可直达线下活动。</p>

      <!-- 4 个横向大分类按钮 -->
      <div class="cat-bar">
        <button v-for="c in categories" :key="c.key"
                :class="['cat-btn', { on: cat === c.key }]"
                :style="catStyle(c)"
                @click="cat = c.key">
          <span class="cat-ico">{{ c.icon }}</span>
          <span class="cat-label">{{ c.label }}</span>
        </button>
      </div>

      <!-- 课程列表：一屏 2 张卡片 -->
      <div v-if="filteredCourses.length === 0" class="act-empty">该分类暂无课程</div>
      <div v-else class="course-grid">
        <article v-for="c in filteredCourses" :key="c.id" class="course-card" @click="openCourse(c)">
          <div class="course-cover" :style="coverStyle(c)">
            <img v-if="c.cover" :src="coverUrl(c.cover)" :alt="c.title" loading="lazy" />
            <span v-else class="cover-watermark">{{ catOf(c.cat).icon }}</span>
            <span class="cover-play">▶</span>
          </div>
          <div class="course-body">
            <h3 class="course-title">{{ c.title }}</h3>
            <div class="course-meta">
              <span class="dur">⏱ {{ c.duration }}</span>
              <TtsButton :text="c.title + '。' + c.intro" />
            </div>
          </div>
        </article>
      </div>
    </section>

    <!-- ==================== 活动报名 Tab ==================== -->
    <section v-show="tab === 'signup'" class="signup-section">
      <div class="act-toolbar">
        <div class="seg">
          <button :class="{ on: status === '' }" @click="status = ''">全部活动</button>
          <button :class="{ on: status === '报名中' }" @click="status = '报名中'">报名中</button>
          <button :class="{ on: status === '已结束' }" @click="status = '已结束'">已结束</button>
        </div>
        <div class="toolbar-right">
          <button class="btn plain" @click="load">刷新</button>
          <button class="btn mine-btn" @click="showMine = true">
            我的报名<b v-if="signedCount">{{ signedCount }}</b>
          </button>
        </div>
      </div>

      <div v-if="list.length === 0" class="act-empty">暂无活动</div>
      <div v-else class="act-grid">
        <article v-for="a in list" :key="a.id" :id="'act-' + a.id"
                 :class="['act-card', { flash: a.id === flashId }]">
          <div class="cover" :style="coverStyleForType(a.type)">
            <img v-if="a.cover" :src="coverUrl(a.cover)" :alt="a.title" loading="lazy" />
            <span v-else class="cover-watermark">{{ (a.type || '活动').slice(0, 2) }}</span>
            <span class="badge" :class="statusClass(effStatus(a))">{{ effStatus(a) }}</span>
            <span v-if="a.signed" class="signed">✓ 已报名</span>
          </div>
          <div class="body">
            <div class="tags">
              <span class="type">{{ a.type }}</span>
              <span class="quota">{{ a.remain > 0 ? '还剩 ' + a.remain + ' 个名额' : '名额已满' }}</span>
            </div>
            <h3>{{ a.title }}</h3>
            <p class="meta">🕘 {{ fmt(a.startTime) }}</p>
            <p class="meta">📍 {{ a.place }}</p>
            <p class="desc">{{ a.content }}</p>
            <div class="bar"><i :style="{ width: pct(a) + '%' }"></i></div>
            <div class="actions">
              <button class="btn green" v-if="!a.signed"
                      :disabled="effStatus(a) !== '报名中'"
                      @click="signup(a)">我要报名</button>
              <button class="btn red" v-else @click="cancel(a)">取消报名</button>
            </div>
          </div>
        </article>
      </div>
    </section>

    <!-- ==================== 课程详情弹层 ==================== -->
    <div v-if="activeCourse" class="overlay" @click.self="closeCourse">
      <div class="course-detail" :style="detailTint(activeCourse)">
        <button class="close-x" @click="closeCourse" aria-label="关闭">×</button>

        <!-- 视频播放区：默认封面 + 播放按钮，点击后加载 B 站外链播放器 -->
        <div class="video-box" :style="playing ? null : coverStyle(activeCourse)">
          <iframe v-if="playing" class="video-iframe" :src="playerUrl(activeCourse)"
                  scrolling="no" border="0" frameborder="no" framespacing="0"
                  allowfullscreen="true"></iframe>
          <template v-else>
            <img v-if="activeCourse.cover" class="video-cover" :src="coverUrl(activeCourse.cover)" :alt="activeCourse.title" />
            <span v-else class="cover-watermark big">{{ catOf(activeCourse.cat).icon }}</span>
            <button class="play-btn" @click="startPlay" aria-label="播放">▶</button>
          </template>
        </div>

        <h2 class="detail-title">{{ activeCourse.title }}</h2>
        <div class="detail-sub">
          <span>⏱ {{ activeCourse.duration }}</span>
          <TtsButton :text="activeCourse.title + '。' + activeCourse.intro" />
        </div>
        <p class="detail-intro">{{ activeCourse.intro }}</p>

        <!-- 相关活动卡片：联动关键 -->
        <div v-if="relatedActivity(activeCourse)" class="related-card" @click="gotoActivity(activeCourse)">
          <div class="rel-left">
            <span class="rel-tag">相关活动</span>
            <strong>{{ relatedActivity(activeCourse).title }}</strong>
            <small>📍 {{ relatedActivity(activeCourse).place }} · {{ fmt(relatedActivity(activeCourse).startTime) }}</small>
          </div>
          <div class="rel-right">
            <span class="rel-status" :class="statusClass(effStatus(relatedActivity(activeCourse)))">
              {{ effStatus(relatedActivity(activeCourse)) }}
            </span>
            <span class="rel-go">去报名 →</span>
          </div>
        </div>
        <div v-else class="related-card disabled">
          <div class="rel-left">
            <span class="rel-tag">相关活动</span>
            <strong>{{ activeCourse.relatedActivity }}</strong>
            <small>活动筹备中，敬请期待</small>
          </div>
          <div class="rel-right"><span class="rel-status gray">暂未开放</span></div>
        </div>
      </div>
    </div>

    <!-- ==================== 我的报名 · 签到码面板 ==================== -->
    <div v-if="showMine" class="overlay" @click.self="showMine = false">
      <div class="mine-panel">
        <div class="mine-head">
          <h2>我的报名</h2>
          <button class="close-x" @click="showMine = false" aria-label="关闭">×</button>
        </div>
        <p class="mine-tip">到场后把签到码出示给网格员，扫码即可核销。</p>
        <div v-if="mySignups.length === 0" class="act-empty">还没有报名任何活动</div>
        <div v-else class="mine-list">
          <div v-for="s in mySignups" :key="s.id" class="mine-card">
            <div class="mine-info">
              <h3>{{ s.title }}</h3>
              <p class="meta">🕘 {{ fmt(s.startTime) }}</p>
              <p class="meta">📍 {{ s.place }}</p>
              <span class="mine-status" :class="s.signinStatus === '已签到' ? 'ok' : 'wait'">
                {{ s.signinStatus || '未签到' }}
              </span>
            </div>
            <div class="qr-box">
              <img :src="qrUrl(s.signupId)" alt="签到码" @error="onQrError($event)" />
              <span class="qr-code">签到码 {{ s.signupId }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import api from '../api';
import TtsButton from '../components/TtsButton.vue';

const WEEK = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];

// 4 个兴趣分类：书法绘画 / 摄影 / 戏曲舞蹈 / 手工园艺
const CATEGORIES = [
  { key: 'calligraphy', label: '书法绘画', icon: '书', c1: '#f3e3dc', c2: '#b9423e' },
  { key: 'photo',       label: '摄影',     icon: '影', c1: '#dde9f1', c2: '#2f6f8f' },
  { key: 'opera',       label: '戏曲舞蹈', icon: '戏', c1: '#eee0f0', c2: '#8a4f9e' },
  { key: 'craft',       label: '手工园艺', icon: '艺', c1: '#e1efe3', c2: '#3a8a5a' }
];

// 课程（前端静态数据；video 为 B 站外链播放器参数，点击播放时才加载 iframe；
// relatedActivity 与库中活动标题对应，实现联动）
const COURSES = [
  { id: 1,  cat: 'calligraphy', title: '楷书入门·第一讲',     duration: '8 分钟',
    intro: '从最基本的横、竖、撇、捺讲起，掌握起笔、行笔、收笔的要领，零基础也能写好第一个字。',
    relatedActivity: '社区书画展',
    video: { aid: '41503988', bvid: 'BV1Nt411b7Bu', cid: '72887069' } },
  { id: 2,  cat: 'calligraphy', title: '行书连笔技巧',       duration: '10 分钟',
    intro: '学习行书常用的连笔与书写节奏，让字从工整走向流畅，日常记录更省力。',
    relatedActivity: '社区书画展',
    video: { aid: '208849706', bvid: 'BV1Lh41187Qx', cid: '429745707' } },
  { id: 3,  cat: 'calligraphy', title: '国画花鸟入门',       duration: '12 分钟',
    intro: '认识毛笔与墨色变化，跟着老师临摹一幅简单的兰花小品，感受水墨趣味。',
    relatedActivity: '社区书画展',
    video: { aid: '387524603', bvid: 'BV1yd4y197NE', cid: '819033288' } },
  { id: 4,  cat: 'photo',       title: '摄影基础·构图',       duration: '9 分钟',
    intro: '三分法、对称构图与引导线，用好这几招，手机也能拍出有美感的照片。',
    relatedActivity: '社区摄影采风',
    video: { aid: '116831364975101', bvid: 'BV1R2T56XEHr', cid: '39496386263' } },
  { id: 5,  cat: 'photo',       title: '手机拍照光线技巧',    duration: '7 分钟',
    intro: '顺光、逆光、侧光分别适合拍什么？学会看光线，人像和风景都更出彩。',
    relatedActivity: '社区摄影采风',
    video: { aid: '261084073', bvid: 'BV14e411T7md', cid: '846334380' } },
  { id: 6,  cat: 'photo',       title: '人物抓拍小窍门',      duration: '8 分钟',
    intro: '如何抓拍到家人自然生动的表情，告别闭眼和僵硬，留下温暖瞬间。',
    relatedActivity: '社区摄影采风',
    video: { aid: '115745291830529', bvid: 'BV1sJqfBNEQ5', cid: '34838284473' } },
  { id: 7,  cat: 'opera',       title: '京剧唱腔入门·第一讲', duration: '11 分钟',
    intro: '了解京剧的行当与念白韵味，学一段经典念白的咬字与气口，开口就能唱。',
    relatedActivity: '社区戏曲汇演',
    video: { aid: '406024089', bvid: 'BV1TV411N7Ts', cid: '1269335027' } },
  { id: 8,  cat: 'opera',       title: '广场舞基础步',        duration: '9 分钟',
    intro: '十六步、三十二步基本步法分解教学，跟着节拍慢慢练，强身健体又开心。',
    relatedActivity: '社区戏曲汇演',
    video: { aid: '759455478', bvid: 'BV1X64y1q7se', cid: '378947573' } },
  { id: 9,  cat: 'opera',       title: '戏曲身段入门',        duration: '10 分钟',
    intro: '台步、水袖的基本动作分解，居家一小块地方就能练，身姿更挺拔。',
    relatedActivity: '社区戏曲汇演',
    video: { aid: '711692533', bvid: 'BV1ZD4y1U7QQ', cid: '223561042' } },
  { id: 10, cat: 'craft',       title: '多肉盆栽入门',        duration: '8 分钟',
    intro: '选盆、配土、浇水与日照管理，养出胖乎乎的多肉，新手也不翻车。',
    relatedActivity: '社区手作园艺市集',
    video: { aid: '1600557589', bvid: 'BV1A2421w7zK', cid: '1437546689' } },
  { id: 11, cat: 'craft',       title: '剪纸窗花制作',        duration: '10 分钟',
    intro: '一把剪刀、一张红纸，剪出喜庆的窗花，过年过节贴在家里添喜气。',
    relatedActivity: '社区手作园艺市集',
    video: { aid: '863005222', bvid: 'BV1KG4y1X7uA', cid: '972809274' } },
  { id: 12, cat: 'craft',       title: '家庭插花入门',        duration: '9 分钟',
    intro: '三种常见居家花型的搭配与保鲜技巧，用几枝花让客厅亮起来。',
    relatedActivity: '社区手作园艺市集',
    video: { aid: '90660054', bvid: 'BV1D7411w7At', cid: '154820738' } }
];

// 视频真实封面（已从 B 站下载到本地 covers/course-{id}.jpg，与课程 id 一一对应）
COURSES.forEach((c) => { c.cover = 'covers/course-' + c.id + '.jpg'; });

export default {
  components: { TtsButton },
  data() {
    return {
      allList: [],
      status: '',
      cat: 'calligraphy',
      activeCourse: null,
      playing: false,
      showMine: false,
      flashId: 0
    };
  },
  computed: {
    tab() {
      return this.$route.query.tab === 'signup' ? 'signup' : 'course';
    },
    categories() { return CATEGORIES; },
    list() {
      if (!this.status) { return this.allList; }
      // 已报满是派生状态：报名中且名额用尽
      if (this.status === '已报满') {
        return this.allList.filter((a) => a.status === '报名中' && Number(a.remain) <= 0);
      }
      return this.allList.filter((a) => a.status === this.status);
    },
    filteredCourses() {
      return COURSES.filter((c) => c.cat === this.cat);
    },
    openCount() {
      return this.allList.filter((a) => a.status === '报名中' && Number(a.remain) > 0).length;
    },
    signedCount() {
      return this.allList.filter((a) => a.signed).length;
    },
    mySignups() {
      return this.allList.filter((a) => a.signed);
    }
  },
  watch: {
    '$route.query.highlight'(id) {
      if (id) { this.scrollToActivity(Number(id)); }
    },
    '$route.query.tab'() {
      // 切到活动报名时若带 highlight，滚动定位
      const id = Number(this.$route.query.highlight || 0);
      if (this.tab === 'signup' && id) { this.scrollToActivity(id); }
    }
  },
  async mounted() {
    await this.load();
    const id = Number(this.$route.query.highlight || 0);
    if (this.tab === 'signup' && id) { this.scrollToActivity(id); }
  },
  methods: {
    playerUrl(c) {
      const v = c.video || {};
      return 'https://player.bilibili.com/player.html?isOutside=true'
        + '&aid=' + v.aid + '&bvid=' + v.bvid + '&cid=' + v.cid
        + '&p=1&autoplay=1&high_quality=1';
    },
    async load() {
      const res = await api.get('/activities', { status: '' });
      this.allList = res.data || [];
    },
    goTab(t) {
      this.$router.replace({ query: { ...this.$route.query, tab: t, highlight: undefined } });
    },
    catOf(key) {
      return CATEGORIES.find((c) => c.key === key) || CATEGORIES[0];
    },
    catStyle(c) {
      return { '--c1': c.c1, '--c2': c.c2 };
    },
    coverStyle(c) {
      const cc = this.catOf(c.cat);
      return { background: `linear-gradient(135deg, ${cc.c1}, ${cc.c2})` };
    },
    coverStyleForType(type) {
      const map = {
        '义诊': ['#fde9e7', '#c34e48'], '免费理发': ['#fdf0e0', '#d98b3a'],
        '反诈科普': ['#e8eef8', '#3a5fa8'], '老年课堂': ['#e7f2ed', '#2f8f6a'],
        '健身活动': ['#e6f3ec', '#2f9e6b'],
        '邻里活动': ['#fdf3e0', '#d99a2f'], '文化活动': ['#eee0f0', '#8a4f9e']
      };
      const [c1, c2] = map[type] || ['#eef5f1', '#1f6b57'];
      return { background: `linear-gradient(135deg, ${c1}, ${c2})` };
    },
    detailTint(c) {
      const cc = this.catOf(c.cat);
      return { '--tint': cc.c2 };
    },
    openCourse(c) {
      this.activeCourse = c;
      this.playing = false;
    },
    closeCourse() {
      this.activeCourse = null;
      this.playing = false;
    },
    startPlay() {
      this.playing = true;
    },
    relatedActivity(course) {
      return this.allList.find((a) => a.title === course.relatedActivity) || null;
    },
    gotoActivity(course) {
      const a = this.relatedActivity(course);
      if (!a) { return; }
      this.closeCourse();
      this.$router.replace({ query: { tab: 'signup', highlight: a.id } });
    },
    scrollToActivity(id) {
      this.flashId = 0;
      this.$nextTick(() => {
        const el = document.getElementById('act-' + id);
        if (el) {
          el.scrollIntoView({ behavior: 'smooth', block: 'center' });
          this.flashId = id;
          setTimeout(() => { if (this.flashId === id) { this.flashId = 0; } }, 2600);
        }
      });
    },
    effStatus(a) {
      if (a.status === '报名中' && Number(a.remain) <= 0) { return '已报满'; }
      return a.status || '报名中';
    },
    statusClass(s) {
      if (s === '报名中') { return 'ok'; }
      if (s === '已报满') { return 'warn'; }
      return 'gray';
    },
    async signup(a) {
      const res = await api.post('/activities', { action: 'signup', activityId: a.id });
      alert(res.msg);
      await this.load();
    },
    async cancel(a) {
      if (!confirm('确定取消报名该活动吗？')) { return; }
      const res = await api.post('/activities', { action: 'cancel', activityId: a.id });
      alert(res.msg);
      await this.load();
    },
    coverUrl(c) {
      if (!c) { return ''; }
      if (/^https?:/i.test(c)) { return c; }
      // 相对当前应用目录（/WarmVillage/ruser/ 或 /red/ruser/），随部署上下文解析
      return String(c).replace(/^\//, '');
    },
    fmt(s) {
      if (!s) { return '待定'; }
      const d = new Date(String(s).replace(' ', 'T'));
      if (isNaN(d.getTime())) { return s; }
      const p = (n) => (n < 10 ? '0' + n : '' + n);
      return `${d.getMonth() + 1}月${d.getDate()}日 ${WEEK[d.getDay()]} ${p(d.getHours())}:${p(d.getMinutes())}`;
    },
    pct(a) {
      const q = Number(a.quota || 0);
      if (!q) { return 0; }
      const used = Math.max(0, q - Number(a.remain || 0));
      return Math.min(100, Math.round((used / q) * 100));
    },
    qrUrl(signupId) {
      return 'https://api.qrserver.com/v1/create-qr-code/?size=170x170&margin=6&data='
        + encodeURIComponent('WV-ACT-' + signupId);
    },
    onQrError(e) {
      e.target.style.display = 'none';
    }
  }
};
</script>

<style scoped>
.act-page { max-width: 1280px; }

.act-hero {
  display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 20px;
  padding: 26px 30px; margin-bottom: 18px; border-radius: 20px;
  background: linear-gradient(120deg, #f4fbf7, #eef7f3 55%, #f7fbf9);
  border: 1px solid #e2efe9; box-shadow: 0 10px 26px rgba(24, 80, 64, .06);
}
.act-live { display: inline-flex; align-items: center; gap: 8px; padding: 5px 12px; border-radius: 999px; background: #fff; color: #2f7a66; font-size: 13px; font-weight: 650; border: 1px solid #dbeae3; }
.act-live i { width: 8px; height: 8px; border-radius: 50%; background: #39b57f; box-shadow: 0 0 0 4px rgba(57, 181, 127, .16); }
.act-head h2 { margin: 12px 0 6px; font-size: 26px; font-weight: 800; color: #1d3b33; }
.act-head p { margin: 0; max-width: 560px; font-size: 13.5px; color: #7d9188; line-height: 1.6; }
.act-stats { display: flex; gap: 28px; }
.act-stats div { text-align: center; }
.act-stats b { display: block; font-size: 26px; font-weight: 800; color: #1f6b57; line-height: 1.25; }
.act-stats span { font-size: 12.5px; color: #8aa198; }

/* 顶部主 Tab */
.act-main-tabs { display: flex; gap: 10px; margin-bottom: 18px; }
.act-main-tabs button {
  flex: 1; display: flex; align-items: center; justify-content: center; gap: 10px;
  padding: 14px 18px; border: 1.5px solid #e2efe9; border-radius: 14px; background: #fff;
  color: #5c7569; font-size: 16px; font-weight: 700; cursor: pointer; transition: all .18s; font-family: inherit;
}
.act-main-tabs .mt-ico {
  width: 30px; height: 30px; display: grid; place-items: center; border-radius: 9px;
  background: #eef5f1; color: #1f6b57; font-size: 15px; font-weight: 800;
}
.act-main-tabs button.on {
  background: linear-gradient(120deg, #1f6b57, #2f8f6a); color: #fff; border-color: transparent;
  box-shadow: 0 8px 18px rgba(31, 107, 87, .25);
}
.act-main-tabs button.on .mt-ico { background: rgba(255,255,255,.2); color: #fff; }

.section-tip { margin: 0 0 14px; font-size: 13.5px; color: #7d9188; }

/* 分类按钮条 */
.cat-bar { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 18px; }
.cat-btn {
  display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 16px 10px;
  border: 1.5px solid #e2efe9; border-radius: 16px; background: #fff; cursor: pointer;
  font-family: inherit; transition: all .18s;
}
.cat-btn .cat-ico {
  width: 44px; height: 44px; display: grid; place-items: center; border-radius: 13px;
  background: linear-gradient(135deg, var(--c1), #fff); color: var(--c2); font-size: 22px; font-weight: 800;
  border: 1px solid rgba(0,0,0,.04);
}
.cat-btn .cat-label { font-size: 15px; font-weight: 750; color: #3a4d45; }
.cat-btn.on { border-color: var(--c2); background: linear-gradient(135deg, var(--c1), #fff); box-shadow: 0 8px 18px rgba(0,0,0,.08); }
.cat-btn.on .cat-ico { background: var(--c2); color: #fff; }
.cat-btn.on .cat-label { color: var(--c2); }

/* 课程网格：一屏 2 张 */
.course-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; }
.course-card {
  overflow: hidden; border-radius: 18px; background: #fff; cursor: pointer;
  border: 1px solid #e6efea; box-shadow: 0 8px 22px rgba(22, 78, 62, .06);
  transition: transform .18s, box-shadow .18s;
}
.course-card:hover { transform: translateY(-3px); box-shadow: 0 14px 30px rgba(22, 78, 62, .12); }
.course-cover { position: relative; aspect-ratio: 16 / 9; overflow: hidden; }
.course-cover img { width: 100%; height: 100%; object-fit: cover; display: block; }
.cover-watermark {
  position: absolute; inset: 0; display: grid; place-items: center;
  font-size: 78px; font-weight: 900; color: rgba(255,255,255,.55); letter-spacing: 4px;
  text-shadow: 0 2px 8px rgba(0,0,0,.08); pointer-events: none;
}
.cover-watermark.big { font-size: 110px; }
.cover-play {
  position: absolute; left: 50%; top: 50%; transform: translate(-50%, -50%);
  width: 52px; height: 52px; display: grid; place-items: center; border-radius: 50%;
  background: rgba(255,255,255,.92); color: #1f6b57; font-size: 18px; padding-left: 4px;
  box-shadow: 0 6px 16px rgba(0,0,0,.2);
}
.course-body { padding: 14px 18px 16px; }
.course-title { margin: 0 0 10px; font-size: 22px; font-weight: 800; color: #1d3b33; line-height: 1.35; }
.course-meta { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.course-meta .dur { font-size: 13.5px; color: #6e857b; font-weight: 650; }

/* 活动报名 */
.act-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 16px; }
.toolbar-right { display: flex; align-items: center; gap: 10px; }
.mine-btn { position: relative; }
.mine-btn b {
  display: inline-grid; place-items: center; min-width: 22px; height: 22px; margin-left: 6px;
  padding: 0 6px; border-radius: 999px; background: #b9423e; color: #fff; font-size: 12px;
}
.seg { display: inline-flex; padding: 4px; gap: 4px; border-radius: 999px; background: #eef5f1; }
.seg button { padding: 7px 16px; border: none; border-radius: 999px; background: transparent; color: #5c7569; font-size: 13.5px; cursor: pointer; transition: all .18s; font-family: inherit; }
.seg button.on { background: #fff; color: #1f6b57; font-weight: 700; box-shadow: 0 2px 8px rgba(24, 80, 64, .12); }

.act-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 20px; }
.act-card {
  display: flex; flex-direction: column; overflow: hidden; border-radius: 18px; background: #fff;
  border: 1px solid #e6efea; box-shadow: 0 8px 22px rgba(22, 78, 62, .06);
  transition: transform .18s, box-shadow .18s; scroll-margin-top: 90px;
}
.act-card:hover { transform: translateY(-3px); box-shadow: 0 14px 30px rgba(22, 78, 62, .12); }
.act-card.flash { animation: flashCard 2.4s ease; }
@keyframes flashCard {
  0%   { box-shadow: 0 0 0 3px rgba(185,66,62,.0), 0 8px 22px rgba(22,78,62,.06); }
  15%  { box-shadow: 0 0 0 4px rgba(185,66,62,.55), 0 14px 30px rgba(185,66,62,.2); transform: translateY(-3px); }
  80%  { box-shadow: 0 0 0 4px rgba(185,66,62,.35), 0 14px 30px rgba(185,66,62,.15); }
  100% { box-shadow: 0 0 0 3px rgba(185,66,62,0), 0 8px 22px rgba(22,78,62,.06); }
}
.cover { position: relative; aspect-ratio: 16 / 9; overflow: hidden; }
.cover img { width: 100%; height: 100%; object-fit: cover; display: block; }
.badge { position: absolute; top: 12px; left: 12px; padding: 4px 12px; border-radius: 999px; font-size: 12.5px; font-weight: 700; color: #fff; backdrop-filter: blur(2px); }
.badge.ok { background: rgba(47, 156, 125, .94); }
.badge.warn { background: rgba(217, 138, 47, .95); }
.badge.gray { background: rgba(120, 138, 130, .88); }
.signed { position: absolute; top: 12px; right: 12px; padding: 4px 11px; border-radius: 999px; background: rgba(255, 255, 255, .92); color: #1f6b57; font-size: 12px; font-weight: 700; }

.body { display: flex; flex-direction: column; flex: 1; padding: 16px 18px 18px; }
.tags { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
.type { padding: 3px 10px; border-radius: 8px; background: #eef7f3; color: #2f7a66; font-size: 12px; font-weight: 650; }
.quota { font-size: 12.5px; color: #93a69d; font-weight: 600; }
.body h3 { margin: 0 0 8px; font-size: 18px; font-weight: 750; color: #1d3b33; line-height: 1.4; }
.meta { margin: 0 0 4px; font-size: 13px; color: #6e857b; }
.desc {
  margin: 10px 0 12px; font-size: 13px; line-height: 1.65; color: #7d9188;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.bar { height: 6px; border-radius: 999px; background: #eef3f0; overflow: hidden; margin-bottom: 14px; }
.bar i { display: block; height: 100%; border-radius: 999px; background: linear-gradient(90deg, #4fc19b, #1f6b57); }
.actions { display: flex; align-items: center; gap: 10px; margin-top: auto; }
.actions .btn { flex: 1; height: 40px; border-radius: 11px; font-weight: 700; }
.act-empty { padding: 60px 0; text-align: center; color: #9aada4; border: 1px dashed #dfeae5; border-radius: 16px; }

/* 弹层 */
.overlay {
  position: fixed; inset: 0; z-index: 200; display: flex; align-items: center; justify-content: center;
  padding: 20px; background: rgba(20, 40, 33, .55); backdrop-filter: blur(3px);
}
.close-x {
  position: absolute; top: 12px; right: 14px; width: 36px; height: 36px; border: none; border-radius: 50%;
  background: rgba(255,255,255,.85); color: #555; font-size: 24px; line-height: 1; cursor: pointer; font-family: inherit;
}
.close-x:hover { background: #fff; color: #b9423e; }

/* 课程详情 */
.course-detail {
  position: relative; width: min(960px, 100%); max-height: 92vh; overflow-y: auto;
  background: #fff; border-radius: 22px; box-shadow: 0 24px 60px rgba(0,0,0,.3);
  border-top: 5px solid var(--tint, #1f6b57);
}
.video-box { position: relative; aspect-ratio: 16 / 9; overflow: hidden; border-radius: 22px 22px 0 0; background: #0c1210; }
.video-iframe { width: 100%; height: 100%; border: 0; display: block; }
.video-box .video-cover { width: 100%; height: 100%; object-fit: cover; display: block; }
.play-btn {
  position: absolute; left: 50%; top: 50%; transform: translate(-50%, -50%);
  width: 72px; height: 72px; border: none; border-radius: 50%; background: rgba(255,255,255,.95);
  color: var(--tint, #1f6b57); font-size: 26px; padding-left: 6px; cursor: pointer;
  box-shadow: 0 8px 24px rgba(0,0,0,.3); transition: transform .15s;
}
.play-btn:hover { transform: translate(-50%, -50%) scale(1.06); }
.detail-title { margin: 20px 24px 8px; font-size: 24px; font-weight: 800; color: #1d3b33; line-height: 1.35; }
.detail-sub { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin: 0 24px 12px; }
.detail-sub span { font-size: 14px; color: #6e857b; font-weight: 650; }
.detail-intro { margin: 0 24px 20px; font-size: 16.5px; line-height: 1.85; color: #3a4d45; }

/* 相关活动卡片 */
.related-card {
  margin: 0 24px 24px; padding: 16px 18px; border-radius: 16px; cursor: pointer;
  display: flex; align-items: center; justify-content: space-between; gap: 14px;
  background: linear-gradient(120deg, #fff7ef, #fff); border: 1.5px solid #f0d9b8;
  transition: all .18s;
}
.related-card:hover { border-color: #d98b3a; box-shadow: 0 8px 20px rgba(217, 139, 58, .18); transform: translateY(-2px); }
.related-card.disabled { cursor: default; opacity: .85; background: #f5f7f6; border-color: #e2e9e6; }
.related-card.disabled:hover { transform: none; box-shadow: none; border-color: #e2e9e6; }
.rel-left { display: flex; flex-direction: column; gap: 4px; min-width: 0; }
.rel-tag { font-size: 11.5px; font-weight: 750; color: #b97726; letter-spacing: 1px; }
.rel-left strong { font-size: 17px; font-weight: 800; color: #1d3b33; }
.rel-left small { font-size: 12.5px; color: #7d9188; }
.rel-right { display: flex; flex-direction: column; align-items: flex-end; gap: 6px; flex: 0 0 auto; }
.rel-status { padding: 3px 11px; border-radius: 999px; font-size: 12px; font-weight: 700; color: #fff; }
.rel-status.ok { background: #2f9c7d; }
.rel-status.warn { background: #d98a2f; }
.rel-status.gray { background: #93a69d; }
.rel-go { font-size: 14px; font-weight: 800; color: #b97726; }

/* 我的报名面板 */
.mine-panel { position: relative; width: min(560px, 100%); max-height: 88vh; overflow-y: auto; background: #fff; border-radius: 22px; box-shadow: 0 24px 60px rgba(0,0,0,.3); }
.mine-head { display: flex; align-items: center; justify-content: space-between; padding: 20px 24px 8px; }
.mine-head h2 { margin: 0; font-size: 22px; font-weight: 800; color: #1d3b33; }
.mine-tip { margin: 0 24px 14px; font-size: 13.5px; color: #7d9188; }
.mine-list { padding: 0 24px 24px; display: flex; flex-direction: column; gap: 14px; }
.mine-card {
  display: flex; gap: 16px; padding: 16px; border-radius: 16px;
  background: #f9fbfa; border: 1px solid #e6efea;
}
.mine-info { flex: 1; min-width: 0; }
.mine-info h3 { margin: 0 0 6px; font-size: 17px; font-weight: 800; color: #1d3b33; }
.mine-status { display: inline-block; margin-top: 8px; padding: 3px 11px; border-radius: 999px; font-size: 12.5px; font-weight: 700; }
.mine-status.ok { background: #e6f5ed; color: #216a4f; }
.mine-status.wait { background: #fff3e0; color: #b97726; }
.qr-box { flex: 0 0 auto; display: flex; flex-direction: column; align-items: center; gap: 6px; }
.qr-box img { width: 110px; height: 110px; border: 1px solid #e2e9e6; border-radius: 10px; background: #fff; padding: 6px; }
.qr-code { font-size: 12px; color: #6e857b; font-weight: 650; letter-spacing: .5px; }

/* 老人模式适配 */
.elder-mode .act-page { max-width: 1320px; }
.elder-mode .course-detail { width: min(1120px, 96vw); }
.elder-mode .act-head h2 { font-size: 32px; }
.elder-mode .act-head p { font-size: 17px; }
.elder-mode .act-stats b { font-size: 30px; }
.elder-mode .act-stats span { font-size: 15px; }
.elder-mode .act-main-tabs button { font-size: 22px; padding: 18px; }
.elder-mode .act-main-tabs .mt-ico { width: 40px; height: 40px; font-size: 20px; }
.elder-mode .section-tip { font-size: 17px; }
.elder-mode .cat-btn { padding: 20px 10px; }
.elder-mode .cat-btn .cat-ico { width: 56px; height: 56px; font-size: 28px; }
.elder-mode .cat-btn .cat-label { font-size: 19px; }
.elder-mode .course-title { font-size: 26px; }
.elder-mode .course-meta .dur { font-size: 17px; }
.elder-mode .body h3 { font-size: 23px; }
.elder-mode .meta { font-size: 16.5px; }
.elder-mode .desc { font-size: 16.5px; }
.elder-mode .detail-title { font-size: 30px; }
.elder-mode .detail-intro { font-size: 21px; }
.elder-mode .rel-left strong { font-size: 21px; }
.elder-mode .mine-head h2 { font-size: 28px; }
.elder-mode .mine-info h3 { font-size: 21px; }
.elder-mode .qr-box img { width: 130px; height: 130px; }
.recruit-box { margin-top: 18px; padding: 16px; border: 1px dashed #cfe3d8; border-radius: 14px; background: #f7fbf9; }
.recruit-head { display: flex; flex-direction: column; gap: 4px; margin-bottom: 10px; }
.recruit-head b { color: #1d3b33; }
.recruit-head span { color: #7d9188; font-size: 13px; }
.recruit-item { display: flex; align-items: center; gap: 12px; padding: 10px 0; border-top: 1px solid #e8f1ec; }
.ri-main { flex: 1; }
.ri-main b { color: #1d3b33; }
.ri-main p { margin: 4px 0; color: #6d8378; font-size: 13px; }
.ri-main small { color: #8aa397; }
</style>
