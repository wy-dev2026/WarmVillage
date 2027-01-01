<template>
  <div class="page">
    <h2 class="page-title">订单总览（服务订单状态与金额）</h2>

    <div class="card">
      <div class="stat-strip">
        <div v-for="s in statuses" :key="s" class="stat-chip">
          <strong>{{ counts[s] || 0 }}</strong><span>{{ s }}</span>
        </div>
      </div>
      <div class="table-toolbar">
        <div class="flex">
          <el-input v-model="keyword" placeholder="订单号 / 老人 / 服务商" clearable style="width:260px"
                    @keyup.enter="load" />
          <el-select v-model="status" placeholder="全部状态" clearable style="width:150px">
            <el-option v-for="s in statuses" :key="s" :label="s" :value="s" />
          </el-select>
          <el-button @click="load">查询</el-button>
        </div>
        <el-button @click="load">刷新</el-button>
      </div>
      <el-table :data="filtered" size="small" stripe>
        <el-table-column prop="orderNo" label="订单号" width="170" />
        <el-table-column prop="elderlyName" label="老人" width="100" />
        <el-table-column prop="elderlyPhone" label="联系电话" width="130" />
        <el-table-column prop="serviceType" label="服务类型" width="120" />
        <el-table-column prop="providerName" label="服务商" min-width="160" />
        <el-table-column label="金额" width="100">
          <template #default="{ row }">¥{{ Number(row.amount || 0).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="payStatus" label="支付" width="90" />
        <el-table-column prop="appointmentTime" label="预约时间" width="160" />
      </el-table>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return {
      list: [], counts: {}, keyword: '', status: '',
      statuses: ['待支付', '待接单', '已接单', '服务中', '待确认', '已完成', '待评价', '已评价', '已取消']
    };
  },
  computed: {
    filtered() {
      const kw = this.keyword.trim().toLowerCase();
      return this.list.filter(r => {
        if (this.status && r.status !== this.status) return false;
        if (!kw) return true;
        return [r.orderNo, r.elderlyName, r.elderlyPhone, r.providerName, r.serviceType]
          .some(v => String(v || '').toLowerCase().includes(kw));
      });
    }
  },
  mounted() { this.load(); },
  methods: {
    async load() {
      const res = await api.get('/admin/orders', { keyword: this.keyword });
      const d = res.data || {};
      this.list = d.list || [];
      this.counts = d.counts || {};
    },
    statusType(s) {
      if (s === '已完成' || s === '已评价') return 'success';
      if (s === '已取消') return 'info';
      if (s === '待支付') return 'warning';
      return 'primary';
    }
  }
};
</script>

<style scoped>
.stat-strip { display: grid; grid-template-columns: repeat(9, minmax(0, 1fr)); gap: 8px; margin-bottom: 12px; }
.stat-chip { padding: 9px 8px; border-radius: 10px; border: 1px solid #e4ece9; background: #fbfcfc; text-align: center; }
.stat-chip strong { display: block; font-size: 18px; color: #216c60; line-height: 1.2; }
.stat-chip span { display: block; font-size: 11px; color: #6b7d76; margin-top: 2px; }
</style>
