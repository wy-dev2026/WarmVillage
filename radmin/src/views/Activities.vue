<template>
  <div class="page">
    <h2 class="page-title">社区活动与反诈科普（发布 · 报名 · 签到）</h2>

    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-select v-model="type" placeholder="全部类型" clearable style="width:150px" @change="load">
            <el-option label="社区活动" value="社区活动" />
            <el-option label="反诈科普" value="反诈科普" />
          </el-select>
          <el-select v-model="status" placeholder="全部状态" clearable style="width:140px" @change="load">
            <el-option label="报名中" value="报名中" />
            <el-option label="已结束" value="已结束" />
            <el-option label="草稿" value="草稿" />
          </el-select>
        </div>
        <div class="flex">
          <el-button v-if="isAdmin" type="primary" @click="openCreate">发布活动</el-button>
          <el-button @click="load">刷新</el-button>
        </div>
      </div>
      <el-table :data="list" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="title" label="标题" min-width="180" />
        <el-table-column prop="type" label="类型" width="100" />
        <el-table-column prop="place" label="地点" width="140" />
        <el-table-column prop="startTime" label="开始时间" width="150" />
        <el-table-column prop="endTime" label="结束时间" width="150" />
        <el-table-column label="名额" width="110">
          <template #default="{ row }">{{ row.signupCount || 0 }} / {{ row.quota }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '报名中' ? 'success' : 'info'">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230">
          <template #default="{ row }">
            <el-button size="small" @click="openSignups(row)">报名名单</el-button>
            <el-button v-if="isAdmin" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="isAdmin" size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑活动' : '发布活动'" width="620px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.type" style="width:100%">
            <el-option label="社区活动" value="社区活动" />
            <el-option label="反诈科普" value="反诈科普" />
          </el-select>
        </el-form-item>
        <el-form-item label="地点"><el-input v-model="form.place" /></el-form-item>
        <el-form-item label="开始时间">
          <el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" />
        </el-form-item>
        <el-form-item label="结束时间">
          <el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" />
        </el-form-item>
        <el-form-item label="名额"><el-input-number v-model="form.quota" :min="1" :max="9999" /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width:100%">
            <el-option label="报名中" value="报名中" />
            <el-option label="已结束" value="已结束" />
            <el-option label="草稿" value="草稿" />
          </el-select>
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="form.content" type="textarea" :rows="5" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" :title="'报名名单 · ' + currentTitle" size="560px">
      <el-table :data="signups" size="small" stripe>
        <el-table-column prop="id" label="报名ID" width="80" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="userId" label="用户ID" width="80" />
        <el-table-column prop="signinStatus" label="状态" width="90" />
        <el-table-column prop="signTime" label="报名/签到时间" width="160" />
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button size="small" type="success" :disabled="row.signinStatus === '已签到'"
                       @click="signin(row)">签到</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';

const EMPTY = () => ({
  id: 0, title: '', type: '社区活动', content: '', cover: '',
  startTime: '', endTime: '', place: '', quota: 50, status: '报名中'
});

export default {
  data() {
    return { list: [], type: '', status: '', dialog: false, form: EMPTY(),
             drawer: false, signups: [], currentTitle: '' };
  },
  computed: {
    isAdmin() { return store.user && store.user.role === 'ADMIN'; }
  },
  mounted() { this.load(); },
  methods: {
    async load() {
      const res = await api.get('/admin/activities', { type: this.type, status: this.status });
      this.list = res.data || [];
    },
    openCreate() { this.form = EMPTY(); this.dialog = true; },
    openEdit(row) { this.form = Object.assign(EMPTY(), row); this.dialog = true; },
    async save() {
      if (!this.form.title) { this.$message.warning('请填写标题'); return; }
      const res = this.form.id
        ? await api.put('/admin/activities', this.form)
        : await api.post('/admin/activities', this.form);
      this.$message.success(res.msg);
      this.dialog = false;
      await this.load();
    },
    async remove(row) {
      await this.$confirm('确定删除活动「' + row.title + '」？', '提示', { type: 'warning' });
      const res = await api.del('/admin/activities', { id: row.id });
      this.$message.success(res.msg);
      await this.load();
    },
    async openSignups(row) {
      this.currentTitle = row.title;
      const res = await api.get('/admin/signups', { activityId: row.id });
      this.signups = res.data || [];
      this.drawer = true;
    },
    async signin(row) {
      const res = await api.post('/admin/signups', { signupId: row.id });
      this.$message.success(res.msg);
      await this.openSignups({ id: row.activityId, title: this.currentTitle });
      await this.load();
    }
  }
};
</script>
