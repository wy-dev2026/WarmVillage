<template>
  <div class="page me-page">
    <h2 class="page-title">我的</h2>

    <section class="me-hero" :class="'hero-' + roleKey">
      <div class="me-avatar" aria-hidden="true">{{ avatarChar }}</div>
      <div class="me-identity">
        <strong class="me-name">{{ profile.realName || profile.username || '居民' }}</strong>
        <span class="me-role">{{ profile.roleName || profile.role }}</span>
        <p class="me-tip">{{ roleTip }}</p>
      </div>
      <div class="me-facts">
        <div class="me-fact"><span>账号</span><b>{{ profile.username || '—' }}</b></div>
        <div class="me-fact"><span>手机号</span><b>{{ profile.phone || '—' }}</b></div>
        <div class="me-fact"><span>所属网格</span><b>{{ profile.gridName || '—' }}</b></div>
      </div>
    </section>

    <section v-if="isElder" class="card bind-card">
      <header class="bind-head">
        <div>
          <h3>我的家属</h3>
          <p class="muted">绑定后，家属能在自己手机上看你的健康和平安情况，你也能随时联系到他们。</p>
        </div>
        <span class="bind-count">{{ contacts.length }} 人</span>
      </header>

      <p v-if="bindMsg" class="bind-msg" :class="{ bad: bindError }">{{ bindMsg }}</p>

      <ul v-if="contacts.length" class="bind-list">
        <li v-for="c in contacts" :key="c.id" class="bind-item">
          <span class="bind-avatar">{{ initial(c.name) }}</span>
          <div class="bind-main">
            <strong>{{ c.name || '家属' }}</strong>
            <small>{{ c.relation || '家属' }} · {{ c.phone || '未填手机号' }}</small>
          </div>
          <span class="bind-state" :class="c.bound ? 'on' : 'off'">{{ c.bound ? '已绑定账号' : '仅联系人' }}</span>
          <button type="button" class="bind-remove" @click="unbind(c)">解除</button>
        </li>
      </ul>
      <p v-else class="muted empty-line">还没有绑定家属，点下面的按钮添加一位。</p>

      <button v-if="!addOpen" type="button" class="bind-open" @click="openAdd">
        <span class="bind-plus">+</span> 添加家属
      </button>

      <div v-else class="bind-form">
        <div class="bind-form-grid">
          <label class="field">
            <span>家属手机号</span>
            <input v-model="form.phone" class="input" type="tel" maxlength="20" placeholder="填写家属注册用的手机号" />
          </label>
          <label class="field">
            <span>姓名（可不填）</span>
            <input v-model="form.name" class="input" maxlength="20" placeholder="例如 张小明" />
          </label>
          <label class="field">
            <span>称呼</span>
            <select v-model="form.relation" class="input">
              <option v-for="r in relations" :key="r" :value="r">{{ r }}</option>
            </select>
          </label>
        </div>
        <div class="bind-form-actions">
          <button type="button" class="btn green" :disabled="binding" @click="bindFamily">{{ binding ? '正在绑定…' : '确认绑定' }}</button>
          <button type="button" class="btn plain" :disabled="binding" @click="closeAdd">取消</button>
        </div>
      </div>
    </section>

    <section v-else-if="isFamily" class="card bind-card">
      <header class="bind-head">
        <div>
          <h3>我关注的老人</h3>
          <p class="muted">绑定老人后，可以查看健康档案、接收平安提醒，老人端也会显示你的联系方式。</p>
        </div>
        <span class="bind-count">{{ elders.length }} 位</span>
      </header>

      <p v-if="bindMsg" class="bind-msg" :class="{ bad: bindError }">{{ bindMsg }}</p>

      <ul v-if="elders.length" class="bind-list">
        <li v-for="e in elders" :key="e.id" class="bind-item">
          <span class="bind-avatar">{{ initial(e.name) }}</span>
          <div class="bind-main">
            <strong>{{ e.name || '未命名老人' }}</strong>
            <small>{{ e.relation || '家属' }} · {{ e.phone || '未填手机号' }}</small>
            <small v-if="e.address" class="bind-addr">{{ e.address }}</small>
          </div>
          <span class="bind-state" :class="e.bound ? 'on' : 'off'">{{ e.bound ? '已绑定' : '手机号匹配' }}</span>
          <button v-if="e.contactId" type="button" class="bind-remove" @click="unbindElder(e)">解除</button>
        </li>
      </ul>
      <p v-else class="muted empty-line">还没有关注老人，填老人手机号即可绑定。</p>

      <button v-if="!addOpen" type="button" class="bind-open" @click="openAdd">
        <span class="bind-plus">+</span> 绑定老人
      </button>

      <div v-else class="bind-form">
        <div class="bind-form-grid">
          <label class="field">
            <span>老人手机号</span>
            <input v-model="form.phone" class="input" type="tel" maxlength="20" placeholder="填写建档时登记的老人手机号" />
          </label>
          <label class="field">
            <span>与老人关系</span>
            <select v-model="form.relation" class="input">
              <option v-for="r in relations" :key="r" :value="r">{{ r }}</option>
            </select>
          </label>
        </div>
        <div class="bind-form-actions">
          <button type="button" class="btn green" :disabled="binding" @click="bindElderly">{{ binding ? '正在绑定…' : '确认绑定' }}</button>
          <button type="button" class="btn plain" :disabled="binding" @click="closeAdd">取消</button>
        </div>
      </div>
    </section>

    <section class="card me-section">
      <button type="button" class="section-toggle" :aria-expanded="openSection === 'profile'" @click="toggle('profile')">
        <span class="section-title">修改资料</span>
        <span class="section-note">{{ openSection === 'profile' ? '收起' : '姓名、手机号' }}</span>
        <span class="section-arrow" :class="{ open: openSection === 'profile' }">›</span>
      </button>
      <div v-show="openSection === 'profile'" class="section-body">
        <div class="bind-form-grid">
          <label class="field">
            <span>姓名</span>
            <input v-model="formProfile.realName" class="input" maxlength="20" />
          </label>
          <label class="field">
            <span>手机号</span>
            <input v-model="formProfile.phone" class="input" type="tel" maxlength="20" />
          </label>
        </div>
        <p v-if="profileMsg" class="bind-msg" :class="{ bad: profileError }">{{ profileMsg }}</p>
        <button type="button" class="btn" :disabled="savingProfile" @click="saveProfile">{{ savingProfile ? '正在保存…' : '保存资料' }}</button>
      </div>
    </section>

    <section class="card me-section">
      <button type="button" class="section-toggle" :aria-expanded="openSection === 'password'" @click="toggle('password')">
        <span class="section-title">修改密码</span>
        <span class="section-note">{{ openSection === 'password' ? '收起' : '建议定期更换' }}</span>
        <span class="section-arrow" :class="{ open: openSection === 'password' }">›</span>
      </button>
      <div v-show="openSection === 'password'" class="section-body">
        <div class="bind-form-grid">
          <label class="field">
            <span>原密码</span>
            <input v-model="pwd.oldPassword" class="input" type="password" autocomplete="current-password" />
          </label>
          <label class="field">
            <span>新密码（至少 6 位）</span>
            <input v-model="pwd.newPassword" class="input" type="password" autocomplete="new-password" />
          </label>
        </div>
        <p v-if="pwdMsg" class="bind-msg" :class="{ bad: pwdError }">{{ pwdMsg }}</p>
        <button type="button" class="btn" :disabled="savingPwd" @click="savePassword">{{ savingPwd ? '正在提交…' : '修改密码' }}</button>
      </div>
    </section>

    <button class="btn red wide logout-btn" @click="logout">退出登录</button>
  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';

