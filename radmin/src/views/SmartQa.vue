<template>
  <div class="page">
    <h2 class="page-title">智能客服（规则优先 · 大模型兜底 · 白名单防幻觉）</h2>

    <div class="card">
      <div class="chat-box">
        <div v-for="(m, i) in messages" :key="i" :class="['msg', m.role]">
          <div class="bubble">
            <div class="who">
              {{ m.role === 'user' ? '我' : '智能客服' }}
              <el-tag v-if="m.hitType" size="small" style="margin-left:8px">{{ m.hitType }}</el-tag>
            </div>
            <div class="text">{{ m.text }}</div>
          </div>
        </div>
      </div>

      <div class="hot">
        <span class="muted">热门问题：</span>
        <el-button v-for="(q, i) in hot" :key="i" size="small" plain @click="ask(q)">{{ q }}</el-button>
      </div>

      <div class="flex" style="margin-top:12px">
        <el-input v-model="question" placeholder="请输入您的问题，例如：怎么申请居家养老补贴？"
                  @keyup.enter="ask()" />
        <el-button type="primary" :loading="loading" @click="ask()">发送</el-button>
      </div>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return { hot: [], messages: [], question: '', loading: false };
  },
  mounted() { this.loadHot(); },
  methods: {
    async loadHot() {
      const res = await api.get('/smartqa');
      this.hot = res.data || [];
    },
    async ask(text) {
      const q = (text || this.question || '').trim();
      if (!q) { this.$message.warning('请输入问题'); return; }
      this.messages.push({ role: 'user', text: q });
      this.question = '';
      this.loading = true;
      try {
        const res = await api.post('/smartqa', { question: q });
        this.messages.push({ role: 'bot', text: res.data.answer, hitType: res.data.hitType });
      } catch (e) {
        this.messages.push({ role: 'bot', text: e.message });
      } finally {
        this.loading = false;
        this.$nextTick(() => {
          const box = document.querySelector('.chat-box');
          if (box) box.scrollTop = box.scrollHeight;
        });
      }
    }
  }
};
</script>

<style scoped>
.chat-box { height: 420px; overflow-y: auto; background: #f7f9fc; border-radius: 10px; padding: 16px; }
.msg { display: flex; margin-bottom: 12px; }
.msg.user { justify-content: flex-end; }
.bubble { max-width: 72%; background: #fff; border-radius: 10px; padding: 10px 14px; box-shadow: 0 2px 8px rgba(0,0,0,.05); }
.msg.user .bubble { background: #1f6feb; color: #fff; }
.who { font-size: 12px; opacity: .8; margin-bottom: 4px; }
.text { white-space: pre-wrap; line-height: 1.7; }
.hot { margin-top: 14px; display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
</style>
