import { reactive } from 'vue';

/**
 * 跌倒模拟的全局状态（项目内统一用 reactive 单例管理全局状态）。
 *
 * - countdown：10 秒防误报倒计时，界面直接读它显示数字
 * - phase：加速度判定的进度记号 idle -> falling -> impact -> detected
 * - checkFall(v)：按“掉下去 / 撞地 / 躺平”三步判断，缺一步不报
 */
let seqTimer = null;
let cdTimer = null;
let endCallback = null;

function pad(n) {
  return n < 10 ? '0' + n : '' + n;
}

function nowStr() {
  const d = new Date();
  return pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds());
}

export const fallStore = reactive({
  running: false,
  countdown: 0,
  phase: 'idle',
  phaseText: '待开始',
  motionDetected: false,
  values: [9.8, 2.5, 1.8, 22, 9.8],
  cursor: -1,
  logs: [],
  history: [],

  reset() {
    this.phase = 'idle';
    this.phaseText = '待开始';
    this.motionDetected = false;
    this.cursor = -1;
    this.logs = [];
    this.history = [];
    this.countdown = 0;
  },

  /** 核心判定：只变小不算，必须“掉下去 → 撞地 → 回到静止”三步齐全。 */
  checkFall(v) {
    let text = this.phaseText;
    if (v < 3) {
      this.phase = 'falling';
      text = '检测到下坠（加速度小于 3）';
    } else if (this.phase === 'falling' && v >= 20) {
      this.phase = 'impact';
      text = '检测到撞击（加速度大于 20）';
    } else if (this.phase === 'impact' && v >= 8.5 && v <= 11) {
      this.phase = 'detected';
      text = '三步齐全，判定跌倒';
      this.motionDetected = true;
    } else if (this.phase === 'idle') {
      text = '静止站姿（约 9.8）';
    }
    this.phaseText = text;
    this.logs.push({ time: nowStr(), v: v, phaseText: text });
    if (this.logs.length > 12) {
      this.logs.shift();
    }
    this.history.push(Number(v));
    if (this.history.length > 40) {
      this.history.shift();
    }
    return this.motionDetected;
  },

  stopTimers() {
    if (seqTimer) { clearInterval(seqTimer); seqTimer = null; }
    if (cdTimer) { clearInterval(cdTimer); cdTimer = null; }
  },

  /** 依次把加速度数值喂给 checkFall（相当于定时器模拟传感器采样）。 */
  playSequence() {
    this.cursor = 0;
    this.checkFall(this.values[0]);
    seqTimer = setInterval(() => {
      if (this.cursor >= this.values.length - 1) {
        clearInterval(seqTimer);
        seqTimer = null;
        return;
      }
      this.cursor += 1;
      this.checkFall(this.values[this.cursor]);
    }, 900);
  },

  /** 点“模拟跌倒”：同时开始 10 秒倒计时与加速度采样。 */
  start(onEnd) {
    this.stopTimers();
    this.reset();
    this.running = true;
    this.countdown = 10;
    endCallback = onEnd || null;
    this.playSequence();
    cdTimer = setInterval(() => {
      if (!this.running) { return; }
      this.countdown -= 1;
      if (this.countdown <= 0) {
        this.countdown = 0;
        this.running = false;
        this.stopTimers();
        const detected = this.motionDetected;
        if (endCallback) { endCallback(detected); }
      }
    }, 1000);
  },

  /** 只演示加速度序列（不动用摄像头）。 */
  replay() {
    this.stopTimers();
    this.reset();
    this.playSequence();
  },

  /** 手动操控：随时停止自动采样并喂入任意数值（不影响正在进行的倒计时）。 */
  feedManual(v) {
    if (seqTimer) {
      clearInterval(seqTimer);
      seqTimer = null;
    }
    this.cursor = -1;
    this.checkFall(Number(v));
  },

  /** 只重置判定状态与曲线，不打断倒计时/抓拍流程。 */
  resetPhase() {
    this.phase = 'idle';
    this.phaseText = '待开始';
    this.motionDetected = false;
    this.cursor = -1;
    this.logs = [];
    this.history = [];
  },

  cancel() {
    this.stopTimers();
    this.running = false;
    this.countdown = 0;
    this.phase = 'idle';
    this.phaseText = '已取消，判定为正常';
    this.motionDetected = false;
    this.logs.push({ time: nowStr(), v: '-', phaseText: '老人点击“我没事”，本次不报警' });
  }
});