const RELATIONS = ['子女', '儿媳/女婿', '配偶', '孙子女', '亲属', '其他'];

export default {
  data() {
    return {
      profile: {},
      contacts: [],
      elders: [],
      relations: RELATIONS,
      openSection: '',
      addOpen: false,
      binding: false,
      bindMsg: '',
      bindError: false,
      form: { phone: '', name: '', relation: '子女' },
      formProfile: { realName: '', phone: '' },
      pwd: { oldPassword: '', newPassword: '' },
      savingProfile: false,
      savingPwd: false,
      profileMsg: '',
      profileError: false,
      pwdMsg: '',
      pwdError: false
    };
  },
  computed: {
    role() { return this.profile.role || (store.user || {}).role || ''; },
    isElder() { return this.role === 'ELDER'; },
    isFamily() { return this.role === 'FAMILY'; },
    roleKey() {
      if (this.isElder) { return 'elder'; }
      if (this.isFamily) { return 'family'; }
      return 'normal';
    },
    avatarChar() {
      const name = this.profile.realName || this.profile.username || '居';
      return name.slice(0, 1);
    },
    roleTip() {
      if (this.isElder) { return '绑定家属后，家属能同步看到你的健康和平安情况。'; }
      if (this.isFamily) { return '绑定老人后，可以查看健康档案并接收平安提醒。'; }
      return '完善手机号后，可正常使用社区服务与健康记录。';
    }
  },
  async mounted() {
    await this.load();
  },
  methods: {
    async load() {
      const res = await api.get('/user/profile');
      this.profile = res.data || {};
      this.contacts = this.profile.familyContacts || [];
      this.elders = this.profile.linkedElderly || [];
      this.formProfile.realName = this.profile.realName || '';
      this.formProfile.phone = this.profile.phone || '';
    },
    initial(name) {
      return (name || '家').slice(0, 1);
    },
    toggle(key) {
      this.openSection = this.openSection === key ? '' : key;
    },
    openAdd() {
      this.addOpen = true;
      this.bindMsg = '';
      this.bindError = false;
      this.form = { phone: '', name: '', relation: '子女' };
    },
    closeAdd() {
      this.addOpen = false;
    },
    async bindFamily() {
      if (!this.form.phone.trim()) {
        this.bindMsg = '请填写家属手机号';
        this.bindError = true;
        return;
      }
      this.binding = true;
      try {
        const res = await api.post('/user/profile?action=bind', {
          phone: this.form.phone.trim(), name: this.form.name.trim(), relation: this.form.relation
        });
        this.bindMsg = res.msg || '已绑定';
        this.bindError = false;
        this.addOpen = false;
        await this.load();
      } catch (e) {
        this.bindMsg = e.message || '绑定失败';
        this.bindError = true;
      } finally {
        this.binding = false;
      }
    },
    async bindElderly() {
      if (!this.form.phone.trim()) {
        this.bindMsg = '请填写老人手机号';
        this.bindError = true;
        return;
      }
      this.binding = true;
      try {
        const res = await api.post('/user/profile?action=bind', {
          phone: this.form.phone.trim(), relation: this.form.relation
        });
        this.bindMsg = res.msg || '已绑定';
        this.bindError = false;
        this.addOpen = false;
        await this.load();
      } catch (e) {
        this.bindMsg = e.message || '绑定失败';
        this.bindError = true;
      } finally {
        this.binding = false;
      }
    },
    async unbind(c) {
      if (!window.confirm('确定解除与「' + (c.name || '该家属') + '」的绑定吗？')) { return; }
      try {
        await api.del('/user/profile', { contactId: c.id });
        this.bindMsg = '已解除绑定';
        this.bindError = false;
        await this.load();
      } catch (e) {
        this.bindMsg = e.message || '解除失败';
        this.bindError = true;
      }
    },
    async unbindElder(e) {
      if (!window.confirm('确定不再关注「' + (e.name || '该老人') + '」吗？')) { return; }
      try {
        await api.del('/user/profile', { contactId: e.contactId });
        this.bindMsg = '已解除关注';
        this.bindError = false;
        await this.load();
      } catch (err) {
        this.bindMsg = err.message || '解除失败';
        this.bindError = true;
      }
    },
    async saveProfile() {
      this.savingProfile = true;
      this.profileMsg = '';
      this.profileError = false;
      try {
        const res = await api.put('/user/profile', this.formProfile);
        this.profileMsg = res.msg || '资料已更新';
        this.profile.realName = this.formProfile.realName;
        this.profile.phone = this.formProfile.phone;
        store.user.realName = this.formProfile.realName;
        store.user.phone = this.formProfile.phone;
        store.save(store.user);
      } catch (e) {
        this.profileMsg = e.message || '保存失败';
        this.profileError = true;
      } finally {
        this.savingProfile = false;
      }
    },
    async savePassword() {
      this.savingPwd = true;
      this.pwdMsg = '';
      this.pwdError = false;
      try {
        const res = await api.put('/user/profile?action=password', this.pwd);
        this.pwdMsg = res.msg || '密码已修改';
        this.pwd = { oldPassword: '', newPassword: '' };
      } catch (e) {
        this.pwdMsg = e.message || '修改失败';
        this.pwdError = true;
      } finally {
        this.savingPwd = false;
      }
    },
    async logout() {
      try { await api.post('/auth/logout'); } catch (e) {}
      store.clear();
      this.$router.replace('/login');
    }
  }
};
</script>

