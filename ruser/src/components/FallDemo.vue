<template>
  <div class="card fall-card" :class="{ 'is-collapsed': !open }">
    <div class="fall-head">
      <div class="fall-head-main">
        <h3 class="fall-title">跌倒检测 · AI 双校验</h3>
        <span class="tag warn">加速度 + 摄像头视觉</span>
      </div>
      <button class="fall-toggle" type="button" :disabled="fs.running || busy" @click="open = !open">
        {{ open ? '收起' : '展开演示' }}<span class="caret" :class="{ up: open }">▾</span>
      </button>
    </div>

    <template v-if="open">
    <p class="fall-desc">
      演示流程：点红色按钮 → 10 秒防误报倒计时（可点“我没事”取消）→ 摄像头抓拍 →
      百度云判断是否躺卧 → 与加速度结果交叉核验。确认真摔倒会立即通知社区管理员与网格员，
      系统不自动拨打 120。
    </p>

    <button class="fall-btn" :disabled="fs.running || busy" @click="startFall">
      <span class="fall-ico">⚠</span> 模拟跌倒
    </button>

    <div v-if="fs.running" class="cd-box">
      <div class="cd-num">{{ fs.countdown }}</div>
      <div class="cd-text">秒后自动抓拍并核验</div>
      <button class="cancel-btn" @click="cancelFall">我没事，取消</button>
    </div>

    <div class="accel">
      <div class="accel-head">
        <span>加速度检测（判定函数 checkFall）</span>
        <button class="mini-btn" :disabled="fs.running" @click="fs.replay()">重放序列</button>
      </div>
      <div class="accel-chips">
        <span v-for="(v, i) in fs.values" :key="i" class="chip" :class="{ active: i === fs.cursor }">
          {{ v }}
        </span>
      </div>
      <div class="accel-phase">
        进度记号 phase：<b>{{ fs.phase }}</b>　{{ fs.phaseText }}
        <span v-if="fs.motionDetected" class="accel-hit">已判定跌倒</span>
      </div>
      <div v-if="fs.logs.length" class="accel-log">
        <div v-for="(l, i) in fs.logs" :key="i" class="log-line">
          {{ l.time }}　{{ l.v }} m/s²　{{ l.phaseText }}
        </div>
      </div>
    </div>

    <div class="manual">
      <div class="manual-head">
        <span>手动操控曲线（随时拖动或点按钮，实时判定）</span>
        <button class="mini-btn" @click="fs.resetPhase()">重置判定</button>
      </div>
      <div class="slider-wrap">
        <input
          class="slider"
          type="range"
          min="0"
          max="30"
          step="0.1"
          v-model.number="sliderVal"
          @input="onSlider($event)"
        />
        <div class="slider-val">{{ sliderText }} m/s²</div>
      </div>
      <div class="presets">
        <button v-for="p in presets" :key="p.label" class="preset" @click="feed(p.v)">
          {{ p.label }}<span>{{ p.v }}</span>
        </button>
      </div>
      <svg v-if="fs.history.length > 1" class="curve" viewBox="0 0 600 140" preserveAspectRatio="none">
        <line x1="0" :y1="yOf(20)" x2="600" :y2="yOf(20)" class="th" vector-effect="non-scaling-stroke" />
        <line x1="0" :y1="yOf(3)" x2="600" :y2="yOf(3)" class="th" vector-effect="non-scaling-stroke" />
        <polyline :points="points" class="curve-line" vector-effect="non-scaling-stroke" />
      </svg>
      <div class="curve-legend">
        <span><i class="dot d20"></i>20 撞击阈值</span>
        <span><i class="dot d3"></i>3 下坠阈值</span>
        <span>当前：{{ fs.phaseText }}</span>
      </div>
    </div>

    <div v-if="result" class="result" :class="resultClass">
      <div class="result-head">
        <span class="result-title">{{ resultHead }}</span>
        <span class="result-tag">{{ result.verifyResult }}</span>
      </div>
      <img v-if="result.photoUrl" class="result-photo" :src="photoSrc(result.photoUrl)" alt="抓拍照片" />
      <div class="result-rows">
        <div>加速度：<b>{{ result.motionFall ? '异常（疑似跌倒）' : '正常' }}</b></div>
        <div>
          视觉判定：<b>{{ result.visionPosture }}</b>
          <span v-if="result.visionMock" class="muted">（模拟识别）</span>
        </div>
        <div>躯干倾角：<b>{{ result.torsoAngle }}°</b>　腰部高度：<b>{{ Math.round((result.hipRatio || 0) * 100) }}%</b></div>
      </div>
      <p v-if="result.visionError" class="result-warn">{{ result.visionError }}</p>
      <p class="result-msg">{{ result.message }}</p>
      <button class="btn green" @click="resetAll">再做一次</button>
    </div>
    </template>

    <!-- 摄像头抓拍弹层 -->
    <teleport to="body">
    <div v-if="camOpen" class="cam-mask">
      <div class="cam-panel">
        <h3 class="cam-title">{{ camTitle }}</h3>
        <div class="cam-body">
          <video v-show="!shot" ref="video" autoplay playsinline muted></video>
          <img v-if="shot" :src="shot" alt="抓拍预览" />
          <div v-if="step === 'counting'" class="cam-cd">{{ camCountdown }}</div>
          <div v-if="step === 'submitting'" class="cam-cd small">AI 核验中…</div>
        </div>
        <p class="cam-tip">{{ camTip }}</p>
        <div class="cam-actions">
          <label v-if="step === 'error'" class="btn green">
            选择照片上传
            <input type="file" accept="image/*" style="display: none" @change="onFile" />
          </label>
          <button v-if="step === 'error' && shot" class="btn green" @click="retrySubmit">重新提交</button>
          <button class="btn" @click="closeCam">取消</button>
        </div>
      </div>
    </div>
    </teleport>
  </div>
