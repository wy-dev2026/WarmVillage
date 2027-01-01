<template>
  <div class="page">
    <h2 class="page-title">台账报表（日 / 周 · 定时物化 · 可导出 CSV）</h2>

    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-radio-group v-model="type" @change="load">
            <el-radio-button label="daily">日台账</el-radio-button>
            <el-radio-button label="weekly">周台账</el-radio-button>
          </el-radio-group>
          <el-date-picker v-if="type === 'daily'" v-model="range" type="daterange"
                          value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期"
                          style="width:280px" @change="load" />
        </div>
        <div class="flex">
          <el-button type="primary" @click="generate">生成{{ type === 'daily' ? '日' : '周' }}台账</el-button>
          <el-button @click="exportCsv">导出 CSV</el-button>
          <el-button @click="load">刷新</el-button>
        </div>
      </div>

      <el-table v-if="type === 'daily'" :data="daily" size="small" stripe>
        <el-table-column prop="statDate" label="日期" width="150" />
        <el-table-column prop="callCount" label="应呼" width="80" />
        <el-table-column prop="answerCount" label="接通" width="80" />
        <el-table-column prop="abnormalCount" label="异常" width="80" />
        <el-table-column prop="maxResponseLevel" label="最高级别" width="100" />
        <el-table-column prop="handledCount" label="处置完成" width="100" />
        <el-table-column prop="unclosedCount" label="未闭环" width="90" />
        <el-table-column prop="generatedAt" label="生成时间" width="160" />
      </el-table>

      <el-table v-else :data="weekly" size="small" stripe>
        <el-table-column prop="weekStart" label="周起始" width="150" />
        <el-table-column prop="weekEnd" label="周结束" width="150" />
        <el-table-column prop="callCount" label="应呼" width="80" />
        <el-table-column prop="answerCount" label="接通" width="80" />
        <el-table-column prop="abnormalCount" label="异常" width="80" />
        <el-table-column prop="maxResponseLevel" label="最高级别" width="100" />
        <el-table-column prop="handledCount" label="处置完成" width="100" />
        <el-table-column prop="unclosedCount" label="未闭环" width="90" />
      </el-table>

      <p class="muted" style="margin-top:12px">
        台账为定时物化快照（每日 23:30 / 每周日），明细可通过外呼记录与响应事件追溯。
      </p>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return { type: 'daily', daily: [], weekly: [], range: [] };
  },
  mounted() { this.load(); },
  methods: {
    async load() {
      const params = { type: this.type };
      if (this.type === 'daily' && this.range && this.range.length === 2) {
        params.from = this.range[0];
        params.to = this.range[1];
      }
      const res = await api.get('/admin/ledgers', params);
      if (this.type === 'daily') this.daily = res.data || [];
      else this.weekly = res.data || [];
      this.$forceUpdate();
    },
    async generate() {
      const body = { type: this.type };
      if (this.range && this.range.length === 2) body.date = this.range[1];
      const res = await api.post('/admin/ledgers', body);
      this.$message.success(res.msg);
      await this.load();
    },
    async exportCsv() {
      const blob = await api.download('/admin/ledgers', { export: this.type });
      const url = URL.createObjectURL(new Blob([blob], { type: 'text/csv;charset=utf-8' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = 'ledger_' + this.type + '.csv';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    }
  }
};
</script>
