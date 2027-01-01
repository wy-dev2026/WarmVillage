import { createRouter, createWebHashHistory } from 'vue-router';
import { store } from '../store';
import Login from '../views/Login.vue';
import Register from '../views/Register.vue';
import Layout from '../views/Layout.vue';
import Home from '../views/Home.vue';
import HealthMetrics from '../views/HealthMetrics.vue';
import Guardian from '../views/Guardian.vue';
import FraudGuard from '../views/FraudGuard.vue';
import FraudRace from '../views/FraudRace.vue';
import Activities from '../views/Activities.vue';
import SmartQa from '../views/SmartQa.vue';
import Neighbor from '../views/Neighbor.vue';
import Expert from '../views/Expert.vue';
import Canteen from '../views/Canteen.vue';
import Nursing from '../views/Nursing.vue';
import Convenience from '../views/Convenience.vue';
import Volunteer from '../views/Volunteer.vue';
import Profile from '../views/Profile.vue';

const routes = [
  { path: '/login', component: Login, meta: { public: true } },
  { path: '/register', component: Register, meta: { public: true } },
  {
    path: '/',
    component: Layout,
    children: [
      { path: '', redirect: '/home' },
      { path: 'home', component: Home, meta: { title: '首页' } },
      { path: 'reminders', redirect: { path: '/health', query: { tab: 'medicine' } } },
      { path: 'health', component: HealthMetrics, meta: { title: '健康档案' } },
      { path: 'guardian', component: Guardian, meta: { title: '平安守护' } },
      { path: 'fraud', component: FraudGuard, meta: { title: '反诈防骗' } },
      { path: 'fraud-race', component: FraudRace, meta: { title: '反诈大闯关' } },
      { path: 'activities', component: Activities, meta: { title: '社区活动' } },
      { path: 'canteen', component: Canteen, meta: { title: '社区食堂' } },
      { path: 'neighbor', component: Neighbor, meta: { title: '邻里互助' } },
      { path: 'nursing', component: Nursing, meta: { title: '社区养老' } },
      { path: 'convenience', component: Convenience, meta: { title: '便民信息' } },
      { path: 'expert', component: Expert, meta: { title: '能人工作台' } },
      { path: 'volunteer', component: Volunteer, meta: { title: '志愿服务' } },
      { path: 'smartqa', component: SmartQa, meta: { title: '智能客服' } },
      { path: 'profile', component: Profile, meta: { title: '我的' } }
    ]
  }
];

const router = createRouter({ history: createWebHashHistory(), routes });

router.beforeEach((to) => {
  if (to.meta.public) { return true; }
  const user = store.load();
  if (!user) { return '/login'; }
  if (user.role === 'EXPERT') {
    return to.path === '/expert' ? true : '/expert';
  }
  if (to.path === '/expert') { return '/home'; }
  return true;
});

export default router;