</template>

<script>
import api from '../api';
import { fallStore } from '../fall';

export default {
  data() {
    return {
      fs: fallStore,
      open: false,
      busy: false,
      sliderVal: 9.8,
      presets: [
        { label: '站立', v: 9.8 },
        { label: '下坠', v: 2.5 },
        { label: '持续下落', v: 1.8 },
        { label: '撞击', v: 22 },
        { label: '躺平', v: 9.8 }
      ],
      result: null,
      camOpen: false,
      step: 'idle',
      camCountdown: 3,
      camTip: '',
      camTitle: '正在抓拍，请正对镜头',
      shot: '',
      stream: null,
      camTimer: null
    };
  },
  computed: {
    sliderText() {
      return Number(this.sliderVal).toFixed(1);
    },
    points() {
      const h = this.fs.history;
      if (h.length < 2) return '';
      const step = 600 / (h.length - 1);
      return h.map((v, i) => (i * step).toFixed(1) + ',' + this.yOf(v).toFixed(1)).join(' ');
    },
    resultClass() {
      if (!this.result) return '';
      const r = this.result.verifyResult;
      if (r === '真摔倒') return 'danger';
      if (r === '待核实') return 'warn';
      if (r === '误报' || r === '正常') return 'ok';
      return '';
    },
    resultHead() {
      if (!this.result) return '';
      const m = {
        '真摔倒': '已确认跌倒，启动急救流程',
        '误报': '判定为误报，已取消报警',
        '待核实': '拿不准，已派网格员上门',
        '正常': '未检测到跌倒'
      };
      return m[this.result.verifyResult] || '核验完成';
    }
  },
  beforeUnmount() {
    this.stopStream();
    this.clearCamTimer();
  },
  methods: {
    yOf(v) {
      const c = Math.min(Math.max(Number(v) || 0, 0), 30);
      return 130 - (c / 30) * 120;
    },
    feed(v) {
      this.sliderVal = v;
      fallStore.feedManual(v);
    },
    onSlider(e) {
      const v = e && e.target ? Number(e.target.value) : Number(this.sliderVal);
      this.sliderVal = v;
      fallStore.feedManual(v);
    },
    photoSrc(u) {
      if (!u) return '';
      return u;
    },
    startFall() {
      this.open = true;
      this.result = null;
      this.busy = false;
      fallStore.start(() => this.openCamera());
    },
    cancelFall() {
      fallStore.cancel();
    },
    resetAll() {
      this.result = null;
      fallStore.reset();
    },

    // ---------- 摄像头 ----------
    async openCamera() {
      this.camOpen = true;
      this.step = 'opening';
      this.shot = '';
      this.camTip = '正在打开摄像头…';
      this.camTitle = '正在抓拍，请正对镜头';
      try {
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
          throw new Error('当前浏览器不支持摄像头');
        }
        this.stream = await navigator.mediaDevices.getUserMedia({
          video: { width: { ideal: 640 }, height: { ideal: 480 } },
          audio: false
        });
        await this.$nextTick();
        const video = this.$refs.video;
        video.srcObject = this.stream;
        this.step = 'counting';
        this.camCountdown = 3;
        this.camTip = '请正对镜头，保持不动，3 秒后自动抓拍';
        this.camTimer = setInterval(() => {
          this.camCountdown -= 1;
          if (this.camCountdown <= 0) {
            this.clearCamTimer();
            this.capture();
          }
        }, 1000);
      } catch (e) {
        this.step = 'error';
        this.camTip = '未获取到摄像头（' + (e.message || '权限被拒绝') + '），可手动上传一张照片';
      }
    },
    capture() {
      const video = this.$refs.video;
      if (!video) return;
      const w = video.videoWidth || 640;
      const h = video.videoHeight || 480;
      const canvas = document.createElement('canvas');
      canvas.width = w;
      canvas.height = h;
      canvas.getContext('2d').drawImage(video, 0, 0, w, h);
      const url = canvas.toDataURL('image/jpeg', 0.82);
      this.shot = url;
      this.stopStream();
      this.submit(url);
    },
    submit(dataUrl) {
      this.step = 'submitting';
      this.camTip = '正在上传照片并调用百度云进行视觉核验…';
      this.busy = true;
      api.post('/guardian/fall-verify', {
        elderlyId: 0,
        motionFall: fallStore.motionDetected,
        imageBase64: dataUrl
      }).then((res) => {
        this.result = res.data;
        this.busy = false;
        this.closeCam();
      }).catch((err) => {
        this.busy = false;
        this.step = 'error';
        this.camTip = '提交失败：' + (err.message || '网络异常') + '，可重试或改用上传照片';
      });
    },
    retrySubmit() {
      if (this.shot) this.submit(this.shot);
    },
    onFile(e) {
      const file = e.target.files && e.target.files[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        this.shot = reader.result;
        this.submit(reader.result);
      };
      reader.readAsDataURL(file);
    },
    closeCam() {
      this.stopStream();
      this.clearCamTimer();
      this.camOpen = false;
      this.step = 'idle';
    },
    stopStream() {
      if (this.stream) {
        this.stream.getTracks().forEach((t) => t.stop());
        this.stream = null;
      }
    },
    clearCamTimer() {
      if (this.camTimer) {
        clearInterval(this.camTimer);
        this.camTimer = null;
      }
    }
  }
};
</script>

