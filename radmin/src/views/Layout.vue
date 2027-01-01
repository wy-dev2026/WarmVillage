<template>
  <el-container class="admin-shell">
    <el-aside width="232px" class="admin-sidebar">
      <router-link to="/dashboard" class="admin-brand">
        <span class="admin-logo" aria-hidden="true">暖</span>
        <span><strong>幸福里社区</strong><small>智慧服务工作台</small></span>
      </router-link>
      <div class="menu-caption">工作中心</div>
      <el-menu :default-active="$route.path" background-color="transparent" text-color="#aebdca"
               active-text-color="#fff" router>
        <el-menu-item index="/dashboard"><span>数据驾驶舱</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/guardian">
          <span>AI 平安守护</span>
          <em v-if="alert.unhandled > 0" class="menu-badge" aria-label="有未处理告警"></em>
        </el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/elderly"><span>老人档案</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/contacts"><span>家属联系人</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/reminders"><span>健康提醒</span></el-menu-item>
      </el-menu>
      <div v-if="can(['ADMIN','GRID'])" class="menu-caption">社区服务</div>
      <el-menu v-if="can(['ADMIN','GRID'])" :default-active="$route.path" background-color="transparent" text-color="#aebdca"
               active-text-color="#fff" router>
        <el-menu-item v-if="can(['ADMIN'])" index="/canteen"><span>社区食堂</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/neighbor"><span>邻里互助</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN'])" index="/nursing"><span>社区养老</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN'])" index="/providers"><span>服务商管理</span></el-menu-item>
      </el-menu>
      <div class="menu-caption">治理协同</div>
      <el-menu :default-active="$route.path" background-color="transparent" text-color="#aebdca"
               active-text-color="#fff" router>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/tickets"><span>工单列表</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/orders"><span>订单总览</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/governance"><span>社区治理</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/activities"><span>社区活动</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/volunteers"><span>志愿服务</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN'])" index="/certificates"><span>志愿服务证书</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN','GRID'])" index="/ledgers"><span>台账报表</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN'])" index="/notices"><span>公告宣传</span></el-menu-item>
        <el-menu-item index="/smartqa"><span>智能客服</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN'])" index="/users"><span>用户权限</span></el-menu-item>
        <el-menu-item v-if="can(['ADMIN'])" index="/logs"><span>日志中心</span></el-menu-item>
      </el-menu>
      <div class="sidebar-foot">让社区服务更智慧，更有温度</div>
    </el-aside>
    <el-container class="admin-main">
      <el-header class="admin-header">
        <div>
          <span class="header-eyebrow">幸福里社区 · 工作中心</span>
          <div class="header-title">{{ title }}</div>
        </div>
        <div class="flex header-actions">
          <template v-if="can(['ADMIN','GRID'])">
            <el-tooltip :content="alert.soundOn ? '关闭警报声' : '开启警报声'" placement="bottom">
              <button class="hdr-icon" :class="{ off: !alert.soundOn }" @click="toggleSound" aria-label="警报声开关">
                {{ alert.soundOn ? '🔔' : '🔕' }}
              </button>
            </el-tooltip>
            <el-tooltip :content="alert.notifyOn ? '已开启桌面通知' : '点击开启桌面通知'" placement="bottom">
              <button class="hdr-icon" :class="{ off: !alert.notifyOn }" @click="toggleNotify" aria-label="桌面通知开关">
                {{ alert.notifyOn ? '💬' : '🗨' }}
              </button>
            </el-tooltip>
            <el-popover v-model:visible="alert.panelVisible" placement="bottom-end" :width="360" trigger="click">
              <template #reference>
                <button class="hdr-icon bell-btn" :class="{ ringing: alert.unhandled > 0 }" aria-label="跌倒警报">
                  🔔
                  <span v-if="alert.unhandled > 0" class="bell-badge">{{ alert.unhandled > 99 ? '99+' : alert.unhandled }}</span>
                </button>
              </template>
              <div class="alert-panel">
                <div class="alert-panel-head">
                  <b>紧急告警</b>
                  <span class="muted">{{ alert.unhandled }} 条待处理</span>
                </div>
                <div v-if="!alert.list.length" class="alert-panel-empty">暂无未处理的紧急告警</div>
                <div v-for="row in alert.list" :key="(row.kind || 'fall') + ':' + row.id" class="alert-panel-item">
                  <img v-if="row.photoUrl" :src="row.photoUrl" class="alert-panel-thumb" alt="抓拍" />
                  <div class="alert-panel-body">
                    <div class="alert-panel-name">{{ row.elderlyName || '老人' }}
                      <el-tag size="small" type="danger" effect="dark">{{ row.verifyResult }}</el-tag>
                    </div>
                    <div class="muted">{{ row.address || '未知住址' }}</div>
                    <div class="alert-panel-btns">
                      <el-button size="small" type="primary" link @click="goGuardian">去处理</el-button>
                      <el-button v-if="row.kind !== 'emergency'" size="small" type="success" link @click="ackRow(row)">标记已处理</el-button>
                    </div>
                  </div>
                </div>
              </div>
            </el-popover>
          </template>
          <span class="user-chip"><i>{{ (user.realName || '管').slice(0, 1) }}</i>{{ user.realName }}<small>{{ roleName }}</small></span>
          <el-button link type="danger" @click="logout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="admin-content">
        <router-view />
      </el-main>
    </el-container>

    <!-- 全站醒目跌倒警报弹窗：任意页面收到后端实时推送即弹出并发出警报声 -->
    <el-dialog v-model="alert.visible" :close-on-click-modal="false" :close-on-press-escape="false"
               :show-close="false" width="580px" top="10vh" class="fall-siren-dialog" align-center>
      <template #header>
        <div class="siren-head">
          <span class="siren-icon">⚠️</span>
          <span>{{ alert.current && alert.current.kind === 'emergency' ? '紧急求助警报' : '跌倒紧急警报' }}</span>
          <span class="siren-live">实时推送</span>
        </div>
      </template>
      <div v-if="alert.current" class="fall-alert siren-body">
        <div class="fall-alert-head">
          <span class="fall-alert-name">{{ alert.current.elderlyName || '老人' }}</span>
          <el-tag type="danger" effect="dark" size="large">{{ alert.current.verifyResult }}</el-tag>
        </div>
        <p><b>位置：</b>{{ alert.current.address || '未知住址' }}　<b>电话：</b>{{ alert.current.phone || '—' }}</p>
        <p v-if="alert.current.kind !== 'emergency'">
          <b>加速度：</b>{{ alert.current.motionFall ? '异常（疑似跌倒）' : '正常' }}
          <b style="margin-left:16px">视觉：</b>{{ alert.current.visionPosture }}
          <span v-if="alert.current.visionMock" class="muted">（模拟识别）</span>
        </p>
        <img v-if="alert.current.photoUrl" class="fall-alert-photo" :src="alert.current.photoUrl" alt="跌倒抓拍" />
        <p v-if="alert.current.message" class="siren-msg">{{ alert.current.message }}</p>
        <p class="muted" v-if="alert.queue.length">另有 {{ alert.queue.length }} 条警报待查看</p>
      </div>
      <template #footer>
        <div class="siren-foot">
          <el-button @click="snooze">稍后处理</el-button>
          <el-button @click="goGuardian">前往 AI 平安守护</el-button>
          <el-button v-if="alert.current && alert.current.kind !== 'emergency'" type="danger" @click="ackCurrent">知道了，标记已处理</el-button>
          <el-button v-else type="danger" @click="snooze">知道了，去核实处理</el-button>
        </div>
      </template>
    </el-dialog>
  </el-container>
