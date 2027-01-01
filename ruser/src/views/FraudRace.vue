<template>
  <div class="race-page">
    <!-- 开始页 -->
    <section v-if="stage === 'start'" class="race-card start-card">
      <span class="race-kicker">反诈大闯关</span>
      <h1>判断对错 · 森林运动会</h1>
      <p class="race-sub">你（小虎队）对战「反诈小卫士」（小猴队），边赛跑边学防骗知识</p>
      <ul class="rules">
        <li>每局 <b>10 道</b>反诈判断题，双方同时作答。</li>
        <li>答对 <b>向前跑一格</b>，答错 <b>被雷劈中原地减速</b>，跑道共 <b>8 格</b>。</li>
        <li>每题限时 <b>15 秒</b>，超时未作答则原地不动。</li>
        <li>先跑到终点者获胜；10 题跑完仍未到终点，<b>步数领先者获胜</b>。</li>
        <li>成绩自动保存，登上首页「反诈擂主榜」。</li>
      </ul>
      <button class="pk-start" @click="start">开始 PK</button>
      <router-link to="/fraud" class="back-link">← 返回反诈防骗</router-link>

      <div v-if="board.length" class="board">
        <h3>反诈擂主榜</h3>
        <div v-for="(r, i) in board.slice(0, 5)" :key="r.username" class="board-row">
          <span class="rank" :class="'r' + (i + 1)">{{ i + 1 }}</span>
          <span class="board-name">{{ r.username }}</span>
          <span class="board-meta">{{ r.wins }} 胜 · 最佳 {{ r.bestScore }}/10</span>
        </div>
      </div>
    </section>

    <!-- 对战页 -->
    <section v-else-if="stage === 'play'" class="play-wrap">
      <ForestRaceBoard
        :index="index + 1"
        :total="TOTAL"
        :question="current.q"
        :my-score="myScore"
        :ai-score="aiScore"
        :my-steps="mySteps"
        :ai-steps="aiSteps"
        :my-state="myState"
        :ai-state="aiState"
        :time-left="timeLeft"
        :time-total="timeTotal"
        :paused="paused"
        @pause="togglePause"
      />

      <div class="answer-bar">
        <span class="answer-status" :class="{ ok: reveal && myCorrect, no: reveal && !myCorrect }">
          <template v-if="myAnswer === null">请选择 对 或 错</template>
          <template v-else-if="myAnswer === 'timeout'">时间到，未作答</template>
          <template v-else-if="!reveal">已作答，等待对手…</template>
          <template v-else>{{ myCorrect ? '答对，前进一格！' : '答错，被雷劈！' }}</template>
        </span>
        <div class="answer-btns">
          <button class="big-round yes" :class="{ chosen: myAnswer === true }" :disabled="myAnswer !== null || paused" @click="answer(true)">✓<small>对</small></button>
          <button class="big-round no" :class="{ chosen: myAnswer === false }" :disabled="myAnswer !== null || paused" @click="answer(false)">✗<small>错</small></button>
        </div>
        <span class="answer-status ai">
          <template v-if="aiAnswer === null">反诈小卫士思考中…</template>
          <template v-else-if="!reveal">反诈小卫士已作答</template>
          <template v-else>{{ aiCorrect ? '对手答对，前进一格！' : '对手答错，被雷劈！' }}</template>
        </span>
      </div>

      <div v-if="reveal" class="reveal" :class="myCorrect ? 'good' : 'bad'">
        <strong>{{ myAnswer === 'timeout' ? '时间到，未作答，原地不动！' : (myCorrect ? '回答正确，前进一格！' : '答错了，原地减速！') }}</strong>
        <span>正确答案：{{ current.answer ? '对' : '错' }}。{{ current.why }}</span>
        <span class="reveal-ai">对手{{ aiCorrect ? '答对，前进一格' : '答错，原地减速' }}</span>
      </div>
    </section>

    <!-- 结果页 -->
    <section v-else class="race-card over-card" :class="{ celebrating: result === '胜' }">
      <div v-if="result === '胜'" class="confetti" aria-hidden="true">
        <i v-for="(p, i) in confetti" :key="i" :style="p"></i>
      </div>
      <div class="over-banner" :class="resultClass">{{ resultText }}</div>
      <p class="over-score">我 {{ myScore }} 题答对 · {{ mySteps }} 格 ｜ 对手 {{ aiScore }} 题答对 · {{ aiSteps }} 格</p>
      <p class="over-save">{{ saveMsg }}</p>
      <div class="over-actions">
        <button class="pk-start" @click="start">再来一局</button>
        <router-link to="/fraud" class="back-link">返回反诈防骗</router-link>
      </div>

      <div v-if="board.length" class="board">
        <h3>反诈擂主榜</h3>
        <div v-for="(r, i) in board.slice(0, 5)" :key="r.username" class="board-row">
          <span class="rank" :class="'r' + (i + 1)">{{ i + 1 }}</span>
          <span class="board-name">{{ r.username }}</span>
          <span class="board-meta">{{ r.wins }} 胜 · 最佳 {{ r.bestScore }}/10</span>
        </div>
      </div>
    </section>
  </div>
