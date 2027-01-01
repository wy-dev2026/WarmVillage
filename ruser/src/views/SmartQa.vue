<template>
  <div class="page">
    <h2 class="page-title">智能客服</h2>

    <div class="card">
      <div class="between" style="margin-bottom:10px">
        <h3 class="big" style="margin:0">问社区 · 知识库问答</h3>
        <span class="muted">
          知识库 {{ kb.total || 0 }} 条 · {{ (kb.categories || []).length }} 类 ·
          {{ kb.llmEnabled ? '大模型已接入' : '本地检索生成' }}
        </span>
      </div>
      <p class="muted" style="margin:0 0 12px">
        覆盖社区政策、办事指南、服务流程与活动介绍。点麦克风说话即可提问，识别后自动回答并朗读。
      </p>

      <div class="chat-box" ref="box">
        <div v-for="(m, i) in messages" :key="i" :class="['msg', m.role === 'me' ? 'me' : '']">
          <div class="bubble">
            <template v-if="m.role === 'me'">
              <span v-if="m.voice" class="voice-mark">🎤</span>{{ m.text }}
            </template>
            <template v-else>
              <div class="answer">{{ m.text }}</div>
              <div v-if="m.citations && m.citations.length" class="cites">
                <div v-for="(c, j) in m.citations" :key="j" class="cite">
                  <div class="between">
                    <span class="cite-title">{{ j + 1 }}. {{ c.title }}</span>
                    <span class="tag info">{{ c.category }}</span>
                  </div>
                  <div class="cite-snippet">{{ c.snippet }}</div>
                </div>
              </div>
              <div class="row answer-meta">
                <span class="tag" :class="m.hitType === '未命中' ? 'warn' : 'ok'">{{ m.hitType }}</span>
                <span class="muted" v-if="m.tookMs !== undefined">检索生成 {{ m.tookMs }} ms</span>
                <TtsButton :text="m.text" />
              </div>
            </template>
          </div>
        </div>
        <div v-if="loading" class="muted">正在检索知识库并生成回答…</div>
        <div v-if="messages.length === 0 && !loading" class="muted">
          您好，我是社区智能客服。您可以说：怎么申请养老补贴？医保怎么报销？社区食堂怎么订餐？
        </div>
      </div>

      <div class="row" style="margin-top:14px">
        <button v-for="(q, i) in hot" :key="i" class="btn plain hot-btn" @click="ask(q)">{{ q }}</button>
      </div>

      <div class="row" style="margin-top:14px">
        <button class="voice-btn" :class="{ active: listening }" :disabled="loading"
                :title="listening ? '再次点击结束录音' : '点击麦克风说话'" @click="toggleVoice">
          {{ listening ? '⏹' : '🎤' }}
        </button>
        <input class="input" style="flex:1;min-width:200px" v-model="question"
               :placeholder="listening ? '请说话…' : '输入或说出您的问题'" @keyup.enter="ask()" />
        <button class="btn" :disabled="loading" @click="ask()">{{ loading ? '生成中…' : '发送' }}</button>
      </div>
      <div v-if="listening" class="level-bar" :title="'输入设备：' + (micName || '默认麦克风')">
        <span :style="{ width: level + '%' }"></span>
      </div>
      <p v-if="voiceTip" class="muted" style="margin:10px 0 0">{{ voiceTip }}</p>
      <div v-if="lastWav && !listening" style="margin-top:10px">
        <p class="muted" style="margin:0 0 6px">试听刚才的录音，确认是否录到了您的声音：</p>
        <audio :src="lastWav" controls style="width:100%;height:36px"></audio>
      </div>
    </div>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';
import TtsButton from '../components/TtsButton.vue';