<style scoped>
.me-page { display: flex; flex-direction: column; gap: 18px; }
.me-page .card { margin-bottom: 0; }

/* 身份卡 */
.me-hero {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 18px 20px;
  padding: 26px 28px;
  border-radius: 22px;
  border: 1px solid #e2ebe6;
  background: linear-gradient(135deg, #ffffff, #f4faf7);
  box-shadow: 0 10px 30px rgba(36, 66, 55, .06);
}
.hero-elder { background: linear-gradient(135deg, #eaf6f1, #f8fdfa); border-color: #cfe6dc; }
.hero-family { background: linear-gradient(135deg, #eef4fb, #fafcfe); border-color: #d5e3f0; }
.me-avatar {
  width: 76px; height: 76px; display: grid; place-items: center;
  border-radius: 24px; background: linear-gradient(140deg, #2f8972, #1c6c60);
  color: #fff; font-size: 34px; font-weight: 800;
}
.hero-elder .me-avatar { width: 88px; height: 88px; font-size: 40px; border-radius: 28px; }
.hero-family .me-avatar { background: linear-gradient(140deg, #4a86b8, #2f6a99); }
.me-identity { min-width: 0; }
.me-name { display: block; font-size: 24px; font-weight: 800; color: #1e312b; line-height: 1.35; }
.hero-elder .me-name { font-size: 30px; }
.me-role {
  display: inline-flex; margin-top: 6px; padding: 3px 12px; border-radius: 999px;
  background: #e7f3ee; color: #217667; font-size: 13px; font-weight: 700;
}
.hero-family .me-role { background: #e8f1fa; color: #34688f; }
.hero-elder .me-role { font-size: 17px; padding: 5px 15px; }
.me-tip { margin: 8px 0 0; color: #6d7d75; font-size: 13px; line-height: 1.6; }
.hero-elder .me-tip { font-size: 18px; }
.me-facts { grid-column: 1 / -1; display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.me-fact { padding: 12px 15px; border-radius: 14px; background: rgba(255, 255, 255, .8); border: 1px solid #e8f0ec; }
.me-fact span { display: block; color: #7d8b84; font-size: 12px; }
.me-fact b { display: block; margin-top: 3px; color: #24352e; font-size: 15px; font-weight: 700; word-break: break-all; }
.hero-elder .me-fact span { font-size: 16px; }
.hero-elder .me-fact b { font-size: 21px; }

/* 绑定卡 */
.bind-card { padding: 24px; }
.bind-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.bind-head h3 { margin: 0; font-size: 19px; font-weight: 800; color: #22342c; }
.bind-head .muted { margin: 6px 0 0; line-height: 1.6; }
.bind-count {
  flex: 0 0 auto; padding: 4px 13px; border-radius: 999px;
  background: #eef5f2; color: #2c6f60; font-size: 13px; font-weight: 700;
}
.bind-msg { margin: 14px 0 0; padding: 10px 14px; border-radius: 11px; background: #edf7f1; color: #247657; font-size: 14px; font-weight: 650; }
.bind-msg.bad { background: #fdecea; color: #b4423e; }
.bind-list { list-style: none; margin: 16px 0 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.bind-item {
  display: flex; align-items: center; gap: 13px;
  padding: 13px 16px; border-radius: 15px; background: #f8fbf9; border: 1px solid #e7f0eb;
}
.bind-item:hover { background: #f3f9f6; }
.bind-avatar {
  flex: 0 0 auto; width: 44px; height: 44px; display: grid; place-items: center;
  border-radius: 13px; background: #e3f1ec; color: #24715f; font-size: 18px; font-weight: 800;
}
.bind-main { flex: 1 1 auto; min-width: 0; }
.bind-main strong { display: block; color: #21332c; font-size: 16px; font-weight: 700; }
.bind-main small { display: block; color: #748079; font-size: 13px; line-height: 1.5; }
.bind-main .bind-addr { color: #8b968f; }
.bind-state { flex: 0 0 auto; padding: 4px 11px; border-radius: 999px; font-size: 12px; font-weight: 700; }
.bind-state.on { background: #e3f4ec; color: #237a55; }
.bind-state.off { background: #f0f2f1; color: #7b8781; }
.bind-remove {
  flex: 0 0 auto; min-height: 34px; padding: 0 13px; border: 1px solid #eddad7;
  border-radius: 9px; background: #fff; color: #b85650; font-size: 13px; font-weight: 700; cursor: pointer;
}
.bind-remove:hover { background: #fdf1ef; }
.empty-line { margin: 16px 0 0; }

.bind-open {
  width: 100%; min-height: 52px; margin-top: 16px;
  display: flex; align-items: center; justify-content: center; gap: 9px;
  border: 1px dashed #b6d4c6; border-radius: 14px;
  background: #f6fbf8; color: #217667; font-size: 15px; font-weight: 700; cursor: pointer;
}
.bind-open:hover { border-color: #7fb39d; background: #f0f8f4; }
.bind-plus { font-size: 20px; font-weight: 800; line-height: 1; }

.bind-form { margin-top: 16px; padding: 18px; border-radius: 16px; background: #f8fbf9; border: 1px solid #e7f0eb; }
.bind-form-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
.bind-form .field { margin: 0; min-width: 0; }
.bind-form .field > span { display: block; margin-bottom: 6px; color: #4f655b; font-size: 13px; font-weight: 650; }
.bind-form .input { min-height: 46px; background: #fff; font-size: 15px; }
.bind-form-actions { display: flex; gap: 12px; margin-top: 16px; }
.bind-form-actions .btn { min-height: 48px; padding: 0 22px; }

/* 折叠区块 */
.me-section { padding: 0; overflow: hidden; }
.section-toggle {
  width: 100%; display: flex; align-items: center; gap: 12px;
  padding: 20px 24px; border: 0; background: transparent; cursor: pointer; text-align: left;
}
.section-title { flex: 1 1 auto; color: #22342c; font-size: 17px; font-weight: 750; }
.section-note { color: #87948d; font-size: 13px; }
.section-arrow {
  width: 26px; height: 26px; display: grid; place-items: center; border-radius: 50%;
  background: #f0f5f2; color: #5c7a6e; font-size: 18px; font-weight: 700;
  transition: transform .2s ease;
}
.section-arrow.open { transform: rotate(90deg); }
.section-body { padding: 0 24px 22px; }
.section-body .field { margin: 0 0 14px; }
.section-body .field > span { display: block; margin-bottom: 6px; color: #4f655b; font-size: 13px; font-weight: 650; }
.section-body .btn { min-height: 48px; padding: 0 24px; }
.logout-btn { min-height: 54px; }

/* 长辈模式放大 */
.elder-mode .me-page { gap: 22px; }
.elder-mode .me-hero { padding: 30px; gap: 22px 24px; }
.elder-mode .me-tip { font-size: 18px; }
.elder-mode .me-facts { grid-template-columns: 1fr; }
.elder-mode .bind-head h3 { font-size: 24px; }
.elder-mode .bind-head .muted { font-size: 18px; }
.elder-mode .bind-count { font-size: 17px; padding: 6px 16px; }
.elder-mode .bind-msg { font-size: 18px; }
.elder-mode .bind-item { padding: 17px 18px; gap: 15px; }
.elder-mode .bind-avatar { width: 54px; height: 54px; font-size: 22px; border-radius: 16px; }
.elder-mode .bind-main strong { font-size: 22px; }
.elder-mode .bind-main small { font-size: 17px; }
.elder-mode .bind-state { font-size: 15px; padding: 6px 13px; }
.elder-mode .bind-remove { min-height: 46px; padding: 0 17px; font-size: 17px; }
.elder-mode .bind-open { min-height: 64px; font-size: 20px; }
.elder-mode .bind-plus { font-size: 26px; }
.elder-mode .bind-form .field > span { font-size: 18px; }
.elder-mode .bind-form .input { min-height: 62px; font-size: 21px; }
.elder-mode .bind-form-actions .btn { min-height: 62px; font-size: 21px; }
.elder-mode .section-toggle { padding: 24px 26px; }
.elder-mode .section-title { font-size: 23px; }
.elder-mode .section-note { font-size: 17px; }
.elder-mode .section-arrow { width: 34px; height: 34px; font-size: 24px; }
.elder-mode .section-body .field > span { font-size: 19px; }
.elder-mode .section-body .btn { min-height: 62px; font-size: 21px; }
.elder-mode .logout-btn { min-height: 66px; }

@media (max-width: 760px) {
  .me-hero { grid-template-columns: auto 1fr; padding: 20px; }
  .me-avatar { width: 60px; height: 60px; font-size: 26px; border-radius: 18px; }
  .hero-elder .me-avatar { width: 70px; height: 70px; font-size: 30px; }
  .me-name { font-size: 20px; }
  .hero-elder .me-name { font-size: 24px; }
  .me-facts { grid-template-columns: 1fr; }
  .bind-form-grid { grid-template-columns: 1fr; }
  .bind-item { flex-wrap: wrap; }
  .bind-main { flex-basis: calc(100% - 60px); }
  .bind-state { order: 3; }
  .bind-remove { order: 4; margin-left: auto; }
}
</style>
