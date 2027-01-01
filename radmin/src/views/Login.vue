<template>
  <div class="login-wrap">
    <div class="login-box">
      <div class="login-brand"><span class="admin-logo">暖</span><span>温暖社区 · 智慧治理</span></div>
      <h1>社区智慧服务平台</h1>
      <p class="login-sub">管理工作台 · 让服务更高效，让关怀更及时</p>
      <el-form :model="form" @submit.prevent>
        <el-form-item>
          <el-input v-model="form.username" placeholder="账号" size="large" clearable />
        </el-form-item>
        <el-form-item>
          <el-input v-model="form.password" type="password" placeholder="密码" size="large"
                    show-password @keyup.enter="submit" />
        </el-form-item>
        <el-button type="primary" size="large" style="width:100%" :loading="loading" @click="submit">
          登 录
        </el-button>
        <div class="login-demo">管理员：admin / admin123<br />网格员：grid01 / grid123</div>
      </el-form>
    </div>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';

export default {
  data() {
    return { form: { username: 'admin', password: 'admin123' }, loading: false };
  },
  methods: {
    async submit() {
      this.loading = true;
      try {
        const res = await api.post('/auth/login', this.form);
        store.save(res.data);
        this.$router.replace('/dashboard');
      } catch (e) {
        this.$message.error(e.message);
      } finally {
        this.loading = false;
      }
    }
  }
};
</script>
