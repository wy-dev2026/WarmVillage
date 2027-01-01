<template>
  <div class="fr-board" :class="{ 'is-paused': paused }">
    <div class="fr-topbar">
      <div class="fr-toprow">
        <span class="fr-pill">第 {{ index }} / {{ total }} 题</span>
        <span class="fr-spacer"></span>
        <span class="fr-timer" :class="{ warn: timeLeft <= 5 }">⏱ {{ timeLeft }}s</span>
        <button class="fr-pause" :title="paused ? '继续' : '暂停'" @click="$emit('pause')">{{ paused ? '▶' : '⏸' }}</button>
      </div>
      <div class="fr-question-box">
        <span class="fr-q-tag">
          <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="m4 20 4.2-1 10.4-10.4a2 2 0 0 0 0-2.8l-.4-.4a2 2 0 0 0-2.8 0L5 15.8 4 20Z" />
            <path d="m13.5 6.5 4 4" />
          </svg>
          判断题 · 请选择对错
        </span>
        <span class="fr-q">{{ question }}</span>
        <span class="fr-q-hint">—— 想一想，再作答 ——</span>
      </div>
    </div>
    <div class="timer-bar"><i :style="{ width: timePct + '%' }" :class="{ warn: timeLeft <= 5 }"></i></div>

    <div class="fr-stage">
      <!-- 左侧观众 -->
      <div class="fr-side">
        <img class="crowd-img" :src="crowdLeft" alt="" />
      </div>

      <!-- 跑道 -->
      <div class="fr-track">
        <div class="grasslines"></div>
        <div class="finish"><span class="finish-txt">🏁 终点</span></div>
        <div class="lane"></div>
        <div class="speed s1"></div>
        <div class="speed s2"></div>

        <div class="hud">
          <span class="hud-tag me">🦁 我 {{ myScore }} 分</span>
          <span class="hud-tag ai">🐵 反诈小卫士 {{ aiScore }} 分</span>
        </div>

        <!-- 小虎（我）：top 越小越靠前 -->
        <div class="runner tiger" :class="[myState]" :style="{ top: myTop + '%' }">
          <span class="nameTag me">我 · 小虎队</span>
          <div class="frame a"><img :src="tiger1" alt="小虎" /></div>
          <div class="frame b"><img :src="tiger2" alt="小虎" /></div>
          <svg class="storm" viewBox="0 0 100 82">
            <ellipse cx="38" cy="20" rx="20" ry="13" fill="#5a6472" />
            <ellipse cx="62" cy="18" rx="18" ry="12" fill="#6b7686" />
            <ellipse cx="50" cy="26" rx="26" ry="11" fill="#4c5563" />
            <polygon class="bolt" points="54,34 36,58 47,58 40,80 66,50 53,50 62,34" fill="#ffdf3e" stroke="#f5a623" stroke-width="2" />
          </svg>
          <span class="dust">💨</span>
        </div>

        <!-- 小猴（AI） -->
        <div class="runner monkey" :class="[aiState]" :style="{ top: aiTop + '%' }">
          <span class="nameTag ai">反诈小卫士 · 小猴队</span>
          <div class="frame a"><img :src="monkey1" alt="小猴" /></div>
          <div class="frame b"><img :src="monkey2" alt="小猴" /></div>
          <svg class="storm" viewBox="0 0 100 82">
            <ellipse cx="38" cy="20" rx="20" ry="13" fill="#5a6472" />
            <ellipse cx="62" cy="18" rx="18" ry="12" fill="#6b7686" />
            <ellipse cx="50" cy="26" rx="26" ry="11" fill="#4c5563" />
            <polygon class="bolt" points="54,34 36,58 47,58 40,80 66,50 53,50 62,34" fill="#ffdf3e" stroke="#f5a623" stroke-width="2" />
          </svg>
          <span class="dust">💨</span>
        </div>
      </div>

      <!-- 右侧观众 -->
      <div class="fr-side">
        <img class="crowd-img" :src="crowdRight" alt="" />
      </div>
    </div>
  </div>
</template>

<script>
import tiger1 from '../assets/race/tiger-run-1.png';
import tiger2 from '../assets/race/tiger-run-2.png';
import monkey1 from '../assets/race/monkey-run-1.png';
import monkey2 from '../assets/race/monkey-run-2.png';
import crowdLeft from '../assets/race/crowd-left.jpg';
import crowdRight from '../assets/race/crowd-right.jpg';

const START_TOP = 68;
const END_TOP = 7;

