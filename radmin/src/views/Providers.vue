<template>
  <div class="page">
    <h2 class="page-title">服务商管理（第三方准入 · 协议签署 · 状态管理）</h2>
    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-input v-model="keyword" placeholder="公司名称 / 联系人" clearable style="width:240px" @keyup.enter="load" />
          <el-select v-model="status" placeholder="全部状态" clearable style="width:150px" @change="load">
            <el-option v-for="s in statuses" :key="s" :label="s" :value="s" />
          </el-select>
          <el-button @click="load">查询</el-button>
        </div>
        <el-button type="primary" @click="openCreate">新增服务商</el-button>
      </div>
      <el-table :data="list" size="small" stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="companyName" label="公司名称" min-width="170" />
        <el-table-column prop="qualification" label="资质" width="140" />
        <el-table-column prop="serviceScope" label="服务范围" width="130" />
        <el-table-column prop="serviceArea" label="服务区域" width="120" />
        <el-table-column prop="contactName" label="联系人" width="90" />
        <el-table-column prop="contactPhone" label="联系电话" width="130" />
        <el-table-column label="协议" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.agreementStatus === '已签署' ? 'success' : 'warning'">
              {{ row.agreementStatus || '未签署' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="评分" width="80">
          <template #default="{ row }">{{ Number(row.rating || 0).toFixed(1) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="290">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.agreementStatus !== '已签署'" size="small" @click="act(row, 'sign')">签署协议</el-button>
            <el-button v-if="row.status !== '准入'" size="small" type="success" @click="act(row, 'approve')">准入</el-button>
            <el-button v-if="row.status === '准入'" size="small" type="warning" @click="act(row, 'disable')">停用</el-button>
            <el-button v-if="row.status !== '退出'" size="small" type="danger" @click="act(row, 'reject')">退出</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑服务商' : '新增服务商'" width="620px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="公司名称"><el-input v-model="form.companyName" /></el-form-item>
        <el-form-item label="资质"><el-input v-model="form.qualification" /></el-form-item>
        <el-form-item label="服务范围"><el-input v-model="form.serviceScope" /></el-form-item>
        <el-form-item label="服务区域"><el-input v-model="form.serviceArea" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="form.contactName" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="form.contactPhone" /></el-form-item>
        <el-form-item label="评分">
          <el-input-number v-model="form.rating" :min="0" :max="5" :step="0.1" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';

const EMPTY = () => ({
  id: 0, companyName: '', qualification: '', serviceScope: '', serviceArea: '',
  contactName: '', contactPhone: '', rating: 5.0
});

export default {
  data() {
    return {
      list: [], keyword: '', status: '', dialog: false, form: EMPTY(),
      statuses: ['待审核', '准入', '退出', '停用']
    };
  },
  mounted() { this.load(); },
  methods: {
    async load() {
      const res = await api.get('/admin/providers', { keyword: this.keyword, status: this.status });
      this.list = res.data || [];
    },
    statusType(s) {
      if (s === '准入') return 'success';
      if (s === '退出' || s === '停用') return 'danger';
      return 'warning';
    },
    openCreate() { this.form = EMPTY(); this.dialog = true; },
    openEdit(row) { this.form = Object.assign(EMPTY(), row); this.dialog = true; },
    async save() {
      if (!this.form.companyName) { this.$message.warning('请填写公司名称'); return; }
      const res = this.form.id
        ? await api.put('/admin/providers', this.form)
        : await api.post('/admin/providers', this.form);
      this.$message.success(res.msg);
      this.dialog = false;
      await this.load();
    },
    async act(row, action) {
      const labels = { sign: '签署协议', approve: '准入', reject: '退出', disable: '停用' };
      await this.$confirm(`确认对「${row.companyName}」执行${labels[action]}？`, '提示', { type: 'warning' });
      const res = await api.post('/admin/providers', { action, id: row.id });
      this.$message.success(res.msg);
      await this.load();
    }
  }
};
</script>
