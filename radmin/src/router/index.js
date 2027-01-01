import { createRouter, createWebHashHistory } from 'vue-router';
import { store } from '../store';
import Login from '../views/Login.vue';
import Layout from '../views/Layout.vue';
import Dashboard from '../views/Dashboard.vue';
import Elderly from '../views/Elderly.vue';
import Reminders from '../views/Reminders.vue';
import Tickets from '../views/Tickets.vue';
import Governance from '../views/Governance.vue';
import Activities from '../views/Activities.vue';
import Ledgers from '../views/Ledgers.vue';
import Notices from '../views/Notices.vue';
import Guardian from '../views/Guardian.vue';
import Logs from '../views/Logs.vue';
import Users from '../views/Users.vue';
import SmartQa from '../views/SmartQa.vue';
import Canteen from '../views/Canteen.vue';
import Neighbor from '../views/Neighbor.vue';
import Nursing from '../views/Nursing.vue';
import Orders from '../views/Orders.vue';
import Providers from '../views/Providers.vue';
import Contacts from '../views/Contacts.vue';
import Volunteers from '../views/Volunteers.vue';
import Certificates from '../views/Certificates.vue';

const routes = [
  { path: '/login', component: Login, meta: { public: true } },
  {
    path: '/',
    component: Layout,
    children: [
      { path: '', redirect: '/dashboard' },
      { path: 'dashboard', component: Dashboard, meta: { title: '数据驾驶舱' } },
      { path: 'elderly', component: Elderly, meta: { title: '老人档案', roles: ['ADMIN', 'GRID'] } },
      { path: 'contacts', component: Contacts, meta: { title: '家属联系人', roles: ['ADMIN', 'GRID'] } },
      { path: 'reminders', component: Reminders, meta: { title: '健康提醒', roles: ['ADMIN', 'GRID'] } },
      { path: 'canteen', component: Canteen, meta: { title: '社区食堂', roles: ['ADMIN'] } },
      { path: 'neighbor', component: Neighbor, meta: { title: '邻里互助', roles: ['ADMIN', 'GRID'] } },
      { path: 'nursing', component: Nursing, meta: { title: '社区养老', roles: ['ADMIN'] } },
      { path: 'providers', component: Providers, meta: { title: '服务商管理', roles: ['ADMIN'] } },
      { path: 'tickets', component: Tickets, meta: { title: '工单列表', roles: ['ADMIN', 'GRID'] } },
      { path: 'orders', component: Orders, meta: { title: '订单总览', roles: ['ADMIN', 'GRID'] } },
      { path: 'governance', component: Governance, meta: { title: '社区治理', roles: ['ADMIN', 'GRID'] } },
      { path: 'activities', component: Activities, meta: { title: '社区活动', roles: ['ADMIN', 'GRID'] } },
      { path: 'volunteers', component: Volunteers, meta: { title: '志愿服务', roles: ['ADMIN', 'GRID'] } },
      { path: 'certificates', component: Certificates, meta: { title: '志愿服务证书', roles: ['ADMIN'] } },
      { path: 'ledgers', component: Ledgers, meta: { title: '台账报表', roles: ['ADMIN', 'GRID'] } },
      { path: 'notices', component: Notices, meta: { title: '公告宣传', roles: ['ADMIN'] } },
      { path: 'guardian', component: Guardian, meta: { title: 'AI 平安守护', roles: ['ADMIN', 'GRID'] } },
      { path: 'logs', component: Logs, meta: { title: '日志中心', roles: ['ADMIN'] } },
      { path: 'users', component: Users, meta: { title: '用户权限', roles: ['ADMIN'] } },
      { path: 'smartqa', component: SmartQa, meta: { title: '智能客服' } }
    ]
  }
];

const router = createRouter({ history: createWebHashHistory(), routes });

router.beforeEach((to) => {
  if (to.meta.public) {
    return true;
  }
  if (!store.load()) {
    return '/login';
  }
  if (to.meta.roles && !to.meta.roles.includes(store.user.role)) {
    return '/dashboard';
  }
  return true;
});

export default router;
