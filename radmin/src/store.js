import { reactive } from 'vue';

const KEY = 'radmin_user';

export const store = reactive({
  user: null,
  load() {
    const raw = sessionStorage.getItem(KEY);
    if (raw) {
      try { this.user = JSON.parse(raw); } catch (e) { this.user = null; }
    }
    return this.user;
  },
  save(u) {
    this.user = u;
    sessionStorage.setItem(KEY, JSON.stringify(u));
  },
  clear() {
    this.user = null;
    sessionStorage.removeItem(KEY);
  },
  isRole(...roles) {
    return this.user && roles.includes(this.user.role);
  }
});
