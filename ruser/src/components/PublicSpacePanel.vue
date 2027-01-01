<template>
  <div class="ps">
    <div class="card ps-intro">
      <h3>公共空间 360° 全景</h3>
      <p class="muted">按住画面拖动即可环视楼道、走廊与公共区域；点击画面中的光点查看设施、隐患提示或前往下一段；发现隐患可一键上报，由网格员跟进处理。</p>
    </div>

    <div v-if="loading" class="card muted">正在加载公共空间全景…</div>
    <div v-else-if="error" class="card muted">{{ error }}</div>
    <div v-else-if="!spaces.length" class="card muted">暂未配置公共空间全景点位，请联系社区管理员。</div>

    <template v-else>
      <div class="ps-space-bar">
        <button type="button" class="ps-step" :disabled="currentIndex <= 0" @click="stepSpace(-1)">‹ 上一段</button>
        <div class="ps-thumbs">
          <button
            v-for="(s, idx) in spaces"
            :key="s.id"
            type="button"
            class="ps-thumb"
            :class="{ on: String(s.id) === String(currentSpaceId) }"
            @click="goSpace(s.id)"
          >
            <img :src="photoUrl(s.panorama_url)" alt="" />
            <span>{{ idx + 1 }}. {{ s.name }}</span>
          </button>
        </div>
        <button type="button" class="ps-step" :disabled="currentIndex >= spaces.length - 1" @click="stepSpace(1)">下一段 ›</button>
      </div>

      <div v-if="currentSpace" class="ps-stage" :class="{ dragging: dragging }">
        <canvas
          ref="canvas"
          v-show="webglOk"
          class="ps-canvas"
          @pointerdown="onPointerDown"
          @pointermove="onPointerMove"
          @pointerup="onPointerUp"
          @pointercancel="onPointerUp"
          @wheel.prevent="onWheel"
        ></canvas>

        <div v-if="webglOk" class="ps-hot-layer">
          <button
            v-for="p in projected"
            :key="p.id"
            type="button"
            class="ps-hot"
            :class="['t-' + typeClass(p.raw.hotspot_type), { on: selectedHotspot && selectedHotspot.id === p.id }]"
            :style="{ left: p.left + '%', top: p.top + '%' }"
            @click.stop="selectedHotspot = p.raw"
          >
            <i>{{ hotChar(p.raw.hotspot_type) }}</i>
            <span>{{ p.raw.title }}</span>
          </button>
        </div>

        <img v-if="!webglOk" class="ps-static" :src="panoramaSrc" :alt="currentSpace.name" />

        <div v-if="webglOk && panoramaFailed" class="ps-error-tip">全景图加载失败，请查看下方热点列表。</div>
        <div v-if="!webglOk" class="ps-fallback-tip">当前设备不支持 WebGL 全景，已切换为静态全景图；您仍可通过下方热点列表查看详情并上报隐患。</div>

        <div v-if="webglOk" class="ps-tools">
          <button type="button" :class="{ on: autoRotate }" @click="autoRotate = !autoRotate">{{ autoRotate ? '暂停旋转' : '自动旋转' }}</button>
          <button type="button" @click="zoom(-8)">放大</button>
          <button type="button" @click="zoom(8)">缩小</button>
          <button type="button" @click="resetView">回正</button>
        </div>
        <div v-if="webglOk" class="ps-drag-hint">按住画面拖动环视 · 滚轮缩放</div>
      </div>

      <!-- 热点详情卡片 -->
      <div v-if="selectedHotspot" class="card ps-detail" :class="'dt-' + typeClass(selectedHotspot.hotspot_type)">
        <div class="ps-detail-head">
          <div class="ps-detail-title">
            <span class="ps-dtype" :class="'t-' + typeClass(selectedHotspot.hotspot_type)">{{ selectedHotspot.hotspot_type || '提示' }}</span>
            <h4>{{ selectedHotspot.title }}</h4>
          </div>
          <button type="button" class="ps-close" aria-label="关闭" @click="selectedHotspot = null">×</button>
        </div>
        <p class="ps-detail-desc">{{ selectedHotspot.description || '暂无详细说明' }}</p>
        <div class="ps-detail-meta">
          <span v-if="selectedHotspot.hotspot_type === '隐患'">隐患等级：<b :class="'sev-' + severityClass(selectedHotspot.severity)">{{ selectedHotspot.severity || '一般' }}</b></span>
          <span v-if="selectedHotspot.request_status">已关联公共报修单：<b>{{ selectedHotspot.request_status }}</b></span>
          <span>所在点位：{{ currentSpace ? currentSpace.name : '' }}</span>
        </div>
        <div class="ps-detail-actions">
          <template v-if="selectedHotspot.hotspot_type === '导览'">
            <button v-if="targetHotspotSpaceId(selectedHotspot)" type="button" class="btn primary" @click="goSpace(targetHotspotSpaceId(selectedHotspot))">
              前往：{{ targetSpaceName(selectedHotspot) }}
            </button>
            <span v-else class="muted">该导览热点暂未配置目标点位。</span>
          </template>
          <template v-else-if="selectedHotspot.hotspot_type === '隐患'">
            <button type="button" class="btn primary" @click="reportHazard(selectedHotspot)">上报隐患（公共报修）</button>
            <a class="btn" href="tel:010-6789-1002">呼叫网格员 010-6789-1002</a>
          </template>
          <template v-else>
            <button type="button" class="btn" @click="selectedHotspot = null">我知道了</button>
          </template>
        </div>
      </div>

      <!-- 本段热点列表（无 WebGL 时为主要入口，同时便于老人大字阅读） -->
      <div v-if="currentSpace" class="card ps-list">
        <div class="ps-list-head">
          <h4>本段热点（{{ currentHotspots.length }}）</h4>
          <span v-if="currentSpace.remark" class="muted">{{ currentSpace.remark }}</span>
        </div>
        <div v-if="!currentHotspots.length" class="muted">本段暂未标注热点。</div>
        <div v-else class="ps-list-grid">
          <button
            v-for="h in currentHotspots"
            :key="h.id"
            type="button"
            class="ps-list-item"
            :class="['t-' + typeClass(h.hotspot_type), { on: selectedHotspot && selectedHotspot.id === h.id }]"
            @click="selectHotspotFromList(h)"
          >
            <span class="ps-li-type">{{ h.hotspot_type || '提示' }}</span>
            <b>{{ h.title }}</b>
            <small>{{ h.description || '点击查看详情' }}</small>
            <em v-if="h.hotspot_type === '隐患'" class="ps-li-sev">隐患等级：{{ h.severity || '一般' }}</em>
            <em v-if="h.request_status" class="ps-li-linked">已关联报修：{{ h.request_status }}</em>
          </button>
        </div>
      </div>
    </template>
  </div>
