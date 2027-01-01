<template>
  <div class="page">
    <h2 class="page-title">用户与权限（RBAC）</h2>

    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-input v-model="keyword" placeholder="账号 / 姓名 / 电话" clearable style="width:240px"
                    @keyup.enter="load" />
          <el-select v-model="role" placeholder="全部角色" clearable style="width:150px" @change="load">
            <el-option v-for="r in roles" :key="r.value" :label="r.label" :value="r.value" />
          </el-select>
          <el-button @click="load">查询</el-button>
        </div>
        <el-button type="primary" @click="openCreate">新建用户</el-button>
      </div>

      <el-table :data="list" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="账号" width="130" />
        <el-table-column prop="realName" label="姓名" width="110" />
        <el-table-column prop="phone" label="电话" width="130" />
        <el-table-column label="角色" width="110">
          <template #default="{ row }">{{ roleName(row.role) }}</template>
        </el-table-column>
        <el-table-column prop="gridName" label="网格" width="120" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="160" />
        <el-table-column label="操作" width="190">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" :type="row.status === 1 ? 'warning' : 'success'"
                       @click="toggle(row)">{{ row.status === 1 ? '停用' : '启用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑用户' : '新建用户'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="账号">
          <el-input v-model="form.username" :disabled="!!form.id" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password
                    :placeholder="form.id ? '留空表示不修改' : '初始密码'" />
        </el-form-item>
        <el-form-item label="姓名"><el-input v-model="form.realName" /></el-form-item>
        <el-form-item label="电话"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width:100%">
            <el-option v-for="r in roles" :key="r.value" :label="r.label" :value="r.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="网格"><el-input v-model="form.gridName" /></el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';

const EMPTY = () => ({
  id: 0, username: '', password: '', realName: '', phone: '',
  role: 'VOLUNTEER', gridName: '', status: 1
});

export default {
  data() {
    return {
      list: [], keyword: '', role: '', dialog: false, form: EMPTY(),
      roles: [
        { value: 'ADMIN', label: '社区管理员' },
        { value: 'GRID', label: '网格员' },
        { value: 'VOLUNTEER', label: '居民' },
        { value: 'EXPERT', label: '社区能人' },
        { value: 'FAMILY', label: '家属' },
        { value: 'PROVIDER', label: '服务商' },
        { value: 'ELDER', label: '老人' }
      ]
    };
  },
  mounted() { this.load(); },
  methods: {
    roleName(v) {
      const r = this.roles.find(x => x.value === v);
      return r ? r.label : v;
    },
    async load() {
      const res = await api.get('/admin/users', { keyword: this.keyword, role: this.role });
      this.list = res.data || [];
    },
    openCreate() { this.form = EMPTY(); this.dialog = true; },
    openEdit(row) { this.form = Object.assign(EMPTY(), row, { password: '' }); this.dialog = true; },
    async save() {
      if (!this.form.username) { this.$message.warning('请填写账号'); return; }
      const res = this.form.id
        ? await api.put('/admin/users', this.form)
        : await api.post('/admin/users', this.form);
      this.$message.success(res.msg);
      this.dialog = false;
      await this.load();
    },
    async toggle(row) {
      const res = await api.put('/admin/users', { id: row.id, status: row.status === 1 ? 0 : 1 });
      this.$message.success(res.msg);
      await this.load();
    }
  }
};
</script>