export default {
  components: { TtsButton },
  data() {
    return {
      hot: [],
      kb: { total: 0, categories: [], llmEnabled: false },
      messages: [],
      question: '',
      loading: false,
      listening: false,
      level: 0,
      micName: '',
      lastWav: '',
      voiceTip: ''
    };
  },
  async mounted() {
    const [hotRes, kbRes] = await Promise.all([
      api.get('/rag/hot').catch(() => ({ data: [] })),
      api.get('/rag/kb').catch(() => ({ data: {} }))
    ]);
    this.hot = (hotRes.data || []).slice(0, 6);
    if (store.user && store.user.role === 'ELDER') {
      const fraudQ = '接到陌生电话要我转账怎么办？';
      if (!this.hot.includes(fraudQ)) { this.hot.unshift(fraudQ); }
    }
    this.kb = kbRes.data || this.kb;
  },
  methods: {
    async ask(text, voice) {
      const q = (text || this.question || '').trim();
      if (!q) { return; }
      this.messages.push({ role: 'me', text: q, voice: !!voice });
      this.question = '';
      this.loading = true;
      try {
        const res = await api.post('/rag/ask', { question: q, voice: !!voice });
        const d = res.data || {};
        this.messages.push({
          role: 'bot',
          text: d.answer,
          hitType: d.hitType,
          tookMs: d.tookMs,
          citations: d.citations || []
        });
      } catch (e) {
        this.messages.push({ role: 'bot', text: e.message, hitType: '出错了', citations: [] });
      } finally {
        this.loading = false;
        this.scrollToBottom();
      }
    },
    async toggleVoice() {
      if (this.listening) {
        this.stopVoice();
        return;
      }
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        this.voiceTip = '当前环境无法录音（需 HTTPS 或 localhost），请改用文字输入。';
        return;
      }
      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true }
        });
        const track = stream.getAudioTracks()[0];
        this.micName = track ? track.label : '';
        const Ctx = window.AudioContext || window.webkitAudioContext;
        const ctx = new Ctx();
        // 创建上下文发生在 await 之后，Chrome 可能将其置为 suspended，必须显式恢复，否则录到的是静音
        if (ctx.state === 'suspended') { await ctx.resume(); }
        const source = ctx.createMediaStreamSource(stream);
        const processor = ctx.createScriptProcessor(4096, 1, 1);
        const chunks = [];
        processor.onaudioprocess = (e) => {
          const data = new Float32Array(e.inputBuffer.getChannelData(0));
          chunks.push(data);
          let sum = 0;
          for (let i = 0; i < data.length; i++) { sum += data[i] * data[i]; }
          this.level = Math.min(100, Math.round(Math.sqrt(sum / data.length) * 400));
        };
        source.connect(processor);
        processor.connect(ctx.destination);
        this._rec = {
          stream, ctx, source, processor, chunks,
          sampleRate: ctx.sampleRate,
          timer: setTimeout(() => this.stopVoice(), 15000)
        };
        this.listening = true;
        this.voiceTip = '正在聆听（' + (this.micName || '默认麦克风') + '），说完再点一次结束，最长 15 秒';
      } catch (e) {
        this.voiceTip = '无法访问麦克风：' + (e.message || '请检查浏览器权限');
      }
    },
    async stopVoice() {
      const rec = this._rec;
      if (!rec) { return; }
      clearTimeout(rec.timer);
      try {
        rec.processor.disconnect();
        rec.source.disconnect();
        rec.stream.getTracks().forEach((t) => t.stop());
        rec.ctx.close();
      } catch (e) {}
      this._rec = null;
      this.listening = false;
      this.level = 0;

      const pcm = mergeChunks(rec.chunks);
      if (pcm.length < 8000) {
        this.voiceTip = '说话时间太短，请再试一次。';
        return;
      }
      let peak = 0;
      for (let i = 0; i < pcm.length; i++) {
        const v = Math.abs(pcm[i]);
        if (v > peak) { peak = v; }
      }
      if (peak < 0.01) {
        this.voiceTip = '没有采集到声音，请检查麦克风是否静音、是否选错输入设备（当前：' + (this.micName || '默认麦克风') + '）。';
        return;
      }
      // 麦克风采集音量普遍偏小，百度会判定为无人声；先做峰值归一化（增益上限 8 倍，避免放大底噪）
      if (peak < 0.5) {
        const gain = Math.min(8, 0.8 / peak);
        for (let i = 0; i < pcm.length; i++) { pcm[i] *= gain; }
      }
      const seconds = (pcm.length / rec.sampleRate).toFixed(1);
      const peakPct = Math.round(peak * 100);
      const samples = resample(pcm, rec.sampleRate, 16000);
      const wav = encodeWav(samples, 16000);
      if (this.lastWav) { URL.revokeObjectURL(this.lastWav); }
      this.lastWav = URL.createObjectURL(new Blob([wav], { type: 'audio/wav' }));
      this.voiceTip = '正在识别…';
      this.loading = true;
      try {
        const res = await api.post('/asr', { audio: toBase64(wav) });
        const text = (res.data && res.data.text) || '';
        if (!text) { throw new Error('没有听清，请再说一遍'); }
        this.voiceTip = '';
        this.question = text;
        await this.ask(text, true);
      } catch (e) {
        this.voiceTip = e.message + '（录音 ' + seconds + ' 秒，原始音量峰值 ' + peakPct + '%）';
      } finally {
        this.loading = false;
      }
    },
    scrollToBottom() {
      this.$nextTick(() => {
        const b = this.$refs.box;
        if (b) { b.scrollTop = b.scrollHeight; }
      });
    }
  }
};

