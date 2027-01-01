import { reactive } from 'vue';
import api from './api';

/** 吃药定点闹钟的共享状态：健康档案页负责设置，全局组件负责到点响铃。 */
export const alarmStore = reactive({
  alarms: [],
  today: '',
  confirmedToday: 0,
  elderlyName: '',
  loaded: false,
  error: '',
  async load() {
    try {
      const res = await api.get('/user/medicine-alarms');
      const d = res.data || {};
      this.alarms = d.alarms || [];
      this.today = d.today || '';
      this.confirmedToday = d.confirmedToday || 0;
      this.elderlyName = d.elderlyName || '';
      this.error = '';
    } catch (e) {
      this.alarms = [];
      this.error = e.message || '闹钟加载失败';
    }
    this.loaded = true;
    return this.alarms;
  },
  async confirm(alarm) {
    await api.patch('/user/medicine-alarms', { id: alarm.id, action: 'fired' });
    alarm.firedToday = true;
    this.confirmedToday = (this.confirmedToday || 0) + 1;
  }
});

/** 设置页修改闹钟后广播，让全局响铃组件立即刷新。 */
export function notifyAlarmsChanged() {
  window.dispatchEvent(new CustomEvent('medicine-alarm-changed'));
}
