<template>
  <div class="page">
    <h2 class="page-title">志愿服务证书（按已认证时长出证）</h2>

    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-select v-model="volunteerId" placeholder="选择志愿者" filterable clearable style="width:240px">
            <el-option v-for="v in volunteers" :key="v.id" :label="v.name + ' ' + v.phone" :value="v.id" />
          </el-select>
          <el-input v-model="title" placeholder="证书名称" style="width:220px" />
          <el-button type="primary" @click="generate">生成证书</el-button>
          <el-button @click="load">刷新</el-button>
        </div>
      </div>

      <el-table :data="list" size="small" stripe>
        <el-table-column prop="certNo" label="证书编号" width="210" />
        <el-table-column prop="volunteerName" label="志愿者" width="120" />
        <el-table-column prop="title" label="证书名称" min-width="160" />
        <el-table-column prop="hours" label="时长(h)" width="100" />
        <el-table-column prop="issueDate" label="发证日期" width="130" />
        <el-table-column label="操作" width="140" fixed="right">
          <template slot-scope="scope">
            <el-button v-if="scope.row.filePath" type="text" @click="open(scope.row)">查看 / 打印</el-button>
            <span v-else class="muted">无文件</span>
          </template>
        </el-table-column>
      </el-table>
      <p class="muted" style="margin-top:12px">
        证书文件在系统 cert 目录生成，点击“查看 / 打印”在新窗口打开 PDF。
      </p>
    </div>
  </div>
</template>

<script>
import api, { serverContext } from '../api';

export default {
  data() {
    return {
      volunteers: [],
      list: [],
      volunteerId: null,
      title: '志愿服务证明'
    };
  },
  async mounted() {
    await this.loadVolunteers();
    this.load();
  },
  methods: {
    async loadVolunteers() {
      try {
        const res = await api.get('/admin/volunteers', { pageSize: 200 });
        this.volunteers = res.data && res.data.list ? res.data.list : [];
      } catch (e) {
        this.$message.error(e.message || '志愿者加载失败');
      }
    },
    async load() {
      try {
        const params = {};
        if (this.volunteerId) params.volunteerId = this.volunteerId;
        const res = await api.get('/certificates', params);
        this.list = res.data && res.data.list ? res.data.list : [];
      } catch (e) {
        this.$message.error(e.message || '证书加载失败');
      }
    },
    async generate() {
      if (!this.volunteerId) {
        this.$message.warning('请先选择志愿者');
        return;
      }
      try {
        const res = await api.post('/certificates', { volunteerId: this.volunteerId, title: this.title });
        this.$message.success('证书已生成：' + (res.data ? res.data.certNo : ''));
        this.load();
      } catch (e) {
        this.$message.error(e.message || '生成失败');
      }
    },
    open(row) {
      window.open((serverContext || '') + row.filePath, '_blank');
    }
  }
};
</script>