</template>

<script>
import { store } from '../store';
import api from '../api';
import { alert, startAlert, stopAlert, toggleSound, toggleNotify, dismissAlarm, ackAlarm } from '../alert';

const NAMES = { ADMIN: '社区管理员', GRID: '网格员', VOLUNTEER: '居民', FAMILY: '家属', PROVIDER: '服务商', ELDER: '老人' };

export default {
  data() { return { alert }; },
  computed: {
    user() { return store.user || {}; },
    roleName() { return NAMES[this.user.role] || this.user.role; },
    title() { return this.$route.meta.title || ''; }
  },
  watch: {
    'user.role': {
      immediate: true,
      handler(role) {
        if (role === 'ADMIN' || role === 'GRID') startAlert();
        else stopAlert();
      }
    }
  },
  methods: {
    can(roles) { return roles.includes(this.user.role); },
    toggleSound,
    toggleNotify,
    snooze() { dismissAlarm(); },
    goGuardian() {
      alert.panelVisible = false;
      if (this.$route.path !== '/guardian') this.$router.push('/guardian');
    },
    async ackCurrent() { await ackAlarm(alert.current); },
    async ackRow(row) {
      await ackAlarm(row);
      alert.panelVisible = false;
    },
    async logout() {
      try { await api.post('/auth/logout'); } catch (e) {}
      stopAlert();
      store.clear();
      location.hash = '#/login';
    }
  }
};
</script>

