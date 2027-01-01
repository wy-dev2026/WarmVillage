<template>
  <div class="login-wrap">
    <div class="login-box register-box">
      <div class="login-brand">
        <span class="brand-mark" aria-hidden="true">暖</span>
        <span>加入幸福里，共建温暖社区</span>
      </div>
      <h1>居民注册</h1>
      <p class="sub">居民注册后可参与邻里互助；家属注册后可关联老人接收告警</p>

      <div class="field">
        <label>账号</label>
        <input class="input" v-model="form.username" placeholder="用于登录的账号" />
      </div>
      <div class="field">
        <label>密码</label>
        <input class="input" v-model="form.password" type="password" placeholder="至少 6 位" />
      </div>
      <div class="field">
        <label>姓名</label>
        <input class="input" v-model="form.realName" placeholder="真实姓名" />
      </div>
      <div class="field">
        <label>手机号</label>
        <input class="input" v-model="form.phone" placeholder="与老人档案一致的手机号可自动关联" />
      </div>
      <div class="field">
        <label>注册身份</label>
        <select class="input" v-model="form.role">
          <option value="VOLUNTEER">居民</option>
          <option value="FAMILY">家属</option>
          <option value="ELDER">老人</option>
        </select>
      </div>

      <button class="btn wide green" :disabled="loading" @click="submit">{{ loading ? '提交中…' : '注 册' }}</button>
      <p class="login-link-row">已有账号？<router-link to="/login">返回登录</router-link></p>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return {
      form: { username: '', password: '', realName: '', phone: '', role: 'VOLUNTEER' },
      loading: false
    };
  },
  methods: {
    async submit() {
      if (!this.form.username || !this.form.password || !this.form.realName) {
        alert('账号、密码、姓名不能为空');
        return;
      }
      this.loading = true;
      try {
        const res = await api.post('/auth/register', this.form);
        alert(res.msg);
        this.$router.replace('/login');
      } catch (e) {
        alert(e.message);
      } finally {
        this.loading = false;
      }
    }
  }
};
</script>
