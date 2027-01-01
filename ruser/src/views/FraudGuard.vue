<template>
  <div class="fraud-page">
    <header class="hero">
      <div class="hero-copy">
        <span class="hero-kicker">AI 反诈助手</span>
        <h1>反诈防骗</h1>
        <p>把可疑的短信、聊天截图传上来，AI 帮您判断是不是诈骗，并告诉您接下来该怎么办。</p>
        <div class="hero-tags">
          <span>截图识别</span>
          <span>风险分析</span>
          <span>处置建议</span>
        </div>
      </div>
      <div class="hero-visual" aria-hidden="true">
        <svg class="hero-shield" viewBox="0 0 96 108">
          <defs>
            <linearGradient id="fraudShield" x1="18" y1="8" x2="78" y2="98" gradientUnits="userSpaceOnUse">
              <stop stop-color="#b9e8ff"/>
              <stop offset="0.48" stop-color="#65b7ef"/>
              <stop offset="1" stop-color="#3478c7"/>
            </linearGradient>
            <linearGradient id="fraudShieldTop" x1="48" y1="8" x2="48" y2="52" gradientUnits="userSpaceOnUse">
              <stop stop-color="#d7f3ff" stop-opacity="0.82"/>
              <stop offset="1" stop-color="#9bdcff" stop-opacity="0.18"/>
            </linearGradient>
          </defs>
          <path d="M48 4 86 18v32c0 25-15 42-38 54C25 92 10 75 10 50V18z" fill="url(#fraudShield)"/>
          <path d="M48 4 86 18v25c-12 8-25 10-38 10S22 51 10 43V18z" fill="url(#fraudShieldTop)"/>
          <path d="M48 12 78 23v26c0 20-11 34-30 45-19-11-30-25-30-45V23z" fill="none" stroke="#d9f3ff" stroke-opacity="0.18" stroke-width="2"/>
        </svg>
      </div>
    </header>

    <div class="layout">
      <main class="col-main">
        <section class="scan-card">
          <div class="card-head">
            <h2>可疑内容检测</h2>
            <span class="card-hint">短信 · 聊天记录 · 网页截图都行</span>
          </div>

          <div class="upload-area" role="button" tabindex="0" @click="pick" @keyup.enter="pick">
            <img v-if="preview" :src="preview" alt="待识别截图" class="preview" />
            <div v-else class="upload-hint">
              <span class="plus">＋</span>
              <strong>点这里上传截图</strong>
              <span>短信、聊天记录、陌生链接页面都可以 · PNG / JPG</span>
            </div>
            <input ref="file" type="file" accept="image/*" hidden @change="onFile" />
          </div>

          <div class="or-line"><span>识别不出文字？也可以把内容粘贴到这里</span></div>

          <textarea
            v-model="manualText"
            class="manual-input"
            rows="3"
            placeholder="例如：您的快递丢失，请点击链接办理双倍理赔……"
          ></textarea>

          <div class="actions">
            <button class="btn main-btn" :disabled="busy" @click="scan">
              {{ busy ? 'AI 正在识别…' : '开始 AI 识别 →' }}
            </button>
            <button class="btn plain" @click="loadSample">填入诈骗示例</button>
            <button v-if="preview || manualText" class="btn plain" @click="clearAll">清空</button>
            <span class="demo-note">演示环境，内容仅在本页处理</span>
          </div>

          <p v-if="errorText" class="error-tip">{{ errorText }}</p>
        </section>

        <section v-if="result" class="result-card" :class="levelClass">
          <div class="result-head">
            <span class="level-badge">{{ result.level }}</span>
            <span class="score-pill">风险分 {{ result.score }}</span>
            <span class="source">{{ result.ocrUsed ? '截图文字识别' : '文本检测' }}</span>
          </div>
          <div class="meter"><i :style="{ width: scorePct + '%' }"></i></div>
          <p class="verdict">{{ summaryText }}</p>

          <div v-if="result.matched && result.matched.length" class="chips">
            <span v-for="m in result.matched" :key="m.category" class="chip">{{ m.category }}</span>
          </div>

          <div v-if="result.advice && result.advice.length" class="advice">
            <h3>建议这样做</h3>
            <ol>
              <li v-for="(a, i) in result.advice" :key="i">{{ a }}</li>
            </ol>
          </div>

          <details v-if="result.text" class="recognized">
            <summary>查看识别到的文字</summary>
            <pre>{{ result.text }}</pre>
          </details>

          <div class="result-foot">
            <TtsButton :text="speakText" />
            <span class="disclaimer">结果仅供参考。涉及转账，请先联系家人或拨打 96110 核实。</span>
          </div>
        </section>
      </main>

      <aside class="col-side">
        <router-link to="/fraud-race" class="race-entry">
          <span class="race-new">新增</span>
          <strong>反诈大闯关</strong>
          <p>和 AI 反诈小卫士赛跑答题，答对前进一格，赢了上擂主榜</p>
          <span class="race-go">开始 PK <b aria-hidden="true">→</b></span>
        </router-link>

        <section class="hot-card">
          <span class="hot-label">反诈专线</span>
          <strong class="hot-num">96110</strong>
          <p>被要求转账、拿不准对方身份，先打这个电话问一问</p>
          <div class="hot-foot">报警电话 <b>110</b></div>
        </section>

        <section class="steps-card">
          <h3>转账前，先做三步</h3>
          <ol>
            <li><b>停</b><span>不转账、不点链接、不给验证码</span></li>
            <li><b>问</b><span>打电话给子女或社区网格员</span></li>
            <li><b>查</b><span>拨 96110 核实对方身份</span></li>
          </ol>
        </section>
      </aside>
    </div>

    <section class="edu">
      <div class="edu-head">
        <h2>防诈小课堂</h2>
        <span>6 个最常见的骗局特征，记住就不会上当。</span>
      </div>
      <div class="edu-grid">
        <article v-for="(tip, i) in tips" :key="tip.title" class="tip-card">
          <span class="tip-no">{{ i + 1 }}</span>
          <h3>{{ tip.title }}</h3>
          <p>{{ tip.body }}</p>
        </article>
      </div>
    </section>
  </div>
