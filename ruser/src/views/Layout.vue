<template>
  <div class="resident-app" :class="{ 'elder-mode': user.role === 'ELDER' }">
    <header class="topbar">
      <div class="topbar-inner">
        <router-link to="/home" class="brand">
          <span class="brand-mark" aria-hidden="true">暖</span>
          <span>
            <strong>幸福里社区</strong>
            <small>{{ isExpert ? '社区能人工作台' : '居民智慧服务' }}</small>
          </span>
        </router-link>
        <div class="topbar-actions">
          <span class="who">{{ user.realName || user.username }}<small>{{ roleName }}</small></span>
          <button class="logout-btn" @click="logout">退出</button>
        </div>
      </div>
    </header>

    <div class="nav-wrap">
      <nav class="nav" aria-label="居民服务导航">
        <router-link v-for="item in navItems" :key="item.to" :to="item.to">{{ item.label }}</router-link>
      </nav>
    </div>

    <main class="main-content">
      <router-view />
    </main>
    <SosFloat v-if="isElder && $route.path !== '/home'" />
    <MedicineAlarm v-if="!isExpert" />
  </div>
</template>

<script>
import { store } from '../store';
import api from '../api';
import SosFloat from '../components/SosFloat.vue';
import MedicineAlarm from '../components/MedicineAlarm.vue';

export default {
  components: { SosFloat, MedicineAlarm },
  data() {
    return { profile: {} };
  },
  computed: {
    user() { return store.user || {}; },
    isElder() { return this.user.role === 'ELDER'; },
    isExpert() { return this.user.role === 'EXPERT'; },
    isBoundFamily() {
      return this.user.role === 'FAMILY' && (this.profile.linkedElderly || []).length > 0;
    },
    roleName() {
      if (this.isElder) { return '长辈模式'; }
      if (this.isExpert) { return '社区能人'; }
      if (this.isBoundFamily) { return '家属'; }
      return '社区居民';
    },
    navItems() {
      if (this.isExpert) {
        return [{ to: '/expert', label: '能人工作台' }];
      }
      if (this.isElder) {
        return [
          { to: '/home', label: '首页' },
          { to: '/guardian', label: '平安守护' },
          { to: '/health', label: '健康中心' },
          { to: '/canteen', label: '社区食堂' },
          { to: '/nursing', label: '社区养老' },
          { to: '/neighbor', label: '邻里互助' },
          { to: '/fraud', label: '反诈防骗' },
          { to: '/activities', label: '社区活动' },
          { to: '/smartqa', label: '智能客服' },
          { to: '/profile', label: '我的' }
        ];
      }
      if (this.isBoundFamily) {
        return [
          { to: '/home', label: '首页' },
          { to: '/guardian', label: '平安守护' },
          { to: '/health', label: '健康中心' },
          { to: '/canteen', label: '社区食堂' },
          { to: '/nursing', label: '社区养老' },
          { to: '/activities', label: '社区活动' },
          { to: '/volunteer', label: '志愿服务' },
          { to: '/neighbor', label: '邻里互助' },
          { to: '/smartqa', label: '智能客服' },
          { to: '/profile', label: '我的' }
        ];
      }
      return [
        { to: '/home', label: '首页' },
        { to: '/guardian', label: '平安守护' },
        { to: '/canteen', label: '社区食堂' },
        { to: '/nursing', label: '社区养老' },
        { to: '/activities', label: '社区活动' },
        { to: '/volunteer', label: '志愿服务' },
        { to: '/neighbor', label: '邻里互助' },
        { to: '/smartqa', label: '智能客服' },
        { to: '/profile', label: '我的' }
      ];
    }
  },
  async mounted() {
    try {
      const res = await api.get('/user/profile');
      this.profile = res.data || {};
      this.syncIdentity(this.profile);
    } catch (e) {}
  },
  methods: {
    // 同源多标签页登录会共用 JSESSIONID，本地缓存的身份可能与服务端不一致；
    // 以服务端返回的身份为准，避免长辈模式残留导致拿不到老人档案。
    syncIdentity(p) {
      if (!store.user || !p || !p.role) { return; }
      if (store.user.role === p.role && store.user.id === p.id) { return; }
      store.save({
        ...store.user,
        id: p.id,
        role: p.role,
        username: p.username,
        realName: p.realName,
        phone: p.phone
      });
    },
    async logout() {
      try { await api.post('/auth/logout'); } catch (e) {}
      store.clear();
      this.$router.replace('/login');
    }
  }
};
</script>