export default {
  name: 'ForestRaceBoard',
  props: {
    index: { type: Number, default: 1 },
    total: { type: Number, default: 10 },
    question: { type: String, default: '' },
    myScore: { type: Number, default: 0 },
    aiScore: { type: Number, default: 0 },
    mySteps: { type: Number, default: 0 },
    aiSteps: { type: Number, default: 0 },
    myState: { type: String, default: 'idle' },
    aiState: { type: String, default: 'idle' },
    timeLeft: { type: Number, default: 0 },
    timeTotal: { type: Number, default: 15 },
    steps: { type: Number, default: 8 },
    paused: { type: Boolean, default: false }
  },
  emits: ['pause'],
  data() {
    return { tiger1, tiger2, monkey1, monkey2, crowdLeft, crowdRight };
  },
  computed: {
    timePct() {
      if (!this.timeTotal) return 0;
      return Math.max(0, Math.min(100, (this.timeLeft / this.timeTotal) * 100));
    },
    myTop() {
      return this.topOf(this.mySteps);
    },
    aiTop() {
      return this.topOf(this.aiSteps);
    }
  },
  methods: {
    topOf(steps) {
      const span = START_TOP - END_TOP;
      const v = START_TOP - (Math.min(steps, this.steps) / this.steps) * span;
      return Math.max(END_TOP, v);
    }
  }
};
</script>