</template>

<script>
import api from '../api';
import ForestRaceBoard from '../components/ForestRaceBoard.vue';

const TOTAL = 10;
const TRACK = 8;
const LIMIT = 15;

const BANK = [
  { q: '自称“公安局”打来电话，说你涉嫌洗钱，要求把钱转到“安全账户”配合调查，应该照做。', answer: false, why: '公检法不会电话办案，更没有“安全账户”。' },
  { q: '收到中奖短信，要先交“保证金”才能领奖，应该拒绝。', answer: true, why: '先交钱才能领的奖，都是骗局。' },
  { q: '客服说快递丢失要双倍赔偿，让你下载软件并共享屏幕，可以照做。', answer: false, why: '共享屏幕等于把银行卡密码交给骗子。' },
  { q: '刷单兼职要求先垫付资金做任务、完成后返利，属于诈骗。', answer: true, why: '刷单本身就是违法，垫付资金有去无回。' },
  { q: '陌生网友推荐“稳赚不赔”的理财平台，可以先小额试试。', answer: false, why: '前期小额返利是诱饵，大额投入后无法提现。' },
  { q: '验证码可以告诉客服，反正是官方号码发来的。', answer: false, why: '验证码就是钱的钥匙，任何人索要都是诈骗。' },
  { q: '孩子用新号码发短信说手机坏了，让你转账交培训费，应先打电话核实。', answer: true, why: '冒充熟人是常见手法，务必电话或当面确认。' },
  { q: '96110 来电是反诈专线，应该接听。', answer: true, why: '96110 是公安机关反诈预警专线。' },
  { q: '网上购物退款，需要先在贷款平台借款“验资”。', answer: false, why: '退款不需要贷款，借款验资就是诈骗。' },
  { q: '免费领保健品但要先交“个人所得税”，是常见骗局。', answer: true, why: '免费礼品加收费名目，目的是骗钱。' },
  { q: '只要对方能说出你的姓名和身份证号，就可以相信他是公检法人员。', answer: false, why: '个人信息可能已泄露，不能作为身份凭证。' },
  { q: '陌生人发来的链接不要点，先通过官方渠道核实。', answer: true, why: '陌生链接可能藏木马或钓鱼页面。' },
  { q: '投资理财群里很多人都在晒收益截图，说明平台可靠。', answer: false, why: '群里的“群友”大多是骗子扮演的托。' },
  { q: '所谓“养老项目”承诺高额返利、保本保息，很可能涉嫌非法集资。', answer: true, why: '高息保本违背常识，瞄准的是养老钱。' },
  { q: '银行工作人员会打电话索要银行卡密码。', answer: false, why: '银行不会索要密码和验证码。' },
  { q: '遇到可疑转账要求，先和家人商量或拨打 96110 咨询。', answer: true, why: '转账前停一停、问一问，能避开大多数骗局。' },
  { q: '网络上的“军官”“成功人士”带你投资，属于典型“杀猪盘”。', answer: true, why: '先培养感情再诱导投资，是杀猪盘套路。' },
  { q: '只要 App 在应用商店能下载，就不可能是诈骗软件。', answer: false, why: '诈骗 App 也可能上架，要看开发者和权限。' },
  { q: '骗子可能冒充熟人，通过 AI 换脸视频借钱。', answer: true, why: '眼见不一定为实，涉及转账要多方核实。' },
  { q: '个人信息、银行卡号、密码都不能随便告诉陌生人。', answer: true, why: '守好个人信息是防骗第一步。' }
];