</template>

<script>
import api from '../api';
import TtsButton from '../components/TtsButton.vue';

export default {
  components: { TtsButton },
  data() {
    return {
      preview: '',
      imageBase64: '',
      manualText: '',
      busy: false,
      result: null,
      errorText: '',
      tips: [
        { title: '公检法不会电话办案', body: '不会让你转账到“安全账户”，也不会让你下载软件自证清白。挂断后拨 110 或 96110。' },
        { title: '验证码就是钱', body: '任何人要验证码、银行卡密码都别给，包括自称银行、客服、公安的人。' },
        { title: '陌生链接不要点', body: '短信、群聊里的链接可能是假网站，填了身份证和卡号就会被盗刷。' },
        { title: '稳赚不赔是陷阱', body: '“高息理财、内部消息、导师带单”都是骗局，钱转出去很难追回。' },
        { title: '刷单返利先甜后苦', body: '前几单小额返利只为骗取信任，后面越垫越多，本金就拿不回来了。' },
        { title: '转账之前停一停', body: '先挂断电话，给子女、社区网格员打个电话，或直接拨 96110 问一问。' }
      ]
    };
  },
  computed: {
    levelClass() {
      if (!this.result) return '';
      return {
        高危: 'lv-danger',
        可疑: 'lv-warn',
        低风险: 'lv-info',
        未见明显诈骗特征: 'lv-ok'
      }[this.result.level] || 'lv-ok';
    },
    summaryText() {
      if (!this.result) return '';
      return {
        高危: '这张截图很像诈骗，千万别按对方说的操作，也不要转账！',
        可疑: '有诈骗的典型特征，请先停下来，找家人或社区核实。',
        低风险: '有少量可疑用语，建议先核实一下，不要急着转账。',
        未见明显诈骗特征: '没有发现常见的诈骗关键词，但涉及转账仍要多留个心眼。'
      }[this.result.level] || '';
    },
    scorePct() {
      const n = Number(this.result && this.result.score);
      if (!n && n !== 0) return 0;
      return Math.max(0, Math.min(100, n));
    },
    speakText() {
      if (!this.result) return '';
      const list = (this.result.advice || []).join('。');
      return `识别结果：${this.result.level}。${this.summaryText}${list ? '建议：' + list : ''}`;
    }
  },
  methods: {
    pick() {
      if (this.$refs.file) this.$refs.file.click();
    },
    onFile(e) {
      const f = e.target.files && e.target.files[0];
      e.target.value = '';
      if (!f) return;
      if (!/^image\//.test(f.type)) {
        this.errorText = '请选择图片文件（JPG、PNG 等）';
        return;
      }
      if (f.size > 6 * 1024 * 1024) {
        this.errorText = '图片太大了，请换一张小于 6MB 的截图';
        return;
      }
      const reader = new FileReader();
      reader.onload = () => {
        this.preview = String(reader.result || '');
        this.imageBase64 = this.preview;
        this.manualText = '';
        this.errorText = '';
        this.scan();
      };
      reader.readAsDataURL(f);
    },
    loadSample() {
      this.preview = '';
      this.imageBase64 = '';
      this.result = null;
      this.errorText = '';
      this.manualText = '【紧急通知】您的银行账户涉嫌洗钱，请配合公安机关调查。请立即将资金转入安全账户，否则冻结账户并通缉。点击链接 http://safe-check.example 下载办案软件，验证码 123456 请勿外泄。';
    },
    clearAll() {
      this.preview = '';
      this.imageBase64 = '';
      this.manualText = '';
      this.result = null;
      this.errorText = '';
    },
    async scan() {
      const text = this.manualText.trim();
      if (!text && !this.imageBase64) {
        this.errorText = '请先上传截图，或粘贴可疑内容';
        return;
      }
      this.busy = true;
      this.errorText = '';
      try {
        const body = text ? { text } : { imageBase64: this.imageBase64 };
        const res = await api.post('/fraud/scan', body);
        this.result = res.data || null;
      } catch (err) {
        this.result = null;
        this.errorText = err.message || '识别失败，请稍后再试';
      } finally {
        this.busy = false;
      }
    }
  }
};
</script>

