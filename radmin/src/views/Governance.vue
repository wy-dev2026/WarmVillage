<template>
  <div class="page">
    <h2 class="page-title">社区治理 · 问题清单</h2>

    <div class="grid stats-grid">
      <div class="card stat" v-for="c in cards" :key="c.label" :style="{ '--stat-color': c.color }">
        <span class="stat-icon" aria-hidden="true">{{ c.icon }}</span>
        <div><span class="stat-label">{{ c.label }}</span><span class="num">{{ c.value }}</span></div>
      </div>
    </div>

    <div class="card">
      <div class="table-toolbar">
        <h3 class="card-title" style="margin:0">⚠️ 已超时工单（Top 10）</h3>
        <span class="muted">共 {{ d.overdueCount || 0 }} 条超时未闭环</span>
      </div>
      <el-table v-loading="loading" :data="d.overdue || []" size="small" stripe>
        <el-table-column label="单号" width="80">
          <template #default="{ row }">#{{ row.id }}</template>
        </el-table-column>
        <el-table-column label="类型" width="95">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.typeText }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="内容" min-width="200" show-overflow-tooltip />
        <el-table-column label="位置" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.addr || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="105">
          <template #default="{ row }">
            <el-tag size="small" type="warning">{{ row.statusText }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="SLA" width="120">
          <template #default="{ row }"><span class="overdue">{{ row.sla }}</span></template>
        </el-table-column>
        <el-table-column label="提交人" width="105">
          <template #default="{ row }">{{ row.reporter_name || '—' }}</template>
        </el-table-column>
        <el-table-column prop="created_at" label="时间" width="165" />
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'PENDING'" link type="success" size="small"
                       @click="move(row, 'ACCEPTED')">接单</el-button>
            <el-button link type="warning" size="small" @click="move(row, 'DONE')">闭环</el-button>
          </template>
        </el-table-column>
      </el-table>
      <p v-if="!(d.overdue || []).length" class="muted">暂无超时工单，响应及时。</p>
    </div>

    <el-row :gutter="18">
      <el-col :xs="24" :lg="12">
        <div class="card">
          <h3 class="card-title">重点关爱名单（连续 3 次未接通）</h3>
          <el-empty v-if="!(d.watch || []).length" description="暂无需要重点关爱的老人" :image-size="60" />
          <div v-else class="flex">
            <el-tag v-for="n in d.watch" :key="n" type="danger" effect="light" size="large">{{ n }}</el-tag>
          </div>
        </div>
      </el-col>
      <el-col :xs="24" :lg="12">
        <div class="card">
          <h3 class="card-title">未闭环工单构成</h3>
          <el-empty v-if="!(d.byType || []).length" description="暂无未闭环工单" :image-size="60" />
          <div v-for="t in d.byType || []" :key="t.type" class="bar-row">
            <span class="bar-label">{{ t.typeText }}</span>
            <div class="bar-track">
              <i :style="{ width: barWidth(t.c) }"></i>
            </div>
            <span class="bar-num">{{ t.c }}</span>
          </div>
        </div>
      </el-col>
    </el-row>

    <div class="card">
      <h3 class="card-title">🔁 复制点位（同一位置 ≥2 次隐患）</h3>
      <el-table :data="d.repeat || []" size="small" stripe>
        <el-table-column prop="point" label="点位" min-width="260" />
        <el-table-column label="隐患次数" width="120">
          <template #default="{ row }"><el-tag size="small" type="danger">{{ row.c }} 次</el-tag></template>
        </el-table-column>
      </el-table>
      <p v-if="!(d.repeat || []).length" class="muted">暂无重复隐患点位。</p>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return {
      loading: false,
      d: {},
      cards: []
    };
  },
  mounted() {
    this.load();
  },
  methods: {
    barWidth(c) {
      const max = Number(this.d.maxc || 1);
      return Math.max(6, Math.round((Number(c) / max) * 100)) + '%';
    },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/life/dashboard');
        const d = res.data || {};
        this.d = d;
        const c = d.counts || {};
        this.cards = [
          { label: '今日新增工单', value: c.todayTotal || 0, color: '#397a83', icon: '新' },
          { label: '未闭环', value: c.openTotal || 0, color: '#c88742', icon: '事' },
          { label: '已超时', value: c.overdue || 0, color: '#c65a57', icon: '超' },
          { label: '今日接通 / 应访', value: (c.careOk || 0) + ' / ' + (c.careToday || 0), color: '#2c9477', icon: '通' }
        ];
      } catch (e) {
        alert(e.message);
      } finally {
        this.loading = false;
      }
    },
    async move(row, to) {
      const label = to === 'ACCEPTED' ? '接单' : '闭环';
      if (!confirm(`确认将工单 #${row.id} ${label}？`)) return;
      try {
        const res = await api.put('/life/move', { id: row.id, to });
        alert(res.msg);
        await this.load();
      } catch (e) {
        alert(e.message);
      }
    }
  }
};
</script>

<style scoped>
.overdue { color: #d9534f; font-weight: 600; }
.bar-row { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.bar-label { flex: 0 0 76px; color: #5a6b78; font-size: 13px; }
.bar-track { flex: 1; height: 16px; border-radius: 999px; background: #eef2f5; overflow: hidden; }
.bar-track i { display: block; height: 100%; border-radius: 999px; background: linear-gradient(90deg, #397a83, #57a2ab); }
.bar-num { flex: 0 0 34px; text-align: right; color: #397a83; font-weight: 700; font-size: 13px; }
</style>