<style scoped>
.fr-board { border-radius: 20px; overflow: hidden; border: 5px solid #fff; box-shadow: 0 16px 40px rgba(60, 40, 20, 0.22); background: #fff; }

.fr-topbar {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 22px 14px;
  background:
    radial-gradient(circle at 88% 0%, rgba(255, 236, 190, 0.42), transparent 48%),
    linear-gradient(135deg, #ffa33f 0%, #ff8524 52%, #f26b0f 100%);
}
.fr-topbar::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 3px;
  background: linear-gradient(90deg, #d8b653, rgba(216, 182, 83, 0.2));
}
.fr-toprow { display: flex; align-items: center; gap: 12px; margin-bottom: 2px; }
.fr-spacer { flex: 1; }
.fr-pill {
  flex: 0 0 auto;
  padding: 3px 13px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.16);
  color: rgba(255, 255, 255, 0.92);
  font-size: 12.5px;
  font-weight: 700;
}
.fr-question-box {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 9px;
  padding: 0 2px;
  background: transparent;
  border: 0;
  box-shadow: none;
}
.fr-q-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 12px;
  border-radius: 8px;
  border: 1.5px dashed rgba(255, 255, 255, 0.78);
  background: rgba(255, 255, 255, 0.1);
  color: #fff8ea;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.6px;
}
.fr-q-tag svg { color: #fff3d6; flex-shrink: 0; }
.fr-q {
  flex: 1;
  min-width: 0;
  color: #fff;
  font-size: 27px;
  font-weight: 800;
  line-height: 1.55;
  letter-spacing: 0.5px;
  text-align: left;
}
.fr-q-hint { margin-top: 1px; color: rgba(255, 248, 235, 0.88); font-size: 13px; letter-spacing: 0.5px; }
.fr-pause { flex: 0 0 auto; width: 36px; height: 36px; border-radius: 50%; border: none; background: rgba(255, 255, 255, 0.16); color: #fff; font-size: 14px; cursor: pointer; }
.fr-pause:hover { background: rgba(255, 255, 255, 0.28); }

.fr-timer { flex: 0 0 auto; min-width: 82px; text-align: center; background: rgba(255, 255, 255, 0.12); border: 1px solid rgba(255, 255, 255, 0.16); color: #fff; font-size: 15px; font-weight: 800; padding: 5px 12px; border-radius: 999px; }
.fr-timer.warn { background: #fff2ef; border-color: #fff2ef; color: #d8341f; animation: timerPulse 0.8s ease-in-out infinite; }
@keyframes timerPulse { 0%, 100% { transform: scale(1); } 50% { transform: scale(1.09); } }

.timer-bar { height: 6px; background: rgba(0, 0, 0, 0.12); }
.timer-bar i { display: block; height: 100%; background: #ffd35c; transition: width 0.95s linear, background 0.3s; }
.timer-bar i.warn { background: #e8452c; }

.fr-stage { display: flex; height: 610px; }
.fr-side { width: 296px; flex: 0 0 296px; position: relative; overflow: hidden; background: #cfe9fa; }
.crowd-img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; object-position: center; display: block; }

.fr-track { flex: 1; position: relative; overflow: hidden; background: linear-gradient(180deg, #7cc85b, #93d96b 40%, #a9e07d); }
.grasslines { position: absolute; inset: 0; background: repeating-linear-gradient(180deg, rgba(255, 255, 255, 0.18) 0 3px, transparent 3px 46px); animation: grassRoll 1.1s linear infinite; }
@keyframes grassRoll { from { background-position: 0 0; } to { background-position: 0 46px; } }
.lane { position: absolute; top: 0; bottom: 0; left: 50%; width: 4px; background: rgba(255, 255, 255, 0.55); transform: translateX(-50%); }

.finish { position: absolute; top: 0; left: 0; right: 0; height: 52px; z-index: 4; background: repeating-conic-gradient(#fff 0 25%, #2a2a2a 0 50%) 0 0 / 38px 38px; box-shadow: 0 4px 10px rgba(0, 0, 0, 0.25); }
.finish-txt { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); color: #2f6b3f; font-size: 18px; font-weight: 800; background: rgba(255, 255, 255, 0.94); padding: 2px 14px; border-radius: 9px; box-shadow: 0 2px 6px rgba(0, 0, 0, 0.22); }

.hud { position: absolute; top: 62px; left: 50%; transform: translateX(-50%); z-index: 7; display: flex; gap: 10px; }
.hud-tag { font-size: 15px; font-weight: 700; padding: 6px 16px; border-radius: 15px; color: #fff; white-space: nowrap; }
.hud-tag.me { background: rgba(194, 42, 34, 0.85); }
.hud-tag.ai { background: rgba(52, 96, 160, 0.85); }

.runner { position: absolute; width: 176px; height: 200px; z-index: 3; transform: translateX(-50%); transition: top 0.6s cubic-bezier(0.22, 0.9, 0.3, 1); }
.runner.tiger { left: 36%; }
.runner.monkey { left: 64%; }
.runner img { width: 100%; height: 100%; object-fit: contain; filter: drop-shadow(0 6px 6px rgba(0, 0, 0, 0.28)); }
.frame { position: absolute; inset: 0; }
.frame.a { animation: stepA 0.76s ease-in-out infinite; }
.frame.b { animation: stepB 0.76s ease-in-out infinite; }
@keyframes stepA { 0%, 45% { opacity: 1; } 55%, 95% { opacity: 0; } 100% { opacity: 1; } }
@keyframes stepB { 0%, 45% { opacity: 0; } 55%, 95% { opacity: 1; } 100% { opacity: 0; } }

/* 答对：冲刺（迈腿更快 + 身体前倾颠簸） */
.runner.run { animation: dash 0.3s ease-in-out infinite alternate; }
.runner.run .frame.a, .runner.run .frame.b { animation-duration: 0.34s; }
@keyframes dash { from { margin-top: 0; } to { margin-top: -8px; } }

/* 答错：被雷劈 */
.storm { display: none; position: absolute; left: 50%; top: -70px; width: 104px; transform: translateX(-50%); z-index: 4; overflow: visible; }
.runner.zap { animation: zapShake 0.14s infinite; }
.runner.zap img { filter: brightness(0.45) saturate(0.5) drop-shadow(0 6px 6px rgba(0, 0, 0, 0.28)); }
.runner.zap .storm { display: block; }
.runner.zap .bolt { transform-box: view-box; transform-origin: 50px 34px; animation: boltStrike 0.55s ease-out infinite; filter: drop-shadow(0 0 8px #ffea00); }
@keyframes zapShake { 0%, 100% { margin-left: 0; } 25% { margin-left: 4px; } 75% { margin-left: -4px; } }
@keyframes boltStrike {
  0% { opacity: 0; transform: scaleY(0.2); }
  18% { opacity: 1; transform: scaleY(1.06); }
  30% { transform: scaleY(1); }
  55% { opacity: 1; }
  75% { opacity: 0.25; }
  100% { opacity: 1; }
}

.dust { display: none; position: absolute; left: -6px; bottom: 24px; font-size: 26px; }
.runner.run .dust { display: block; animation: puff 0.6s infinite; }
@keyframes puff {
  0% { opacity: 0; transform: translate(6px, 4px) scale(0.6); }
  40% { opacity: 0.9; }
  100% { opacity: 0; transform: translate(-14px, -8px) scale(1.2); }
}

.nameTag { position: absolute; top: -30px; left: 50%; transform: translateX(-50%); color: #fff; padding: 4px 13px; border-radius: 12px; font-size: 14px; font-weight: 700; white-space: nowrap; }
.nameTag.me { background: rgba(194, 42, 34, 0.85); }
.nameTag.ai { background: rgba(52, 96, 160, 0.85); }

.speed { position: absolute; width: 3px; height: 36px; background: rgba(255, 255, 255, 0.75); border-radius: 3px; animation: spd 0.3s linear infinite; }
.speed.s1 { left: 34%; bottom: 18%; }
.speed.s2 { left: 62%; bottom: 26%; animation-delay: 0.15s; }
@keyframes spd { from { transform: translateY(0); opacity: 0; } 50% { opacity: 0.8; } to { transform: translateY(110px); opacity: 0; } }

.fr-board.is-paused .grasslines,
.fr-board.is-paused .runner,
.fr-board.is-paused .frame,
.fr-board.is-paused .speed,
.fr-board.is-paused .dust { animation-play-state: paused; }

@media (max-width: 1360px) {
  .fr-side { width: 210px; flex: 0 0 210px; }
}
@media (max-width: 1180px) {
  .fr-side { width: 180px; flex: 0 0 180px; }
}
@media (max-width: 1020px) {
  .fr-side { width: 150px; flex: 0 0 150px; }
}
@media (max-width: 900px) {
  .fr-side { width: 110px; flex: 0 0 110px; }
  .fr-stage { height: 470px; }
  .runner { width: 130px; height: 148px; }
  .fr-topbar { padding: 10px 13px 12px; }
  .fr-q { font-size: 20px; }
  .fr-q-tag { padding: 3px 8px; font-size: 12px; }
  .fr-q-hint { font-size: 12px; }
  .fr-question-box { gap: 7px; }
  .fr-timer { min-width: 68px; font-size: 13px; padding: 4px 9px; }
  .fr-pill { font-size: 12px; padding: 3px 10px; }
}
</style>
