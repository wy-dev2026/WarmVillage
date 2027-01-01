<template>
  <div class="page">
    <h2 class="page-title">日志中心（审计 · 短信模拟 · 语音播报 · 智能客服）</h2>

    <div class="card">
      <div class="table-toolbar">
        <el-radio-group v-model="type" @change="load">
          <el-radio-button label="audit">审计日志</el-radio-button>
          <el-radio-button label="sms">短信日志</el-radio-button>
          <el-radio-button label="tts">语音播报</el-radio-button>
          <el-radio-button label="ai">智能客服</el-radio-button>
        </el-radio-group>
        <div class="flex">
          <el-input-number v-model="limit" :min="20" :max="200" :step="20" @change="load" />
          <el-button @click="load">刷新</el-button>
        </div>
      </div>

      <el-table v-if="type === 'audit'" :data="rows" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="userId" label="用户ID" width="90" />
        <el-table-column prop="action" label="动作" width="140" />
        <el-table-column prop="detail" label="详情" min-width="240" />
        <el-table-column prop="ip" label="IP" width="140" />
        <el-table-column prop="createdAt" label="时间" width="160" />
      </el-table>

      <el-table v-else-if="type === 'sms'" :data="rows" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="phone" label="手机号" width="130" />
        <el-table-column prop="scene" label="场景" width="120" />
        <el-table-column prop="content" label="内容" min-width="260" />
        <el-table-column prop="status" label="状态" width="120" />
        <el-table-column prop="createdAt" label="时间" width="160" />
      </el-table>

      <el-table v-else-if="type === 'tts'" :data="rows" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="elderlyId" label="老人ID" width="90" />
        <el-table-column prop="text" label="播报文本" min-width="280" />
        <el-table-column prop="channel" label="通道" width="120" />
        <el-table-column prop="status" label="状态" width="120" />
        <el-table-column prop="createdAt" label="时间" width="160" />
      </el-table>

      <el-table v-else :data="rows" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="userId" label="用户ID" width="90" />
        <el-table-column prop="question" label="问题" min-width="200" />
        <el-table-column prop="answer" label="回答" min-width="260" />
        <el-table-column prop="hitType" label="命中方式" width="120" />
        <el-table-column prop="createdAt" label="时间" width="160" />
      </el-table>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return { type: 'audit', limit: 100, rows: [] };
  },
  mounted() { this.load(); },
  methods: {
    async load() {
      const res = await api.get('/admin/logs', { type: this.type, limit: this.limit });
      this.rows = res.data || [];
    }
  }
};
</script>