</template>

<script>
import api, { serverContext } from '../api';

const PI = Math.PI;
const DEG = PI / 180;

function deg(v) { return v * DEG; }
function clamp(v, min, max) { return Math.max(min, Math.min(max, v)); }
function photoUrl(url) {
  if (!url) { return ''; }
  if (url.indexOf('/uploads/') === 0) { return serverContext + url; }
  return url;
}

const VS_SRC = [
  'attribute vec2 aPos;',
  'varying vec2 vUv;',
  'void main() {',
  '  vUv = aPos * 0.5 + 0.5;',
  '  gl_Position = vec4(aPos, 0.0, 1.0);',
  '}'
].join('\n');

const FS_SRC = [
  '#ifdef GL_FRAGMENT_PRECISION_HIGH',
  'precision highp float;',
  '#else',
  'precision mediump float;',
  '#endif',
  'varying vec2 vUv;',
  'uniform sampler2D uTex;',
  'uniform float uYaw;',
  'uniform float uPitch;',
  'uniform float uFov;',
  'uniform float uAspect;',
  'void main() {',
  '  vec2 p = vUv * 2.0 - 1.0;',
  '  float tanHalf = tan(uFov * 0.5);',
  '  vec3 fwd = vec3(sin(uYaw) * cos(uPitch), sin(uPitch), -cos(uYaw) * cos(uPitch));',
  '  vec3 right = vec3(cos(uYaw), 0.0, sin(uYaw));',
  '  vec3 up = cross(right, fwd);',
  '  vec3 dir = normalize(fwd + right * (p.x * tanHalf * uAspect) + up * (p.y * tanHalf));',
  '  float yaw = atan(dir.x, -dir.z);',
  '  float u = yaw / (2.0 * 3.141592653589793) + 0.5;',
  '  float v = asin(clamp(dir.y, -1.0, 1.0)) / 3.141592653589793 + 0.5;',
  '  gl_FragColor = texture2D(uTex, vec2(u, v));',
  '}'
].join('\n');