export default {
  components: { ForestRaceBoard },
  data() {
    return {
      TOTAL,
      TRACK,
      stage: 'start',
      list: [],
      index: 0,
      myScore: 0,
      aiScore: 0,
      mySteps: 0,
      aiSteps: 0,
      myAnswer: null,
      aiAnswer: null,
      reveal: false,
      settling: false,
      paused: false,
      timeLeft: LIMIT,
      timeTotal: LIMIT,
      tickTimer: null,
      result: '',
      saveMsg: '',
      board: [],
      timers: []
    };
  },
  computed: {
    current() {
      return this.list[this.index] || { q: '', answer: true, why: '' };
    },
    myCorrect() {
      return this.myAnswer === this.current.answer;
    },
    aiCorrect() {
      return this.aiAnswer === this.current.answer;
    },
    myState() {
      if (!this.reveal) return 'idle';
      if (this.myAnswer === 'timeout') return 'idle';
      return this.myCorrect ? 'run' : 'zap';
    },
    aiState() {
      if (!this.reveal) return 'idle';
      return this.aiCorrect ? 'run' : 'zap';
    },
    confetti() {
      const colors = ['#f6c445', '#e8531f', '#4a8bd1', '#63a832', '#d43a30', '#8e6ad6'];
      return Array.from({ length: 46 }, (_, i) => ({
        left: Math.random() * 100 + '%',
        width: 7 + Math.random() * 8 + 'px',
        height: 5 + Math.random() * 6 + 'px',
        background: colors[i % colors.length],
        animationDelay: (Math.random() * 2.4).toFixed(2) + 's',
        animationDuration: (2.6 + Math.random() * 1.8).toFixed(2) + 's'
      }));
    },
    resultText() {
      if (this.result === '胜') return '🏆 恭喜，你赢了！';
      if (this.result === '负') return '惜败，再学一招再战！';
      return '平局，势均力敌！';
    },
    resultClass() {
      if (this.result === '胜') return 'win';
      if (this.result === '负') return 'lose';
      return 'draw';
    }
  },
  mounted() {
    this.loadBoard();
  },
  beforeUnmount() {
    this.clearTimers();
  },
  methods: {
    clearTimers() {
      this.timers.forEach((t) => clearTimeout(t));
      this.timers = [];
      this.stopTimer();
    },
    later(fn, ms) {
      this.timers.push(setTimeout(fn, ms));
    },
    stopTimer() {
      if (this.tickTimer) {
        clearInterval(this.tickTimer);
        this.tickTimer = null;
      }
    },
    startTimer(reset) {
      this.stopTimer();
      if (reset) this.timeLeft = this.timeTotal;
      if (this.timeLeft <= 0) return;
      this.tickTimer = setInterval(() => {
        if (this.paused) return;
        this.timeLeft -= 1;
        if (this.timeLeft <= 0) {
          this.timeLeft = 0;
          this.timeUp();
        }
      }, 1000);
    },
    timeUp() {
      this.stopTimer();
      if (this.reveal || this.myAnswer !== null) return;
      this.myAnswer = 'timeout';
      if (this.aiAnswer !== null) this.settle();
    },
    async loadBoard() {
      try {
        const r = await api.get('/fraud/race');
        this.board = r.data || [];
      } catch (e) {
        this.board = [];
      }
    },
    start() {
      this.clearTimers();
      this.list = [...BANK].sort(() => Math.random() - 0.5).slice(0, TOTAL);
      this.index = 0;
      this.myScore = 0;
      this.aiScore = 0;
      this.mySteps = 0;
      this.aiSteps = 0;
      this.result = '';
      this.saveMsg = '';
      this.paused = false;
      this.timeLeft = this.timeTotal;
      this.stage = 'play';
      this.nextQuestion();
    },
    nextQuestion() {
      this.myAnswer = null;
      this.aiAnswer = null;
      this.reveal = false;
      this.settling = false;
      this.startTimer(true);
      this.schedAi();
    },
    schedAi() {
      const delay = 1500 + Math.random() * 2500;
      this.later(() => {
        if (this.stage !== 'play' || this.aiAnswer !== null) return;
        const correct = Math.random() < 0.68;
        this.aiAnswer = correct ? this.current.answer : !this.current.answer;
        if (this.myAnswer !== null) {
          this.settle();
        }
      }, delay);
    },
    answer(v) {
      if (this.myAnswer !== null || this.reveal || this.paused) return;
      this.myAnswer = v;
      if (this.aiAnswer !== null) {
        this.settle();
      }
    },
    togglePause() {
      if (this.reveal) return;
      this.paused = !this.paused;
      if (this.paused) {
        this.clearTimers();
      } else {
        if (this.aiAnswer === null) this.schedAi();
        this.startTimer(false);
      }
    },
    settle() {
      if (this.settling) return;
      this.settling = true;
      this.stopTimer();
      this.reveal = true;
      if (this.myCorrect) {
        this.myScore += 1;
        this.mySteps = Math.min(TRACK, this.mySteps + 1);
      }
      if (this.aiCorrect) {
        this.aiScore += 1;
        this.aiSteps = Math.min(TRACK, this.aiSteps + 1);
      }
      this.later(() => {
        if (this.mySteps >= TRACK || this.aiSteps >= TRACK || this.index >= TOTAL - 1) {
          this.finish();
        } else {
          this.index += 1;
          this.nextQuestion();
        }
      }, 1700);
    },
    async finish() {
      this.clearTimers();
      this.result = this.mySteps > this.aiSteps ? '胜' : (this.mySteps < this.aiSteps ? '负' : '平');
      this.stage = 'over';
      try {
        await api.post('/fraud/race', {
          score: this.myScore,
          opponentScore: this.aiScore,
          steps: this.mySteps,
          result: this.result
        });
        this.saveMsg = '成绩已保存，擂主榜已更新。';
      } catch (e) {
        this.saveMsg = '成绩保存失败：' + (e.message || '网络异常') + '（如刚更新后端，请重启 Tomcat）';
      }
      this.loadBoard();
    }
  }
};
</script>

