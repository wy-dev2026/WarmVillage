import api from './api';

/** 合并录音片段 */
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

/**
 * 录音器：点一次开始、再点一次结束，结束后自动调用 /api/asr 转文字。
 * handlers.onTip(text) 用于展示录音状态与错误提示。
 */
export function createRecorder(handlers) {
  let rec = null;
  let micName = '';
  const tip = (t) => { if (handlers && handlers.onTip) { handlers.onTip(t); } };

  return {
    isRecording() { return !!rec; },

    async start() {
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        throw new Error('当前环境无法录音（需 HTTPS 或 localhost），请改用文字输入');
      }
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true }
      });
      const track = stream.getAudioTracks()[0];
      micName = track ? track.label : '';
      const Ctx = window.AudioContext || window.webkitAudioContext;
      const ctx = new Ctx();
      // 创建上下文发生在 await 之后，Chrome 可能将其置为 suspended，必须显式恢复，否则录到的是静音
      if (ctx.state === 'suspended') { await ctx.resume(); }
      const source = ctx.createMediaStreamSource(stream);
      const processor = ctx.createScriptProcessor(4096, 1, 1);
      const chunks = [];
      processor.onaudioprocess = (e) => {
        chunks.push(new Float32Array(e.inputBuffer.getChannelData(0)));
      };
      source.connect(processor);
      processor.connect(ctx.destination);
      rec = {
        stream, ctx, source, processor, chunks,
        sampleRate: ctx.sampleRate,
        timer: setTimeout(() => { if (handlers && handlers.onAutoStop) { handlers.onAutoStop(); } }, 15000)
      };
      tip('正在聆听（' + (micName || '默认麦克风') + '），说完再点一次结束，最长 15 秒');
    },

    /** 放弃本次录音（不发送识别） */
    cancel() {
      if (!rec) { return; }
      const r = rec;
      rec = null;
      clearTimeout(r.timer);
      try {
        r.processor.disconnect();
        r.source.disconnect();
        r.stream.getTracks().forEach((t) => t.stop());
        r.ctx.close();
      } catch (e) {}
      tip('');
    },

    /** 结束录音并返回识别文字；失败返回空串 */
    async stop() {
      if (!rec) { return ''; }
      const r = rec;
      rec = null;
      clearTimeout(r.timer);
      try {
        r.processor.disconnect();
        r.source.disconnect();
        r.stream.getTracks().forEach((t) => t.stop());
        r.ctx.close();
      } catch (e) {}

      const pcm = mergeChunks(r.chunks);
      if (pcm.length < 8000) {
        tip('说话时间太短，请再试一次');
        return '';
      }
      let peak = 0;
      for (let i = 0; i < pcm.length; i++) {
        const v = Math.abs(pcm[i]);
        if (v > peak) { peak = v; }
      }
      if (peak < 0.01) {
        tip('没有采集到声音，请检查麦克风是否静音、是否选错输入设备（当前：' + (micName || '默认麦克风') + '）');
        return '';
      }
      // 麦克风采集音量普遍偏小，百度会判定为无人声；先做峰值归一化（增益上限 8 倍，避免放大底噪）
      if (peak < 0.5) {
        const gain = Math.min(8, 0.8 / peak);
        for (let i = 0; i < pcm.length; i++) { pcm[i] *= gain; }
      }
      const seconds = (pcm.length / r.sampleRate).toFixed(1);
      const peakPct = Math.round(peak * 100);
      const samples = resample(pcm, r.sampleRate, 16000);
      const wav = encodeWav(samples, 16000);
      tip('正在识别…');
      try {
        const res = await api.post('/asr', { audio: toBase64(wav) });
        const text = (res.data && res.data.text) || '';
        if (!text) { throw new Error('没有听清，请再说一遍'); }
        tip('');
        return text;
      } catch (e) {
        tip(e.message + '（录音 ' + seconds + ' 秒，原始音量峰值 ' + peakPct + '%）');
        return '';
      }
    }
  };
}