export default {
  name: 'PublicSpacePanel',
  data() {
    return {
      loading: true,
      error: '',
      spaces: [],
      currentSpaceId: null,
      yaw: 0,
      pitch: 0,
      fov: 75,
      autoRotate: false,
      dragging: false,
      webglOk: true,
      textureReady: false,
      panoramaFailed: false,
      panoramaSrc: '',
      selectedHotspot: null,
      projected: []
    };
  },
  computed: {
    currentIndex() {
      return this.spaces.findIndex(s => String(s.id) === String(this.currentSpaceId));
    },
    currentSpace() {
      return this.spaces.find(s => String(s.id) === String(this.currentSpaceId)) || null;
    },
    currentHotspots() {
      const s = this.currentSpace;
      if (!s) { return []; }
      return (s.hotspots || []).filter(h => h.status !== '停用');
    }
  },
  watch: {
    currentSpaceId(val, old) {
      if (String(val) === String(old)) { return; }
      if (this._viewerReady) { this.onSpaceChange(); }
    }
  },
  mounted() {
    this._loop = this.loop.bind(this);
    this.loadSpaces().then(() => {
      this.$nextTick(() => {
        this.initViewer();
        this._raf = requestAnimationFrame(this._loop);
      });
    });
  },
  beforeUnmount() {
    if (this._raf) { cancelAnimationFrame(this._raf); }
    this.disposeGL();
    if (window.speechSynthesis) { window.speechSynthesis.cancel(); }
  },
  methods: {
    photoUrl,
    async loadSpaces() {
      this.loading = true;
      this.error = '';
      try {
        const res = await api.get('/public-space');
        const d = res.data || {};
        this.spaces = (d.spaces || []).map(s => ({ ...s, hotspots: s.hotspots || [] }));
        if (this.spaces.length) {
          this.currentSpaceId = this.spaces[0].id;
        }
      } catch (e) {
        this.error = e.message || '公共空间加载失败';
      } finally {
        this.loading = false;
      }
    },
    initViewer() {
      this._viewerReady = false;
      const ok = this.initGL();
      if (!ok) {
        this.webglOk = false;
      }
      this.resetView();
      this.loadPanorama();
      this._viewerReady = true;
    },
    disposeGL() {
      try {
        if (this._gl) {
          if (this._tex) { this._gl.deleteTexture(this._tex); }
          if (this._buf) { this._gl.deleteBuffer(this._buf); }
          if (this._prog) { this._gl.deleteProgram(this._prog); }
        }
      } catch (e) { /* ignore */ }
      this._gl = null;
      this._tex = null;
      this._buf = null;
      this._prog = null;
      this._loc = null;
    },
    compile(gl, type, src) {
      const sh = gl.createShader(type);
      gl.shaderSource(sh, src);
      gl.compileShader(sh);
      if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) {
        const msg = gl.getShaderInfoLog(sh);
        gl.deleteShader(sh);
        throw new Error(msg || 'shader compile failed');
      }
      return sh;
    },
    initGL() {
      const canvas = this.$refs.canvas;
      if (!canvas) { return false; }
      let gl = null;
      try {
        gl = canvas.getContext('webgl', { antialias: true, alpha: false })
          || canvas.getContext('experimental-webgl', { antialias: true, alpha: false });
      } catch (e) {
        gl = null;
      }
      if (!gl) { return false; }
      try {
        const vs = this.compile(gl, gl.VERTEX_SHADER, VS_SRC);
        const fs = this.compile(gl, gl.FRAGMENT_SHADER, FS_SRC);
        const prog = gl.createProgram();
        gl.attachShader(prog, vs);
        gl.attachShader(prog, fs);
        gl.linkProgram(prog);
        if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
          throw new Error(gl.getProgramInfoLog(prog) || 'program link failed');
        }
        gl.deleteShader(vs);
        gl.deleteShader(fs);
        const buf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, buf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
        const tex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_2D, tex);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        this._gl = gl;
        this._prog = prog;
        this._buf = buf;
        this._tex = tex;
        this._loc = {
          aPos: gl.getAttribLocation(prog, 'aPos'),
          uTex: gl.getUniformLocation(prog, 'uTex'),
          uYaw: gl.getUniformLocation(prog, 'uYaw'),
          uPitch: gl.getUniformLocation(prog, 'uPitch'),
          uFov: gl.getUniformLocation(prog, 'uFov'),
          uAspect: gl.getUniformLocation(prog, 'uAspect')
        };
        return true;
      } catch (e) {
        this._gl = null;
        return false;
      }
    },
    resetView() {
      const s = this.currentSpace;
      this.yaw = s ? clamp(Number(s.init_yaw) || 0, -180, 180) : 0;
      this.pitch = s ? clamp(Number(s.init_pitch) || 0, -85, 85) : 0;
      this.fov = 75;
      this.autoRotate = false;
    },
    onSpaceChange() {
      this.selectedHotspot = null;
      this.resetView();
      this.loadPanorama();
    },
    loadPanorama() {
      const s = this.currentSpace;
      this._loadSeq = (this._loadSeq || 0) + 1;
      const seq = this._loadSeq;
      this.textureReady = false;
      this.panoramaFailed = false;
      if (!s) {
        this.panoramaSrc = '';
        return;
      }
      const url = photoUrl(s.panorama_url);
      this.panoramaSrc = url;
      const img = new Image();
      img.onload = () => {
        if (seq !== this._loadSeq) { return; }
        if (this._gl && this._tex) {
          try {
            const gl = this._gl;
            gl.bindTexture(gl.TEXTURE_2D, this._tex);
            gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
            gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
            this.textureReady = true;
          } catch (e) {
            this.panoramaFailed = true;
          }
        }
      };
      img.onerror = () => {
        if (seq !== this._loadSeq) { return; }
        this.panoramaFailed = true;
      };
      img.src = url;
    },
    render() {
      const gl = this._gl;
      const canvas = this.$refs.canvas;
      if (!gl || !canvas) { return; }
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const cw = canvas.clientWidth || 640;
      const ch = canvas.clientHeight || 360;
      const w = Math.max(1, Math.round(cw * dpr));
      const h = Math.max(1, Math.round(ch * dpr));
      if (canvas.width !== w || canvas.height !== h) {
        canvas.width = w;
        canvas.height = h;
      }
      gl.viewport(0, 0, w, h);
      gl.clearColor(0.07, 0.11, 0.09, 1);
      gl.clear(gl.COLOR_BUFFER_BIT);
      if (!this.textureReady) { return; }
      gl.useProgram(this._prog);
      gl.bindBuffer(gl.ARRAY_BUFFER, this._buf);
      gl.enableVertexAttribArray(this._loc.aPos);
      gl.vertexAttribPointer(this._loc.aPos, 2, gl.FLOAT, false, 0, 0);
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, this._tex);
      gl.uniform1i(this._loc.uTex, 0);
      gl.uniform1f(this._loc.uYaw, this.yaw * DEG);
      gl.uniform1f(this._loc.uPitch, this.pitch * DEG);
      gl.uniform1f(this._loc.uFov, this.fov * DEG);
      gl.uniform1f(this._loc.uAspect, w / h);
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    },
    project() {
      if (!this.webglOk) { return; }
      const canvas = this.$refs.canvas;
      if (!canvas) { return; }
      const cw = canvas.clientWidth;
      const ch = canvas.clientHeight;
      if (!cw || !ch) { return; }
      const aspect = cw / ch;
      const yaw = this.yaw * DEG;
      const pitch = this.pitch * DEG;
      const fwd = [Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), -Math.cos(yaw) * Math.cos(pitch)];
      const right = [Math.cos(yaw), 0, Math.sin(yaw)];
      const up = [
        right[1] * fwd[2] - right[2] * fwd[1],
        right[2] * fwd[0] - right[0] * fwd[2],
        right[0] * fwd[1] - right[1] * fwd[0]
      ];
      const tanHalf = Math.tan(this.fov * DEG / 2);
      const list = [];
      let sig = '';
      for (const h of this.currentHotspots) {
        const hy = (Number(h.yaw) || 0) * DEG;
        const hp = (Number(h.pitch) || 0) * DEG;
        const d = [Math.sin(hy) * Math.cos(hp), Math.sin(hp), -Math.cos(hy) * Math.cos(hp)];
        const dz = d[0] * fwd[0] + d[1] * fwd[1] + d[2] * fwd[2];
        if (dz <= 0.03) { continue; }
        const rx = d[0] * right[0] + d[1] * right[1] + d[2] * right[2];
        const uy = d[0] * up[0] + d[1] * up[1] + d[2] * up[2];
        const ndcX = (rx / dz) / (tanHalf * aspect);
        const ndcY = (uy / dz) / tanHalf;
        if (ndcX < -1.12 || ndcX > 1.12 || ndcY < -1.12 || ndcY > 1.12) { continue; }
        const left = Math.round((ndcX * 0.5 + 0.5) * 1000) / 10;
        const top = Math.round((0.5 - ndcY * 0.5) * 1000) / 10;
        list.push({ id: h.id, left, top, raw: h });
        sig += h.id + ':' + left + ':' + top + '|';
      }
      if (sig !== this._projSig) {
        this._projSig = sig;
        this.projected = list;
      }
    },
    loop() {
      this._raf = requestAnimationFrame(this._loop);
      if (!this.webglOk) { return; }
      if (this.autoRotate && !this.dragging) {
        this.yaw = this.normalizeYaw(this.yaw + 0.12);
      }
      this.render();
      this.project();
    },
    normalizeYaw(v) {
      let y = v;
      while (y > 180) { y -= 360; }
      while (y < -180) { y += 360; }
      return y;
    },
    onPointerDown(e) {
      if (e.button !== undefined && e.button !== 0) { return; }
      this.dragging = true;
      this._lastX = e.clientX;
      this._lastY = e.clientY;
      try { this.$refs.canvas.setPointerCapture(e.pointerId); } catch (err) { /* ignore */ }
      if (this.autoRotate) { this.autoRotate = false; }
    },
    onPointerMove(e) {
      if (!this.dragging) { return; }
      const dx = e.clientX - this._lastX;
      const dy = e.clientY - this._lastY;
      this._lastX = e.clientX;
      this._lastY = e.clientY;
      const k = 0.16 * (this.fov / 75);
      this.yaw = this.normalizeYaw(this.yaw - dx * k);
      this.pitch = clamp(this.pitch + dy * k, -80, 80);
    },
    onPointerUp(e) {
      if (!this.dragging) { return; }
      this.dragging = false;
      try { this.$refs.canvas.releasePointerCapture(e.pointerId); } catch (err) { /* ignore */ }
    },
    onWheel(e) {
      this.zoom(e.deltaY > 0 ? 4 : -4);
    },
    zoom(delta) {
      this.fov = clamp(this.fov + delta, 35, 100);
    },
    stepSpace(delta) {
      const idx = this.currentIndex + delta;
      if (idx < 0 || idx >= this.spaces.length) { return; }
      this.goSpace(this.spaces[idx].id);
    },
    goSpace(id) {
      if (id === null || id === undefined || id === '') { return; }
      const s = this.spaces.find(x => String(x.id) === String(id));
      if (!s) { return; }
      if (String(id) === String(this.currentSpaceId)) {
        this.resetView();
        return;
      }
      this.currentSpaceId = s.id;
    },
    selectHotspotFromList(h) {
      this.yaw = this.normalizeYaw(Number(h.yaw) || 0);
      this.pitch = clamp(Number(h.pitch) || 0, -80, 80);
      this.autoRotate = false;
      this.selectedHotspot = h;
    },
    hotChar(type) {
      if (type === '导览') { return '导'; }
      if (type === '隐患') { return '!'; }
      if (type === '设施') { return '设'; }
      return '提';
    },
    typeClass(type) {
      if (type === '导览') { return 'tour'; }
      if (type === '隐患') { return 'hazard'; }
      if (type === '设施') { return 'facility'; }
      return 'tip';
    },
    severityClass(sev) {
      if (sev === '严重') { return 'danger'; }
      if (sev === '较重') { return 'warn'; }
      return 'normal';
    },
    targetHotspotSpaceId(h) {
      if (!h) { return null; }
      if (h.target_space_id) {
        const exists = this.spaces.some(s => String(s.id) === String(h.target_space_id));
        if (exists) { return h.target_space_id; }
      }
      const s = this.currentSpace;
      if (s && s.next_space_id) { return s.next_space_id; }
      const idx = this.currentIndex;
      if (idx >= 0 && idx < this.spaces.length - 1) { return this.spaces[idx + 1].id; }
      return null;
    },
    targetSpaceName(h) {
      const id = this.targetHotspotSpaceId(h);
      const s = this.spaces.find(x => String(x.id) === String(id));
      return s ? s.name : '下一段';
    },
    reportHazard(h) {
      if (!h) { return; }
      const sp = this.currentSpace;
      let content = (h.description || h.title || '');
      content += '（来源：' + (sp ? sp.name : '公共空间') + '全景隐患热点）';
      if (h.severity) { content = '隐患等级：' + h.severity + '。' + content; }
      const payload = {
        title: String(h.title || '公共空间隐患').slice(0, 120),
        content: content.slice(0, 500),
        address: sp ? sp.name : '',
        hotspotId: h.id
      };
      try {
        sessionStorage.setItem('wv_hazard_prefill', JSON.stringify(payload));
      } catch (e) { /* ignore */ }
      if (this.$router) {
        this.$router.push({ path: '/neighbor', query: { repair: '1' } });
      }
    }
  }
};
</script>

