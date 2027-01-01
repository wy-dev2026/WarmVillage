<template>
  <div class="page">
    <h2 class="page-title">家属联系人（分级通知 · 紧急联络）</h2>
    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-select v-model="elderlyId" placeholder="请选择老人" filterable clearable style="width:260px" @change="load">
            <el-option v-for="e in elders" :key="e.id" :label="e.name + '（' + (e.phone || '无电话') + '）'" :value="e.id" />
          </el-select>
          <el-button @click="load">刷新</el-button>
        </div>
        <el-button type="primary" :disabled="!elderlyId" @click="openCreate">新增联系人</el-button>
      </div>
      <el-table :data="list" size="small" stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="name" label="姓名" width="110" />
        <el-table-column prop="relation" label="关系" width="100" />
        <el-table-column prop="phone" label="电话" width="140" />
        <el-table-column label="优先级" width="90">
          <template #default="{ row }">{{ row.priority || 1 }}</template>
        </el-table-column>
        <el-table-column label="主要联系人" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.isPrimary === 1 ? 'success' : 'info'">
              {{ row.isPrimary === 1 ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="160" />
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑联系人' : '新增联系人'" width="520px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="姓名"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="关系">
          <el-select v-model="form.relation" style="width:100%">
            <el-option v-for="r in relations" :key="r" :label="r" :value="r" />
          </el-select>
        </el-form-item>
        <el-form-item label="电话"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="form.priority" :min="1" :max="99" />
        </el-form-item>
        <el-form-item label="主要联系人">
          <el-switch v-model="form.isPrimary" :active-value="1" :inactive-value="0" />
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
  id: 0, name: '', relation: '子女', phone: '', priority: 1, isPrimary: 0
});

export default {
  data() {
    return {
      list: [], elders: [], elderlyId: null, dialog: false, form: EMPTY(),
      relations: ['配偶', '子女', '父母', '兄弟姐妹', '邻居', '护工', '其他']
    };
  },
  async mounted() {
    const res = await api.get('/admin/elderly');
    this.elders = res.data || [];
    if (this.elders.length) this.elderlyId = this.elders[0].id;
    await this.load();
  },
  methods: {
    async load() {
      if (!this.elderlyId) { this.list = []; return; }
      const res = await api.get('/admin/contacts', { elderlyId: this.elderlyId });
      this.list = res.data || [];
    },
    openCreate() { this.form = EMPTY(); this.dialog = true; },
    openEdit(row) { this.form = Object.assign(EMPTY(), row); this.dialog = true; },
    async save() {
      if (!this.form.name || !this.form.phone) { this.$message.warning('请填写姓名和电话'); return; }
      const body = Object.assign({}, this.form, { elderlyId: this.elderlyId });
      const res = this.form.id
        ? await api.put('/admin/contacts', body)
        : await api.post('/admin/contacts', body);
      this.$message.success(res.msg);
      this.dialog = false;
      await this.load();
    },
    async remove(row) {
      await this.$confirm(`确认删除联系人「${row.name}」？`, '提示', { type: 'warning' });
      const res = await api.del('/admin/contacts', { id: row.id });
      this.$message.success(res.msg);
      await this.load();
    }
  }
};
</script>