<style scoped>
.race-page { max-width: min(1440px, 97vw); margin: 0 auto; }
.race-card { background: #fff; border-radius: 20px; padding: 30px 34px; box-shadow: 0 8px 26px rgba(90, 40, 30, 0.08); }

.race-kicker { font-size: 14px; font-weight: 700; color: #c22a22; letter-spacing: 3px; }
.start-card h1 { margin: 8px 0 6px; font-size: 30px; color: #33272a; }
.race-sub { margin: 0 0 18px; font-size: 16px; color: #8a7a70; }
.rules { margin: 0 0 22px; padding: 16px 18px 16px 34px; background: #fdf6f2; border-radius: 12px; font-size: 16.5px; line-height: 2; color: #5a4a42; }
.rules b { color: #c22a22; }

.pk-start { display: inline-block; padding: 16px 52px; font-size: 22px; font-weight: 800; color: #fff; background: linear-gradient(135deg, #d43a30, #b3221a); border: none; border-radius: 999px; cursor: pointer; box-shadow: 0 8px 20px rgba(194, 42, 34, 0.28); }
.pk-start:hover { transform: translateY(-1px); }
.back-link { display: inline-block; margin-left: 18px; font-size: 15px; color: #8a7a70; text-decoration: none; }
.back-link:hover { color: #c22a22; }

.board { margin-top: 24px; border-top: 1px solid #f3e9e2; padding-top: 16px; }
.board h3 { margin: 0 0 10px; font-size: 18px; color: #33272a; }
.board-row { display: flex; align-items: center; gap: 12px; padding: 9px 0; border-bottom: 1px dashed #f3e9e2; font-size: 15px; }
.board-row:last-child { border-bottom: 0; }
.rank { flex: 0 0 auto; width: 26px; height: 26px; display: grid; place-items: center; border-radius: 50%; background: #f1ece8; color: #8a7a70; font-size: 13px; font-weight: 800; }
.rank.r1 { background: #f6c445; color: #6b4a05; }
.rank.r2 { background: #d7dee6; color: #4a5a68; }
.rank.r3 { background: #e8b98d; color: #6e4218; }
.board-name { flex: 1; font-weight: 700; color: #3a2f2a; }
.board-meta { color: #8a7a70; font-size: 14px; }

/* 作答条：森林跑道下方的判断按钮 */
.answer-bar { display: flex; align-items: center; justify-content: center; gap: 20px; margin-top: 20px; padding: 18px 24px; background: #fff; border-radius: 18px; box-shadow: 0 8px 22px rgba(90, 40, 30, 0.08); flex-wrap: wrap; }
.answer-status { flex: 1 1 210px; min-width: 190px; text-align: center; font-size: 19px; font-weight: 700; color: #5a4a42; }
.answer-status.ok { color: #1f7a4c; }
.answer-status.no { color: #b2503c; }
.answer-status.ai { color: #3460a0; }
.answer-btns { display: flex; gap: 26px; }
.big-round { width: 104px; height: 104px; border-radius: 50%; border: 5px solid rgba(255, 255, 255, 0.72); color: #fff; font-size: 48px; font-weight: 800; line-height: 1; cursor: pointer; display: flex; flex-direction: column; align-items: center; justify-content: center; box-shadow: 0 6px 0 rgba(0, 0, 0, 0.12), 0 8px 20px rgba(0, 0, 0, 0.15); transition: transform 0.12s; }
.big-round small { font-size: 15px; font-weight: 700; margin-top: 2px; }
.big-round.yes { background: linear-gradient(160deg, #8fd455, #63a832); }
.big-round.no { background: linear-gradient(160deg, #c97a5f, #a4513a); }
.big-round:not(:disabled):hover { transform: translateY(-2px); }
.big-round:not(:disabled):active { transform: translateY(3px); box-shadow: 0 2px 0 rgba(0, 0, 0, 0.12); }
.big-round:disabled { cursor: default; opacity: 0.75; }
.big-round.chosen { opacity: 1; box-shadow: 0 0 0 5px #fff, 0 0 22px rgba(194, 42, 34, 0.35); }

@media (max-width: 900px) {
  .answer-btns { gap: 16px; }
  .big-round { width: 82px; height: 82px; font-size: 36px; }
}

.reveal { margin-top: 16px; padding: 14px 18px; border-radius: 12px; display: flex; flex-direction: column; gap: 6px; font-size: 16px; line-height: 1.6; animation: pop 0.3s ease; }
@keyframes pop { from { transform: scale(0.96); opacity: 0.4; } to { transform: scale(1); opacity: 1; } }
.reveal.good { background: #e9f7ef; color: #226644; }
.reveal.bad { background: #fdf1e2; color: #8a5a12; }
.reveal strong { font-size: 18px; }
.reveal-ai { font-size: 14px; opacity: 0.85; }

.over-card { text-align: center; position: relative; overflow: hidden; }
.over-banner { display: inline-block; padding: 14px 40px; border-radius: 999px; font-size: 26px; font-weight: 800; }
.over-banner.win { background: #e9f7ef; color: #226644; animation: winPop 0.8s cubic-bezier(0.2, 1.5, 0.4, 1) both, winGlow 1.8s ease-in-out 0.8s infinite; }
.over-banner.lose { background: #fdeceb; color: #b24039; }
.over-banner.draw { background: #e8f0fb; color: #2a63a8; }

@keyframes winPop {
  0% { transform: scale(0.3) rotate(-8deg); opacity: 0; }
  60% { transform: scale(1.14) rotate(2deg); opacity: 1; }
  80% { transform: scale(0.97); }
  100% { transform: scale(1); }
}
@keyframes winGlow {
  0%, 100% { box-shadow: 0 0 0 0 rgba(246, 196, 69, 0); }
  50% { box-shadow: 0 0 0 16px rgba(246, 196, 69, 0.35); }
}

.confetti { position: absolute; inset: 0; z-index: 1; pointer-events: none; }
.confetti i { position: absolute; top: -18px; border-radius: 2px; animation-name: confettiFall; animation-timing-function: linear; animation-iteration-count: infinite; }
@keyframes confettiFall {
  0% { transform: translateY(0) rotate(0deg); opacity: 0; }
  12% { opacity: 1; }
  100% { transform: translateY(920px) rotate(620deg); opacity: 0; }
}
.over-card > .over-banner,
.over-card > .over-score,
.over-card > .over-save,
.over-card > .over-actions,
.over-card > .board { position: relative; z-index: 2; }
.over-score { margin: 18px 0 6px; font-size: 18px; color: #3a2f2a; }
.over-save { margin: 0 0 20px; font-size: 14px; color: #8a7a70; }
.over-actions .back-link { margin-left: 20px; }
.over-card .board { text-align: left; }
</style>