<style scoped>
.header-actions { gap: 8px; }
.hdr-icon { position: relative; width: 34px; height: 34px; border: 1px solid #e5ebef; border-radius: 9px;
  background: #fff; font-size: 16px; cursor: pointer; display: inline-grid; place-items: center; transition: .15s; }
.hdr-icon:hover { background: #f0f6f6; border-color: #bcd6d5; }
.hdr-icon.off { filter: grayscale(1); opacity: .55; }
.bell-btn.ringing { border-color: #f3b5ae; background: #fff2f0; animation: bell-shake 1.1s ease-in-out infinite; }
@keyframes bell-shake {
  0%, 60%, 100% { transform: rotate(0); }
  15% { transform: rotate(-14deg); }
  30% { transform: rotate(12deg); }
  45% { transform: rotate(-8deg); }
}
.bell-badge { position: absolute; top: -7px; right: -7px; min-width: 18px; height: 18px; padding: 0 4px;
  border-radius: 999px; background: #e53935; color: #fff; font-size: 11px; font-weight: 700; line-height: 18px;
  box-shadow: 0 0 0 2px #fff; }
.menu-badge { flex: 0 0 auto; width: 8px; height: 8px; margin-left: auto; border-radius: 50%;
  background: #e53935; box-shadow: 0 0 0 3px rgba(229, 57, 53, .22); }
.alert-panel-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.alert-panel-empty { padding: 22px 0; text-align: center; color: #97a5b1; font-size: 13px; }
.alert-panel-item { display: flex; gap: 10px; padding: 10px 0; border-top: 1px solid #eef2f5; }
.alert-panel-thumb { width: 64px; height: 54px; object-fit: cover; border-radius: 6px; border: 1px solid #f0d6d3; flex: 0 0 auto; }
.alert-panel-body { flex: 1; min-width: 0; }
.alert-panel-name { display: flex; align-items: center; gap: 8px; font-weight: 700; color: #2a3b4c; margin-bottom: 2px; }
.alert-panel-btns { margin-top: 4px; }

.fall-siren-dialog :deep(.el-dialog__header) { padding: 0; margin: 0; background: linear-gradient(90deg, #c62828, #e53935); }
.fall-siren-dialog :deep(.el-dialog__body) { padding: 18px 22px 6px; }
.fall-siren-dialog :deep(.el-dialog__footer) { padding: 12px 22px 18px; }
.siren-head { display: flex; align-items: center; gap: 10px; padding: 14px 22px; color: #fff; font-size: 18px; font-weight: 800; letter-spacing: 1px; }
.siren-icon { font-size: 22px; animation: siren-blink .8s steps(2, start) infinite; }
.siren-live { margin-left: auto; padding: 3px 10px; border-radius: 999px; background: rgba(255,255,255,.2); font-size: 11px; font-weight: 600; }
@keyframes siren-blink { to { visibility: hidden; } }
.siren-body { border: 2px solid #f6c7c3; border-radius: 10px; padding: 14px 16px; background: #fff8f7; }
.siren-msg { padding: 9px 11px; border-radius: 8px; background: #ffece9; color: #a3271f; font-size: 13px; line-height: 1.6; }
.siren-foot { display: flex; justify-content: flex-end; gap: 8px; }
.fall-alert-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.fall-alert-name { font-size: 20px; font-weight: 700; color: #c22a22; }
.fall-alert p { margin: 8px 0; font-size: 14px; color: #3d342c; }
.fall-alert-photo { width: 100%; max-height: 280px; object-fit: cover; border-radius: 8px; margin: 10px 0; display: block; border: 1px solid #f0d6d3; }
</style>
