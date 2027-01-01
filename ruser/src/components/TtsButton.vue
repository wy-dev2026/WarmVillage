<template>
  <button class="btn plain" @click="speak">
    朗读
  </button>
</template>

<script>
import api from '../api';

export default {
  name: 'TtsButton',
  props: {
    text: { type: String, default: '' },
    elderlyId: { type: [Number, String], default: null }
  },
  methods: {
    speak() {
      const text = (this.text || '').trim();
      if (!text) { return; }
      if (window.speechSynthesis) {
        window.speechSynthesis.cancel();
        const u = new SpeechSynthesisUtterance(text);
        u.lang = 'zh-CN';
        u.rate = 0.9;
        window.speechSynthesis.speak(u);
      }
      const body = { text };
      if (this.elderlyId) { body.elderlyId = Number(this.elderlyId); }
      api.post('/tts', body).catch(() => {});
    }
  }
};
</script>