<style scoped>
.fall-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.fall-head-main { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.fall-title { margin: 0; font-size: 22px; }
.fall-toggle { display: inline-flex; align-items: center; gap: 8px; padding: 8px 20px; font-size: 16px; font-weight: 700; color: #217667; background: #eef7f4; border: 1px solid #cfe6df; border-radius: 999px; cursor: pointer; }
.fall-toggle:hover { background: #e3f1ec; }
.fall-toggle:disabled { opacity: 0.5; cursor: not-allowed; }
.caret { display: inline-block; transition: transform 0.2s; }
.caret.up { transform: rotate(180deg); }
.is-collapsed { padding-bottom: 20px; }
.fall-desc { margin: 12px 0 18px; font-size: 17px; line-height: 1.7; color: #5b5249; }

.fall-btn {
  width: 100%;
  padding: 22px 0;
  font-size: 28px;
  font-weight: 700;
  color: #fff;
  background: linear-gradient(180deg, #e2483f, #c22a22);
  border: none;
  border-radius: 16px;
  cursor: pointer;
  box-shadow: 0 8px 18px rgba(194, 42, 34, 0.32);
  letter-spacing: 2px;
}
.fall-btn:hover { filter: brightness(1.05); }
.fall-btn:disabled { opacity: 0.55; cursor: not-allowed; }
.fall-ico { margin-right: 8px; }

.cd-box { margin-top: 18px; text-align: center; padding: 18px; background: #fff4f2; border: 2px solid #f0b5b0; border-radius: 16px; }
.cd-num { font-size: 72px; font-weight: 800; color: #c22a22; line-height: 1; }
.cd-text { font-size: 18px; color: #7a4a45; margin: 8px 0 14px; }
.cancel-btn {
  padding: 14px 42px; font-size: 21px; font-weight: 700; color: #fff;
  background: #2f7d4f; border: none; border-radius: 12px; cursor: pointer;
}

.accel { margin-top: 20px; padding: 16px; background: #faf7f2; border-radius: 14px; }
.accel-head { display: flex; justify-content: space-between; align-items: center; font-size: 16px; color: #6b5f52; margin-bottom: 12px; }
.mini-btn { padding: 6px 14px; font-size: 14px; border: 1px solid #cbb9a4; background: #fff; border-radius: 8px; cursor: pointer; }
.accel-chips { display: flex; gap: 10px; flex-wrap: wrap; }
.chip { padding: 8px 16px; font-size: 18px; border-radius: 10px; background: #fff; border: 1px solid #e4d9c9; color: #6b5f52; }
.chip.active { background: #c22a22; border-color: #c22a22; color: #fff; font-weight: 700; }
.accel-phase { margin-top: 12px; font-size: 16px; color: #4a4238; }
.accel-hit { margin-left: 8px; color: #c22a22; font-weight: 700; }
.accel-log { margin-top: 10px; max-height: 150px; overflow-y: auto; border-top: 1px dashed #e0d5c5; padding-top: 8px; }
.log-line { font-size: 14px; color: #857a6b; line-height: 1.9; }

.manual { margin-top: 16px; padding: 16px; background: #fff; border: 1px dashed #d8c9b6; border-radius: 14px; }
.manual-head { display: flex; justify-content: space-between; align-items: center; font-size: 16px; color: #6b5f52; margin-bottom: 12px; }
.slider-wrap { display: flex; align-items: center; gap: 16px; }
.slider { flex: 1; height: 36px; accent-color: #c22a22; cursor: pointer; }
.slider-val { min-width: 120px; text-align: right; font-size: 24px; font-weight: 700; color: #c22a22; }
.presets { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.preset { padding: 10px 16px; font-size: 16px; border: 1px solid #d8c9b6; background: #faf7f2; border-radius: 10px; cursor: pointer; color: #4a4238; }
.preset span { margin-left: 8px; color: #c22a22; font-weight: 700; }
.curve { width: 100%; height: 140px; margin-top: 14px; background: #fbf8f3; border-radius: 10px; display: block; }
.th { stroke: #e0a03a; stroke-width: 1.5; stroke-dasharray: 5 5; opacity: 0.75; }
.curve-line { fill: none; stroke: #c22a22; stroke-width: 2.5; }
.curve-legend { display: flex; gap: 18px; flex-wrap: wrap; margin-top: 10px; font-size: 14px; color: #857a6b; }
.dot { display: inline-block; width: 10px; height: 10px; border-radius: 50%; margin-right: 6px; }
.d20 { background: #e0a03a; }
.d3 { background: #c22a22; }

.result { margin-top: 20px; padding: 18px; border-radius: 14px; border: 2px solid #ddd; background: #fff; }
.result.danger { border-color: #e2483f; background: #fff5f4; }
.result.warn { border-color: #e0a03a; background: #fffaf0; }
.result.ok { border-color: #4c9a6a; background: #f5fbf7; }
.result-head { display: flex; justify-content: space-between; align-items: center; }
.result-title { font-size: 21px; font-weight: 700; color: #3d342c; }
.result-tag { font-size: 16px; font-weight: 700; padding: 4px 14px; border-radius: 999px; background: rgba(0,0,0,0.06); }
.result-photo { width: 100%; max-height: 260px; object-fit: cover; border-radius: 10px; margin: 14px 0; display: block; }
.result-rows { font-size: 16px; color: #4a4238; line-height: 2; }
.result-msg { font-size: 17px; line-height: 1.7; color: #6b5f52; margin: 14px 0 18px; }
.result-warn { margin: 10px 0 0; padding: 10px 14px; border-radius: 8px; background: #fff4e5; color: #8a5a12; font-size: 15px; line-height: 1.6; }

.cam-mask { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.62); display: flex; align-items: center; justify-content: center; z-index: 999; padding: 20px; }
.cam-panel { width: min(560px, 100%); background: #fff; border-radius: 18px; padding: 22px; box-sizing: border-box; }
.cam-title { margin: 0 0 14px; font-size: 22px; color: #3d342c; text-align: center; }
.cam-body { position: relative; width: 100%; aspect-ratio: 4 / 3; background: #111; border-radius: 12px; overflow: hidden; }
.cam-body video, .cam-body img { width: 100%; height: 100%; object-fit: cover; display: block; }
.cam-cd { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; font-size: 96px; font-weight: 800; color: #fff; text-shadow: 0 4px 18px rgba(0,0,0,0.6); }
.cam-cd.small { font-size: 30px; }
.cam-tip { margin: 14px 0; font-size: 17px; color: #6b5f52; text-align: center; line-height: 1.6; }
.cam-actions { display: flex; gap: 12px; justify-content: center; flex-wrap: wrap; }
.cam-actions .btn { font-size: 19px; padding: 12px 30px; }
.cam-actions label.btn { display: inline-block; }

.muted { color: #9a8f80; font-size: 14px; }
</style>