<style scoped>
.fraud-page { width: 100%; max-width: min(1440px, 96vw); margin: 0 auto; }

/* 顶部主视觉：图二的红色渐变与蓝色盾牌 */
.hero { display: flex; align-items: center; justify-content: space-between; gap: 24px; padding: 26px 32px; border-radius: 18px; background: linear-gradient(120deg, #aa201a 0%, #cc2d23 50%, #e65a38 100%); box-shadow: 0 9px 24px rgba(170, 40, 30, 0.2); color: #fff; }
.hero-copy { position: relative; z-index: 1; }
.hero-kicker { display: inline-block; padding: 4px 10px; border-radius: 6px; background: rgba(255, 255, 255, 0.14); color: rgba(255, 255, 255, 0.94); font-size: 12px; letter-spacing: 1px; }
.hero h1 { margin: 10px 0 7px; color: #fff; font-size: 32px; line-height: 1.25; letter-spacing: 1px; }
.hero p { margin: 0; max-width: 640px; color: rgba(255, 255, 255, 0.9); font-size: 15px; line-height: 1.7; }
.hero-tags { display: flex; gap: 9px; flex-wrap: wrap; margin-top: 14px; }
.hero-tags span { padding: 4px 10px; border: 1px solid rgba(255, 255, 255, 0.32); border-radius: 999px; background: rgba(255, 255, 255, 0.08); color: #fff; font-size: 12px; }
.hero-visual { flex: 0 0 100px; width: 100px; height: 110px; display: flex; align-items: center; justify-content: center; margin-right: 10px; }
.hero-shield { width: 86px; height: 98px; filter: drop-shadow(0 9px 8px rgba(44, 74, 125, 0.22)); }

/* 两栏拉伸到同一高度，左侧上传区吸收剩余空间，与右侧三步卡底部对齐 */
.layout { display: grid; grid-template-columns: minmax(0, 1.85fr) minmax(270px, 1fr); gap: 16px; margin-top: 16px; align-items: stretch; }
.col-main, .col-side { display: flex; flex-direction: column; gap: 14px; min-width: 0; }

/* 识别卡片 */
.scan-card { flex: 1 1 auto; display: flex; flex-direction: column; padding: 20px 22px 22px; border: 1px solid #eee6df; border-radius: 16px; background: #fff; box-shadow: 0 5px 18px rgba(120, 60, 40, 0.06); }
.card-head { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 14px; }
.card-head h2 { margin: 0; color: #332b27; font-size: 20px; }
.card-hint { color: #9b8e85; font-size: 13px; }

.upload-area { flex: 1 1 auto; min-height: 200px; display: flex; align-items: center; justify-content: center; overflow: hidden; border: 1.5px dashed #e6d8ca; border-radius: 12px; background: #fffaf5; cursor: pointer; transition: border-color 0.2s, background 0.2s; }
.upload-area:hover { border-color: #b86150; background: #fff9f6; }
.preview { display: block; max-width: 100%; max-height: 340px; }
.upload-hint { display: flex; flex-direction: column; align-items: center; gap: 7px; padding: 24px; color: #94877e; text-align: center; }
.upload-hint .plus { width: 44px; height: 44px; display: grid; place-items: center; margin-bottom: 5px; border-radius: 50%; background: linear-gradient(135deg, #c87562, #a84e40); box-shadow: 0 5px 12px rgba(168, 78, 64, 0.18); color: #fff; font-size: 27px; font-weight: 300; }
.upload-hint strong { color: #453a35; font-size: 18px; }
.upload-hint span { font-size: 13px; }

.or-line { display: flex; align-items: center; gap: 12px; margin: 16px 0 12px; color: #a3968e; font-size: 12.5px; }
.or-line::before, .or-line::after { content: ""; flex: 1; height: 1px; background: #eee8e3; }

.manual-input { width: 100%; min-height: 96px; box-sizing: border-box; padding: 13px 15px; border: 1px solid #e9dfd4; border-radius: 11px; background: #fffdfa; color: #443b37; font-family: inherit; font-size: 15px; line-height: 1.7; resize: vertical; transition: border-color 0.2s, box-shadow 0.2s; }
.manual-input::placeholder { color: #b2a69e; }
.manual-input:focus { outline: none; border-color: #bd7564; box-shadow: 0 0 0 3px rgba(189, 117, 100, 0.08); }

.actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 16px; }
.btn { cursor: pointer; font-family: inherit; transition: transform 0.15s, box-shadow 0.2s, border-color 0.2s, color 0.2s; }
.main-btn { padding: 12px 24px; border: none; border-radius: 10px; background: linear-gradient(135deg, #d9362b, #b9241b); box-shadow: 0 5px 13px rgba(194, 42, 34, 0.2); color: #fff; font-size: 16px; font-weight: 700; }
.main-btn:hover:not(:disabled) { transform: translateY(-1px); box-shadow: 0 7px 16px rgba(168, 77, 62, 0.24); }
.main-btn:disabled { background: #d9b3b0; box-shadow: none; cursor: not-allowed; }
.plain { padding: 11px 18px; border: 1px solid #e2ebe5; border-radius: 10px; background: #f4f8f5; color: #376a5c; font-size: 14px; }
.plain:hover { border-color: #b86150; color: #a84e40; }
.demo-note { margin-left: auto; color: #a09289; font-size: 12px; }
.error-tip { margin: 14px 0 0; color: #b64f42; font-size: 14px; }

/* 结果卡片 */
.result-card { background: #fff; border-radius: 20px; padding: 22px 24px; border-left: 8px solid #999; box-shadow: 0 6px 20px rgba(120, 60, 40, 0.07); }
.lv-danger { border-left-color: #c22a22; background: #fff8f7; }
.lv-warn { border-left-color: #e0a03a; background: #fffbf2; }
.lv-info { border-left-color: #4a8bd1; background: #f7fbff; }
.lv-ok { border-left-color: #3f9d63; background: #f7fdf9; }

.result-head { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.level-badge { font-size: 26px; font-weight: 800; color: #c22a22; }
.score-pill { font-size: 14px; color: #6f6459; background: #f2ece3; padding: 5px 12px; border-radius: 999px; }
.source { font-size: 13px; color: #9b8f80; }

.meter { height: 8px; margin: 14px 0 12px; border-radius: 999px; background: #efe6db; overflow: hidden; }
.meter i { display: block; height: 100%; border-radius: 999px; background: linear-gradient(90deg, #f0b429, #e8531f); transition: width 0.7s ease; }
.lv-danger .meter i { background: linear-gradient(90deg, #f0764a, #b3221a); }
.lv-ok .meter i { background: linear-gradient(90deg, #8fd0a2, #3f9d63); }
.lv-info .meter i { background: linear-gradient(90deg, #8fbde8, #4a8bd1); }

.verdict { margin: 0 0 6px; font-size: 19px; line-height: 1.65; color: #33272a; }

.chips { display: flex; gap: 8px; flex-wrap: wrap; margin: 14px 0 0; }
.chip { font-size: 15px; color: #c22a22; background: #fdecea; border: 1px solid #f3c6c2; padding: 5px 12px; border-radius: 999px; }

.advice h3 { margin: 18px 0 10px; font-size: 18px; color: #33272a; }
.advice ol { margin: 0; padding: 0; list-style: none; counter-reset: adv; display: flex; flex-direction: column; gap: 10px; }
.advice li { counter-increment: adv; position: relative; padding-left: 34px; font-size: 17px; line-height: 1.7; color: #4a4238; }
.advice li::before { content: counter(adv); position: absolute; left: 0; top: 3px; width: 22px; height: 22px; display: grid; place-items: center; border-radius: 50%; background: #fdecea; color: #c22a22; font-size: 13px; font-weight: 800; }

.recognized { margin-top: 14px; font-size: 15px; color: #7a6f63; }
.recognized summary { cursor: pointer; }
.recognized pre { white-space: pre-wrap; background: #faf7f2; padding: 12px 14px; border-radius: 12px; font-size: 14px; color: #4a4238; }

.result-foot { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; margin-top: 18px; padding-top: 14px; border-top: 1px solid #f1ebe2; }
.disclaimer { flex: 1; min-width: 220px; font-size: 14px; color: #9b8f80; }

/* 侧栏 */
.race-entry { display: block; padding: 18px 20px 20px; border: 1px solid #f4d7c1; border-radius: 16px; background: linear-gradient(150deg, #fff4e9, #ffe7d3); text-decoration: none; transition: transform 0.2s, box-shadow 0.2s; }
.race-entry:hover { transform: translateY(-2px); box-shadow: 0 10px 22px rgba(200, 100, 40, 0.14); }
.race-new { display: inline-block; padding: 2px 8px; border-radius: 5px; background: #c22a22; color: #fff; font-size: 11px; }
.race-entry strong { display: block; margin-top: 9px; color: #b3221a; font-size: 20px; }
.race-entry p { margin: 8px 0 14px; color: #8a6a55; font-size: 14px; line-height: 1.65; }
.race-go { display: flex; align-items: center; justify-content: center; gap: 8px; padding: 11px 14px; border-radius: 10px; background: #c22a22; color: #fff; font-size: 16px; font-weight: 750; transition: background 0.2s; }
.race-go b { font-size: 17px; font-weight: 500; }
.race-entry:hover .race-go { background: #aa201a; }

.hot-card { padding: 18px 20px; border: 1px solid #f1e3d6; border-radius: 16px; background: linear-gradient(150deg, #fffaf4, #f8ecdf); }
.hot-label { color: #8c7d74; font-size: 12px; letter-spacing: 1px; }
.hot-num { display: block; margin: 8px 0 10px; color: #c22a22; font-size: 40px; font-weight: 800; line-height: 1; letter-spacing: 2px; }
.hot-card p { margin: 0 0 14px; color: #76675d; font-size: 14px; line-height: 1.7; }
.hot-foot { display: flex; align-items: center; justify-content: space-between; padding-top: 10px; border-top: 1px dashed #eadbca; color: #8a7b72; font-size: 13px; }
.hot-foot b { color: #40342e; font-size: 17px; }

.steps-card { flex: 1 1 auto; padding: 18px 20px; border: 1px solid #eee5dc; border-radius: 16px; background: #fff; box-shadow: 0 4px 16px rgba(120, 60, 40, 0.05); }
.steps-card h3 { margin: 0 0 16px; color: #332b27; font-size: 18px; }
.steps-card ol { display: flex; flex-direction: column; gap: 14px; margin: 0; padding: 0; list-style: none; }
.steps-card li { display: flex; gap: 11px; align-items: center; }
.steps-card b { flex: 0 0 auto; width: 26px; height: 26px; display: grid; place-items: center; border-radius: 6px; background: #f8e7e3; color: #b45b4b; font-size: 13px; }
.steps-card li:nth-child(2) b { background: #fbf0dc; color: #b7893e; }
.steps-card li:nth-child(3) b { background: #e5f2ed; color: #518d77; }
.steps-card span { color: #655850; font-size: 14px; line-height: 1.65; }

/* 防诈小课堂 */
.edu { margin-top: 16px; padding: 20px 22px 22px; border: 1px solid #f0e7de; border-radius: 16px; background: #fff; box-shadow: 0 4px 16px rgba(120, 60, 40, 0.05); }
.edu-head { display: flex; align-items: baseline; gap: 12px; flex-wrap: wrap; margin-bottom: 16px; }
.edu-head h2 { margin: 0; color: #332b27; font-size: 22px; }
.edu-head span { color: #8d7f76; font-size: 13px; }
.edu-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.tip-card { position: relative; min-height: 108px; padding: 16px 18px; border: 1px solid #f0e2d3; border-radius: 10px; background: #fff9f2; transition: transform 0.2s, box-shadow 0.2s, border-color 0.2s; }
.tip-card:hover { transform: translateY(-2px); border-color: #e8d3bd; box-shadow: 0 7px 16px rgba(120, 60, 40, 0.07); }
.tip-no { position: absolute; top: 13px; right: 15px; color: #edc9a7; font-size: 22px; font-weight: 800; line-height: 1; }
.tip-card h3 { margin: 0 0 8px; padding-right: 30px; color: #b54b40; font-size: 16px; }
.tip-card p { margin: 0; color: #6f6259; font-size: 13.5px; line-height: 1.75; }

@media (max-width: 1000px) {
  .layout { grid-template-columns: 1fr; }
  .hero { padding: 24px; }
  .hero h1 { font-size: 29px; }
  .hero-visual { flex-basis: 90px; width: 90px; height: 100px; margin-right: 0; transform: scale(0.88); }
  .hot-num { font-size: 38px; }
}
@media (max-width: 760px) {
  .edu-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .hero-visual { display: none; }
  .demo-note { flex-basis: 100%; margin-left: 0; }
}
@media (max-width: 520px) {
  .fraud-page { max-width: 96vw; }
  .hero, .scan-card, .edu { padding: 18px; }
  .edu-grid { grid-template-columns: 1fr; }
  .card-hint { flex-basis: 100%; }
}

.elder-mode .fraud-page { max-width: min(1440px, 96vw); }
.elder-mode .hero h1 { font-size: 38px; }
.elder-mode .hero p { font-size: 19px; }
.elder-mode .hero-tags span, .elder-mode .card-hint { font-size: 16px; }
.elder-mode .upload-hint strong { font-size: 22px; }
.elder-mode .upload-hint span, .elder-mode .or-line { font-size: 16px; }
.elder-mode .manual-input { font-size: 19px; }
.elder-mode .race-entry p, .elder-mode .hot-card p, .elder-mode .steps-card span { font-size: 17px; }
.elder-mode .tip-card h3 { font-size: 19px; }
.elder-mode .tip-card p { font-size: 17px; }
</style>
