<template>
  <div class="page">
    <h2 class="page-title">工单列表</h2>

    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-select v-model="query.type" placeholder="全部类型" clearable style="width:150px" @change="load">
            <el-option v-for="t in TYPES" :key="t.key" :label="t.name" :value="t.key" />
          </el-select>
          <el-checkbox v-model="query.onlyOpen" @change="load">只看未闭环</el-checkbox>
          <el-button type="primary" @click="load">筛选</el-button>
          <el-button @click="reset">重置</el-button>
        </div>
        <span class="muted">按时间倒序，最多 100 条</span>
      </div>

      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="单号" width="80">
          <template #default="{ row }">#{{ row.id }}</template>
        </el-table-column>
        <el-table-column label="类型" width="95">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.typeText }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="内容" min-width="220" show-overflow-tooltip />
        <el-table-column label="位置" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.addr || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="105">
          <template #default="{ row }">
            <el-tag size="small" :type="tagType(row)">{{ row.statusText }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="SLA" width="125">
          <template #default="{ row }">
            <span :class="{ overdue: row.overdue }">{{ row.sla }}</span>
          </template>
        </el-table-column>
        <el-table-column label="提交人" width="110">
          <template #default="{ row }">{{ row.reporter_name || '—' }}</template>
        </el-table-column>
        <el-table-column prop="created_at" label="时间" width="165" />
        <el-table-column label="操作" width="165" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button v-if="row.status === 'PENDING'" link type="success" size="small"
                       @click="move(row, 'ACCEPTED')">接单</el-button>
            <el-button v-if="row.status_group !== 'DONE'" link type="warning" size="small"
                       @click="move(row, 'DONE')">闭环</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="'工单 #' + (detail ? detail.request.id : '')" width="680px">
      <template v-if="detail">
        <div class="flex" style="margin-bottom:14px">
          <el-tag :type="tagType(detail.request)">{{ detail.request.statusText }}</el-tag>
          <el-tag effect="plain">{{ detail.request.typeText }}</el-tag>
          <span class="muted">提交时间：{{ detail.request.created_at }}</span>
        </div>
        <p class="detail-title">{{ detail.request.title }}</p>
        <p class="muted" v-if="detail.request.content">{{ detail.request.content }}</p>
        <div class="kv" v-if="detail.detail.length">
          <template v-for="d in detail.detail" :key="d.k">
            <span class="muted">{{ d.k }}</span><span>{{ d.v }}</span>
          </template>
        </div>
        <h4 class="section">处理进度</h4>
        <el-empty v-if="detail.logs.length === 0" description="暂无进度记录" :image-size="60" />
        <div v-for="l in detail.logs" :key="l.id" class="log-row">
          <span class="muted">{{ l.created_at }}</span>
          <span>{{ l.operator || '系统' }}</span>
          <span class="tag-chain">{{ l.from_status || '—' }} → {{ l.to_status }}</span>
          <span class="muted" v-if="l.note">{{ l.note }}</span>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';

const TYPES = [
  { key: 'MEAL', name: '助餐' },
  { key: 'REPAIR', name: '维修' },
  { key: 'HAZARD', name: '隐患' },
  { key: 'ERRAND', name: '代办' },
  { key: 'CARE', name: '平安守护' }
];

export default {
  data() {
    return {
      TYPES,
      rows: [],
      loading: false,
      query: { type: '', onlyOpen: false },
      dialog: false,
      detail: null
    };
  },
  mounted() {
    this.load();
  },
  methods: {
    tagType(row) {
      const s = String(row.statusText || '');
      if (s.includes('已闭环') || s.includes('正常') || s.includes('确认安全')) return 'success';
      if (s.includes('待') || s.includes('未接通') || s.includes('升级') || s.includes('120')) return 'warning';
      if (s.includes('取消') || s.includes('驳回')) return 'info';
      return 'primary';
    },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/life/requests', {
          type: this.query.type || '',
          onlyopen: this.query.onlyOpen ? 1 : ''
        });
        this.rows = res.data || [];
      } catch (e) {
        alert(e.message);
      } finally {
        this.loading = false;
      }
    },
    reset() {
      this.query = { type: '', onlyOpen: false };
      this.load();
    },
    async openDetail(row) {
      try {
        const res = await api.get('/life/detail', { id: row.id });
        this.detail = res.data;
        this.dialog = true;
      } catch (e) {
        alert(e.message);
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
.detail-title { margin: 0 0 6px; font-size: 16px; font-weight: 600; color: #2d4152; }
.kv { display: grid; grid-template-columns: 110px 1fr; gap: 8px 14px; margin-top: 14px; font-size: 13px; }
.section { margin: 18px 0 8px; font-size: 14px; color: #2d4152; }
.log-row { display: flex; gap: 12px; flex-wrap: wrap; padding: 7px 0; border-bottom: 1px solid #eef2f4; font-size: 13px; }
</style>
