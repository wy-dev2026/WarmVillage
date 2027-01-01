import { createApp } from 'vue';
import ElementPlus from 'element-plus';
import 'element-plus/dist/index.css';
import * as echarts from 'echarts';
import App from './App.vue';
import router from './router';
import './styles.css';

// 规避浏览器 ResizeObserver 良性循环告警（Element Plus 表格/弹层调整布局时触发，影响页面功能）：
// 把回调延后到下一帧执行，并忽略残留的 ResizeObserver loop 运行时错误。
const NativeResizeObserver = window.ResizeObserver;
if (NativeResizeObserver && !window.__warmRoPatched) {
  window.__warmRoPatched = true;
  window.ResizeObserver = class extends NativeResizeObserver {
    constructor(callback) {
      super((entries, observer) => {
        window.requestAnimationFrame(() => {
          try {
            callback(entries, observer);
          } catch (e) {
            // 目标已卸载时忽略
          }
        });
      });
    }
  };
}
window.addEventListener('error', (e) => {
  const msg = (e && (e.message || (e.error && e.error.message))) || '';
  if (/ResizeObserver loop/i.test(msg)) {
    e.preventDefault();
    e.stopImmediatePropagation();
  }
}, true);

const app = createApp(App);
app.use(router);
app.use(ElementPlus);
app.config.globalProperties.$echarts = echarts;
app.mount('#app');
