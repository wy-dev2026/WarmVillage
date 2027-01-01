<template>
  <div class="page">
    <div class="dashboard-head">
      <div>
        <span class="page-kicker">社区运行总览</span>
        <h2>数据驾驶舱</h2>
        <p>实时掌握老人守护、社区服务和邻里互助情况</p>
      </div>
      <span class="dashboard-date">{{ today }}</span>
    </div>
    <div class="grid stats-grid">
      <div class="card stat" v-for="c in cards" :key="c.label" :style="{ '--stat-color': c.color }">
        <span class="stat-icon" aria-hidden="true">{{ c.icon }}</span>
        <div><span class="stat-label">{{ c.label }}</span><span class="num">{{ c.value }}</span></div>
      </div>
    </div>

    <el-row :gutter="18">
      <el-col :xs="24" :lg="14">
        <div class="card chart-card">
          <h3>近 7 日外呼 / 接通 / 异常趋势</h3>
          <div ref="lineRef" style="height:300px"></div>
        </div>
      </el-col>
      <el-col :xs="24" :lg="10">
        <div class="card chart-card">
          <h3>外呼判定分布</h3>
          <div ref="pieRef" style="height:300px"></div>
        </div>
      </el-col>
    </el-row>

    <div class="card events-card">
      <div class="card-head"><h3>待处理事件（未闭环）</h3><span class="event-count">{{ events.length }} 项待处理</span></div>
      <el-table :data="events" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="elderlyName" label="老人" width="100" />
        <el-table-column label="级别" width="80">
          <template #default="{ row }">L{{ row.level }} {{ row.path }}链</template>
        </el-table-column>
        <el-table-column prop="triggerCondition" label="触发条件" />
        <el-table-column prop="targetType" label="对象" width="90" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="deadline" label="超时时间" width="160" />
      </el-table>
      <p v-if="!events.length" class="muted">暂无未闭环事件，社区平安状况良好。</p>
    </div>
  </div>
</template>

<script>
import { ref, onMounted, nextTick } from 'vue';
import api from '../api';
import * as echarts from 'echarts';

export default {
  setup() {
    const lineRef = ref(null);
    const pieRef = ref(null);
    const cards = ref([]);
    const events = ref([]);
    const today = new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' });
    let lineChart = null;
    let pieChart = null;

    async function load() {
      const res = await api.get('/admin/stats');
      const d = res && res.data;
      if (!d || !d.cards) {
        cards.value = [];
        events.value = [];
        return;
      }
      const c = d.cards;
      cards.value = [
        { label: '老人档案', value: c.elderly, color: '#397a83', icon: '老' },
        { label: '今日应呼', value: c.todayCalls, color: '#4b7bb5', icon: '呼' },
        { label: '今日接通', value: c.todayAnswers, color: '#2c9477', icon: '通' },
        { label: '今日异常', value: c.todayAbnormal, color: '#c65a57', icon: '警' },
        { label: '未闭环事件', value: c.openEvents, color: '#c88742', icon: '事' },
        { label: '急救工单(今日)', value: c.todayTickets, color: '#b74e4c', icon: '急' },
        { label: '报名中活动', value: c.activities, color: '#388e9d', icon: '活' },
        { label: '短信/语音(模拟)', value: c.sms + '/' + c.tts, color: '#5c7ca8', icon: '讯' }
      ];
      events.value = d.pendingEvents || [];

      await nextTick();
      if (lineRef.value) {
        if (lineChart) lineChart.dispose();
        lineChart = echarts.init(lineRef.value);
        lineChart.setOption({
          tooltip: { trigger: 'axis' },
          legend: { data: ['应呼', '接通', '异常'] },
          xAxis: { type: 'category', data: d.trend.days },
          yAxis: { type: 'value', minInterval: 1 },
          series: [
            { name: '应呼', type: 'line', smooth: true, data: d.trend.calls },
            { name: '接通', type: 'line', smooth: true, data: d.trend.answers },
            { name: '异常', type: 'line', smooth: true, data: d.trend.abnormal, itemStyle: { color: '#f5222d' } }
          ]
        });
      }
      if (pieRef.value) {
        if (pieChart) pieChart.dispose();
        pieChart = echarts.init(pieRef.value);
        const colors = { '正常': '#2f9e44', '关注': '#fa8c16', '无回应': '#1f6feb', '紧急': '#f5222d', '待判定': '#9aa5b1' };
        const judgeData = (d.judgeDist || []).map(x => ({
          name: x.name, value: x.value, itemStyle: { color: colors[x.name] || '#8c8c8c' }
        }));
        pieChart.setOption({
          tooltip: { trigger: 'item' },
          legend: { bottom: 0 },
          series: [{
            type: 'pie', radius: ['40%', '65%'],
            data: judgeData
          }]
        });
      }
    }

    onMounted(load);
    return { lineRef, pieRef, cards, events, today };
  }
};
</script>
