<template>
  <div class="login-wrap">
    <div class="login-box">
      <div class="login-brand">
        <span class="brand-mark" aria-hidden="true">暖</span>
        <span>温暖社区 · 智慧服务</span>
      </div>
      <h1>幸福里社区居民服务</h1>
      <p class="sub">平安守护 · 健康提醒 · 便民服务 · 邻里互助</p>

      <div class="field">
        <label>账号 / 手机号</label>
        <input class="input" v-model="form.username" placeholder="请输入账号" autocomplete="username" />
      </div>
      <div class="field">
        <label>密码</label>
        <input class="input" v-model="form.password" type="password" placeholder="请输入密码"
               autocomplete="current-password" @keyup.enter="submit" />
      </div>

      <button class="btn wide" :disabled="loading" @click="submit">{{ loading ? '登录中…' : '登 录' }}</button>

      <p class="login-link-row">还没有账号？<router-link to="/register">立即注册</router-link></p>
      <div class="login-demo">
        老人：13800000001 / elder123　家属：fam01 / family123<br />
        社区能人：nr01 / expert123　普通居民：vol01 / vol123
      </div>
    </div>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';

export default {
  data() {
    return { form: { username: '13800000001', password: 'elder123' }, loading: false };
  },
  methods: {
    async submit() {
      if (!this.form.username || !this.form.password) {
        alert('请输入账号与密码');
        return;
      }
      this.loading = true;
      try {
        const res = await api.post('/auth/login', this.form);
        store.save(res.data);
        this.$router.replace(res.data && res.data.role === 'EXPERT' ? '/expert' : '/home');
      } catch (e) {
        alert(e.message);
      } finally {
        this.loading = false;
      }
    }
  }
};
</script>
