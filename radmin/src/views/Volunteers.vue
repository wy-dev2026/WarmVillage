<template>
  <div class="page">
    <h2 class="page-title">志愿服务（志愿者名册 · 服务记录认证）</h2>

    <div class="card">
      <div class="table-toolbar">
        <el-radio-group v-model="tab" @change="load">
          <el-radio-button label="volunteers">志愿者</el-radio-button>
          <el-radio-button label="records">服务记录</el-radio-button>
        </el-radio-group>
        <div class="flex">
          <el-input v-if="tab === 'volunteers'" v-model="keyword" placeholder="姓名 / 电话 / 技能"
                    clearable style="width:220px" @keyup.enter.native="load" />
          <el-select v-else v-model="volunteerId" placeholder="全部志愿者" clearable filterable style="width:200px">
            <el-option v-for="v in volunteers" :key="v.id" :label="v.name + ' ' + v.phone" :value="v.id" />
          </el-select>
          <el-select v-if="tab === 'records'" v-model="status" placeholder="全部状态" clearable style="width:140px">
            <el-option label="待认证" value="待认证" />
            <el-option label="已认证" value="已认证" />
            <el-option label="已驳回" value="已驳回" />
          </el-select>
          <el-button type="primary" @click="load">查询</el-button>
        </div>
      </div>

      <el-table v-if="tab === 'volunteers'" :data="volunteers" size="small" stripe>
        <el-table-column prop="name" label="姓名" width="120" />
        <el-table-column prop="phone" label="电话" width="150" />
        <el-table-column prop="skill" label="技能" min-width="180" />
        <el-table-column prop="totalHours" label="累计时长(h)" width="120" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="createdAt" label="注册时间" width="170" />
      </el-table>

      <el-table v-else :data="records" size="small" stripe>
        <el-table-column prop="volunteerName" label="志愿者" width="120" />
        <el-table-column prop="title" label="服务内容" min-width="180" />
        <el-table-column prop="serviceDate" label="服务日期" width="130" />
        <el-table-column prop="hours" label="时长(h)" width="90" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="verifier" label="认证人" width="120" />
        <el-table-column prop="verifiedAt" label="认证时间" width="170" />
        <el-table-column label="操作" width="180" fixed="right">
          <template slot-scope="scope">
            <template v-if="scope.row.status === '待认证'">
              <el-button type="text" @click="review(scope.row, '已认证')">认证</el-button>
              <el-button type="text" class="danger" @click="review(scope.row, '已驳回')">驳回</el-button>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return {
      tab: 'volunteers',
      volunteers: [],
      records: [],
      keyword: '',
      volunteerId: null,
      status: ''
    };
  },
  mounted() { this.load(); },
  methods: {
    async load() {
      try {
        if (this.tab === 'volunteers') {
          const res = await api.get('/admin/volunteers', { keyword: this.keyword, pageSize: 200 });
          this.volunteers = res.data && res.data.list ? res.data.list : [];
        } else {
          if (!this.volunteers.length) {
            const v = await api.get('/admin/volunteers', { pageSize: 200 });
            this.volunteers = v.data && v.data.list ? v.data.list : [];
          }
          const params = { type: 'records', pageSize: 200 };
          if (this.volunteerId) params.volunteerId = this.volunteerId;
          if (this.status) params.status = this.status;
          const res = await api.get('/admin/volunteers', params);
          this.records = res.data && res.data.list ? res.data.list : [];
        }
      } catch (e) {
        this.$message.error(e.message || '加载失败');
      }
    },
    async review(row, status) {
      let note = '';
      if (status === '已驳回') {
        try {
          const r = await this.$prompt('请填写驳回原因', '驳回服务记录', { inputType: 'textarea' });
          note = r.value || '';
        } catch (e) { return; }
      }
      try {
        const res = await api.post('/admin/volunteers', { recordId: row.id, status, note });
        this.$message.success(status === '已认证'
          ? '认证成功，累计时长 ' + (res.data ? res.data.hours : 0) + ' 小时'
          : '已驳回该服务记录');
        this.load();
      } catch (e) {
        this.$message.error(e.message || '操作失败');
      }
    }
  }
};
</script>
