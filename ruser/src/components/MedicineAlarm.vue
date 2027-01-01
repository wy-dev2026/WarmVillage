<template>
  <div v-if="ringing" class="alarm-mask" role="alertdialog" aria-label="吃药闹钟">
    <div class="alarm-box">
      <span class="alarm-badge">吃药闹钟</span>
      <div class="alarm-time">{{ ringing.alarmTime }}</div>
      <p class="alarm-med">{{ ringing.medicineName || '请按时服药' }}</p>
      <p class="alarm-tip">到点啦，请按医嘱吃药；吃完点下面的大按钮告诉家人。</p>
      <button type="button" class="alarm-ok" :disabled="submitting" @click="confirmRinging">
        {{ submitting ? '正在确认…' : '我已吃药' }}
      </button>
      <button type="button" class="alarm-snooze" @click="snooze">10 分钟后再提醒</button>
      <p v-if="error" class="alarm-error">{{ error }}</p>
    </div>
  </div>
</template>

<script>
import { store } from '../store';
import { alarmStore } from '../alarms';

function pad(n) { return n < 10 ? '0' + n : '' + n; }
function hhmm(d) { return pad(d.getHours()) + ':' + pad(d.getMinutes()); }
function dateKey(d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); }

export default {
  name: 'MedicineAlarm',
  data() {
    return {
      ringing: null,
      submitting: false,
      error: '',
      timer: null,
      voiceTimer: null,
      fired: {},
      snoozed: {}
    };
  },
  computed: {
    isElder() { return !!(store.user && store.user.role === 'ELDER'); }
  },
  async mounted() {
    if (!this.isElder) { return; }
    window.addEventListener('medicine-alarm-changed', this.reload);
    await alarmStore.load();
    this.check();
    this.timer = setInterval(this.check, 15000);
  },
  beforeUnmount() {
    window.removeEventListener('medicine-alarm-changed', this.reload);
    if (this.timer) { clearInterval(this.timer); }
    this.stopVoice();
  },
  methods: {
    async reload() {
      await alarmStore.load();
      this.check();
    },
    /** 每 15 秒检查一次：到点且今日未确认的闹钟就响铃（允许迟到 10 分钟补响）。 */
    check() {
      if (this.ringing) { return; }
      const now = new Date();
      const key = hhmm(now);
      const today = dateKey(now);
      const nowMinutes = now.getHours() * 60 + now.getMinutes();

      for (const a of alarmStore.alarms) {
        if (a.enabled !== 1 || a.firedToday) { continue; }
        if (!a.alarmTime) { continue; }
        const parts = a.alarmTime.split(':');
        const alarmMinutes = Number(parts[0]) * 60 + Number(parts[1]);
        const snoozeUntil = this.snoozed[a.id + '-' + today];
        if (snoozeUntil && nowMinutes >= snoozeUntil && nowMinutes - alarmMinutes <= 60) {
          this.ring(a);
          return;
        }
        const fireKey = a.id + '-' + today;
        if (this.fired[fireKey]) { continue; }
        if (a.alarmTime === key && nowMinutes - alarmMinutes <= 10) {
          this.fired[fireKey] = true;
          this.ring(a);
          return;
        }
      }
    },
    ring(alarm) {
      this.ringing = { ...alarm };
      this.error = '';
      this.notify(alarm);
      this.speak(alarm);
      if (this.voiceTimer) { clearInterval(this.voiceTimer); }
      let times = 1;
      this.voiceTimer = setInterval(() => {
        if (!this.ringing || times >= 8) {
          this.stopVoice();
          return;
        }
        times += 1;
        this.speak(alarm);
      }, 9000);
    },
    speak(alarm) {
      if (!window.speechSynthesis) { return; }
      const text = '吃药闹钟时间到了，请按时服用' + (alarm.medicineName || '药物') + '。吃完请点击我已吃药。';
      const u = new SpeechSynthesisUtterance(text);
      u.lang = 'zh-CN';
      u.rate = 0.9;
      u.volume = 1;
      window.speechSynthesis.speak(u);
    },
    stopVoice() {
      if (this.voiceTimer) { clearInterval(this.voiceTimer); this.voiceTimer = null; }
      if (window.speechSynthesis) { window.speechSynthesis.cancel(); }
    },
    notify(alarm) {
      try {
        if (window.Notification && Notification.permission === 'granted') {
          new Notification('吃药闹钟 ' + alarm.alarmTime, {
            body: (alarm.medicineName || '请按时服药') + ' · 点开居民端确认',
            tag: 'medicine-alarm'
          });
        }
      } catch (e) { /* 浏览器不支持则忽略 */ }
    },
    async confirmRinging() {
      if (!this.ringing) { return; }
      this.submitting = true;
      this.error = '';
      try {
        await alarmStore.confirm(this.ringing);
        this.stopVoice();
        this.ringing = null;
      } catch (e) {
        this.error = '确认失败：' + (e.message || '网络异常');
      } finally {
        this.submitting = false;
      }
    },
    snooze() {
      if (!this.ringing) { return; }
      const now = new Date();
      const until = now.getHours() * 60 + now.getMinutes() + 10;
      this.snoozed[this.ringing.id + '-' + dateKey(now)] = until;
      this.stopVoice();
      this.ringing = null;
    }
  }
};
</script>

<style scoped>
.alarm-mask {
  position: fixed; inset: 0; z-index: 300;
  display: grid; place-items: center; padding: 24px;
  background: rgba(24, 34, 30, .58);
  backdrop-filter: blur(3px);
  animation: maskIn .22s ease;
}
@keyframes maskIn { from { opacity: 0; } to { opacity: 1; } }

.alarm-box {
  width: min(560px, 94vw);
  padding: 34px 32px 28px;
  border-radius: 28px;
  background: linear-gradient(160deg, #fff, #fff6f1);
  border: 2px solid #f0c9b8;
  box-shadow: 0 30px 70px rgba(20, 40, 34, .34);
  text-align: center;
  animation: boxIn .26s cubic-bezier(.2, .9, .3, 1.2);
}
@keyframes boxIn { from { transform: scale(.9) translateY(14px); opacity: 0; } to { transform: none; opacity: 1; } }

.alarm-badge {
  display: inline-flex; padding: 6px 18px; border-radius: 999px;
  background: #fdeae4; color: #b4553a; font-size: 15px; font-weight: 800; letter-spacing: 1px;
}
.alarm-time {
  margin: 14px 0 4px; font-size: 68px; font-weight: 800; line-height: 1;
  color: #1f322b; letter-spacing: 2px; font-variant-numeric: tabular-nums;
}
.alarm-med { margin: 10px 0 0; font-size: 25px; font-weight: 750; color: #217667; }
.alarm-tip { margin: 10px 0 22px; font-size: 17px; color: #6d7b75; line-height: 1.7; }

.alarm-ok {
  width: 100%; min-height: 72px; border: 0; border-radius: 20px;
  background: linear-gradient(120deg, #1c6c60, #35a284); color: #fff;
  font-size: 25px; font-weight: 800; cursor: pointer;
  box-shadow: 0 14px 30px rgba(33, 118, 103, .3);
}
.alarm-ok:disabled { opacity: .7; cursor: default; }
.alarm-snooze {
  width: 100%; min-height: 54px; margin-top: 12px; border: 0; border-radius: 16px;
  background: #f1f5f2; color: #4a6059; font-size: 18px; font-weight: 700; cursor: pointer;
}
.alarm-error { margin: 12px 0 0; color: #b4423e; font-size: 15px; font-weight: 650; }
</style>