<style scoped>
.ps { display: flex; flex-direction: column; gap: 14px; }
.ps-intro { padding: 15px 17px; }
.ps-intro h3 { margin: 0 0 6px; font-size: 18px; color: #21422f; }
.ps-intro p { margin: 0; font-size: 13px; line-height: 1.7; }

.ps-space-bar { display: flex; align-items: stretch; gap: 8px; }
.ps-step {
  flex: 0 0 auto; border: 1px solid #d3e3d9; background: #fff; color: #2c6147;
  border-radius: 11px; padding: 8px 12px; font-size: 13.5px; font-weight: 700; cursor: pointer;
}
.ps-step:disabled { opacity: 0.45; cursor: not-allowed; }
.ps-thumbs {
  flex: 1 1 auto; min-width: 0; display: flex; gap: 8px; overflow-x: auto;
  padding-bottom: 2px; scrollbar-width: thin;
}
.ps-thumb {
  flex: 0 0 auto; display: flex; align-items: center; gap: 8px; max-width: 250px;
  border: 1px solid #d9e6dd; background: #fff; border-radius: 11px; padding: 5px 11px 5px 5px;
  cursor: pointer; color: #41584b; font-size: 12.5px; font-weight: 600;
}
.ps-thumb img { width: 54px; height: 36px; border-radius: 7px; object-fit: cover; background: #e7f0ea; flex: 0 0 auto; }
.ps-thumb span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ps-thumb.on { border-color: #2f7d5c; background: #eaf5ef; color: #1f5a40; box-shadow: 0 0 0 2px rgba(47, 125, 92, 0.14); }

.ps-stage {
  position: relative; width: 100%; height: clamp(280px, 46vw, 520px);
  border-radius: 16px; overflow: hidden; background: #12201a;
  border: 1px solid #d5e3da; box-shadow: 0 8px 24px rgba(30, 70, 50, 0.14);
  touch-action: none; user-select: none;
}
.ps-canvas { display: block; width: 100%; height: 100%; cursor: grab; touch-action: none; }
.ps-stage.dragging .ps-canvas { cursor: grabbing; }
.ps-static { display: block; width: 100%; height: 100%; object-fit: cover; }

.ps-hot-layer { position: absolute; inset: 0; pointer-events: none; overflow: hidden; }
.ps-hot {
  position: absolute; transform: translate(-50%, -50%); pointer-events: auto;
  display: flex; flex-direction: column; align-items: center; gap: 3px;
  border: 0; background: transparent; padding: 0; cursor: pointer; color: #fff;
}
.ps-hot i {
  display: flex; align-items: center; justify-content: center;
  width: 34px; height: 34px; border-radius: 50%; font-style: normal; font-size: 14px; font-weight: 800;
  background: rgba(20, 60, 44, 0.86); border: 2px solid #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.35); transition: transform 0.15s ease;
}
.ps-hot span {
  max-width: 132px; padding: 1px 7px; border-radius: 6px; font-size: 11.5px; font-weight: 600;
  line-height: 1.4; background: rgba(15, 28, 22, 0.72); white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.ps-hot:hover i, .ps-hot.on i { transform: scale(1.14); }
.ps-hot.t-tour i { background: #1f7a58; }
.ps-hot.t-hazard i { background: #d9382f; animation: psPulse 1.5s ease-in-out infinite; }
.ps-hot.t-facility i { background: #2f6c9e; }
.ps-hot.t-tip i { background: #b4781a; }
.ps-hot.on span { background: #fff; color: #1e3d2e; }
@keyframes psPulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(217, 56, 47, 0.65), 0 2px 8px rgba(0, 0, 0, 0.35); }
  50% { box-shadow: 0 0 0 9px rgba(217, 56, 47, 0), 0 2px 8px rgba(0, 0, 0, 0.35); }
}

.ps-tools {
  position: absolute; top: 10px; right: 10px; display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 6px;
}
.ps-tools button {
  border: 1px solid rgba(255, 255, 255, 0.4); background: rgba(16, 34, 26, 0.66); color: #fff;
  padding: 5px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; cursor: pointer; backdrop-filter: blur(3px);
}
.ps-tools button.on { background: #2f7d5c; border-color: #7fc4a1; }
.ps-drag-hint {
  position: absolute; left: 12px; bottom: 10px; padding: 3px 9px; border-radius: 999px;
  background: rgba(16, 34, 26, 0.58); color: rgba(255, 255, 255, 0.88); font-size: 11.5px; pointer-events: none;
}
.ps-error-tip, .ps-fallback-tip {
  position: absolute; left: 50%; transform: translateX(-50%); max-width: 90%;
  padding: 7px 14px; border-radius: 10px; font-size: 12.5px; font-weight: 600; text-align: center;
}
.ps-error-tip { top: 12px; background: rgba(180, 40, 30, 0.92); color: #fff; }
.ps-fallback-tip { bottom: 12px; background: rgba(16, 34, 26, 0.82); color: #fff; }

.ps-detail { padding: 15px 17px; border-left: 4px solid #2f7d5c; }
.ps-detail.dt-hazard { border-left-color: #d9382f; background: #fffafa; }
.ps-detail.dt-facility { border-left-color: #2f6c9e; }
.ps-detail.dt-tip { border-left-color: #b4781a; }
.ps-detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.ps-detail-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.ps-detail-title h4 { margin: 0; font-size: 17px; color: #213f31; line-height: 1.45; }
.ps-dtype { padding: 2px 9px; border-radius: 6px; font-size: 12px; font-weight: 700; color: #fff; }
.ps-dtype.t-tour { background: #1f7a58; }
.ps-dtype.t-hazard { background: #d9382f; }
.ps-dtype.t-facility { background: #2f6c9e; }
.ps-dtype.t-tip { background: #b4781a; }
.ps-close { border: 0; background: #f0f4f1; color: #5b6d63; width: 28px; height: 28px; border-radius: 50%; font-size: 19px; line-height: 1; cursor: pointer; flex: 0 0 auto; }
.ps-detail-desc { margin: 9px 0; color: #3d5447; font-size: 14.5px; line-height: 1.8; white-space: pre-wrap; }
.ps-detail-meta { display: flex; flex-wrap: wrap; gap: 6px 16px; font-size: 12.5px; color: #63766b; }
.ps-detail-meta b { color: #2f5845; }
.sev-danger { color: #c22e22 !important; }
.sev-warn { color: #b16610 !important; }
.sev-normal { color: #4c6a5a !important; }
.ps-detail-actions { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 12px; }
.ps-detail-actions .btn { text-decoration: none; display: inline-flex; align-items: center; }

.ps-list { padding: 15px 17px; }
.ps-list-head { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: 4px 12px; margin-bottom: 10px; }
.ps-list-head h4 { margin: 0; font-size: 16px; color: #21422f; }
.ps-list-head .muted { font-size: 12.5px; }
.ps-list-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.ps-list-item {
  display: flex; flex-direction: column; align-items: flex-start; gap: 4px; text-align: left;
  border: 1px solid #dde9e2; background: #fff; border-radius: 12px; padding: 11px 13px;
  cursor: pointer; color: #34503f; transition: all 0.15s ease;
}
.ps-list-item:hover { border-color: #9cc9b0; background: #f7fbf8; }
.ps-list-item.on { border-color: #2f7d5c; box-shadow: 0 0 0 2px rgba(47, 125, 92, 0.13); background: #f4faf6; }
.ps-li-type { padding: 1px 8px; border-radius: 6px; font-size: 11.5px; font-weight: 700; color: #fff; }
.ps-list-item.t-tour .ps-li-type { background: #1f7a58; }
.ps-list-item.t-hazard .ps-li-type { background: #d9382f; }
.ps-list-item.t-facility .ps-li-type { background: #2f6c9e; }
.ps-list-item.t-tip .ps-li-type { background: #b4781a; }
.ps-list-item b { font-size: 15px; line-height: 1.45; color: #213f31; }
.ps-list-item small { font-size: 12.5px; line-height: 1.65; color: #62756a; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.ps-li-sev, .ps-li-linked { font-style: normal; font-size: 12px; font-weight: 700; color: #b3261c; }
.ps-li-linked { color: #2c648c; }

@media (max-width: 700px) {
  .ps-list-grid { grid-template-columns: 1fr; }
  .ps-stage { height: clamp(250px, 64vw, 380px); }
  .ps-space-bar { flex-wrap: wrap; }
  .ps-thumbs { order: 3; flex-basis: 100%; }
  .ps-step { flex: 1 1 0; }
  .ps-hot span { max-width: 96px; font-size: 11px; }
  .ps-hot i { width: 31px; height: 31px; font-size: 13px; }
  .ps-tools { top: 6px; right: 6px; gap: 4px; }
  .ps-tools button { padding: 4px 8px; font-size: 11.5px; }
  .ps-drag-hint { font-size: 11px; left: 8px; bottom: 8px; }
}
</style>