function mergeChunks(chunks) {
  let len = 0;
  chunks.forEach((c) => { len += c.length; });
  const out = new Float32Array(len);
  let offset = 0;
  chunks.forEach((c) => { out.set(c, offset); offset += c.length; });
  return out;
}

/** 线性插值重采样，统一转成 16k 供百度识别 */
function resample(input, from, to) {
  if (from === to) { return input; }
  const ratio = from / to;
  const len = Math.round(input.length / ratio);
  const out = new Float32Array(len);
  for (let i = 0; i < len; i++) {
    const pos = i * ratio;
    const i0 = Math.floor(pos);
    const i1 = Math.min(i0 + 1, input.length - 1);
    const f = pos - i0;
    out[i] = input[i0] * (1 - f) + input[i1] * f;
  }
  return out;
}

/** Float32 PCM 转 16bit 单声道 WAV */
function encodeWav(samples, sampleRate) {
  const buffer = new ArrayBuffer(44 + samples.length * 2);
  const view = new DataView(buffer);
  const writeStr = (offset, str) => {
    for (let i = 0; i < str.length; i++) { view.setUint8(offset + i, str.charCodeAt(i)); }
  };
  writeStr(0, 'RIFF');
  view.setUint32(4, 36 + samples.length * 2, true);
  writeStr(8, 'WAVE');
  writeStr(12, 'fmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 1, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  writeStr(36, 'data');
  view.setUint32(40, samples.length * 2, true);
  let offset = 44;
  for (let i = 0; i < samples.length; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]));
    view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7FFF, true);
    offset += 2;
  }
  return new Uint8Array(buffer);
}

function toBase64(bytes) {
  let binary = '';
  const step = 0x8000;
  for (let i = 0; i < bytes.length; i += step) {
    binary += String.fromCharCode.apply(null, bytes.subarray(i, i + step));
  }
  return window.btoa(binary);
}
</script>

<style scoped>
.chat-box { display: flex; flex-direction: column; gap: 14px; max-height: 56vh; overflow: auto; padding: 6px; }
.msg { display: flex; }
.msg.me { justify-content: flex-end; }
.bubble { max-width: 88%; padding: 14px 16px; border-radius: 16px; background: #f4f8f6; font-size: 16px; line-height: 1.75; }
.msg.me .bubble { background: #e2f2ec; color: #1c5c4e; white-space: pre-wrap; }
.voice-mark { margin-right: 6px; }
.answer { white-space: pre-wrap; }
.cites { margin-top: 10px; }
.cite { margin-top: 8px; padding: 10px 12px; border: 1px solid #e6eee9; border-radius: 12px; background: #fff; }
.cite-title { font-size: 14px; font-weight: 700; color: #2a4a3f; }
.cite-snippet { margin-top: 4px; font-size: 13px; color: #6c7a73; }
.answer-meta { margin-top: 12px; }
.hot-btn { min-height: 44px; font-size: 15px; }
.level-bar { height: 8px; margin-top: 10px; border-radius: 999px; background: #e8efec; overflow: hidden; }
.level-bar span { display: block; height: 100%; border-radius: 999px; background: linear-gradient(90deg, #4ca98c, #c84e4b); transition: width .08s linear; }
.voice-btn {
  flex: 0 0 auto; width: 54px; height: 54px; border: 0; border-radius: 50%;
  background: #2f8a72; color: #fff; font-size: 22px; cursor: pointer;
  box-shadow: 0 6px 16px rgba(47, 138, 114, .25);
}
.voice-btn.active { background: #c84e4b; animation: pulse 1.2s infinite; }
.voice-btn:disabled { opacity: .6; cursor: not-allowed; }
@keyframes pulse { 0% { box-shadow: 0 0 0 0 rgba(200, 78, 75, .45); } 100% { box-shadow: 0 0 0 16px rgba(200, 78, 75, 0); } }
</style>
