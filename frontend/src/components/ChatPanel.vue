<script setup>
import { computed, nextTick, ref, watch } from 'vue';

const props = defineProps({
  mode: { type: String, required: true },
  modes: { type: Array, required: true },
  modeInfo: { type: Object, required: true },
  messages: { type: Array, default: () => [] },
  draft: { type: String, default: '' },
  busy: { type: Boolean, default: false },
  suggestions: { type: Array, default: () => [] },
  selectedAgent: { type: String, default: null }
});

const emit = defineEmits(['update:mode', 'update:draft', 'sendQuestion']);

const messagesEl = ref(null);

const currentMode = computed({
  get: () => props.mode,
  set: (value) => emit('update:mode', value)
});

const input = computed({
  get: () => props.draft,
  set: (value) => emit('update:draft', value)
});

function scrollToBottom() {
  if (messagesEl.value) {
    messagesEl.value.scrollTop = messagesEl.value.scrollHeight;
  }
}

watch(() => props.messages.length, () => nextTick(scrollToBottom));

function avatarFor(role) {
  return role === 'user' ? '#i-user' : (role === 'error' ? '#i-alert' : '#i-spark');
}

function labelFor(role) {
  return role === 'user' ? '你' : (role === 'error' ? '错误' : 'Agent Console');
}

function send(question) {
  emit('sendQuestion', question);
}
</script>

<template>
  <main class="chat-panel">
    <div class="chat-head">
      <div class="chat-head-text">
        <h1>{{ modeInfo.title }}</h1>
        <p>{{ modeInfo.desc }}</p>
      </div>
      <div class="mode-switch">
        <button
          v-for="m in modes"
          :key="m.key"
          class="mode-btn"
          :class="{ active: currentMode === m.key }"
          @click="currentMode = m.key"
          :hidden="m.key === 'invoke' && !selectedAgent"
        >
          {{ m.label }}
        </button>
      </div>
    </div>

    <div class="messages" ref="messagesEl">
      <div class="empty-state" v-if="messages.length === 0">
        <div class="empty-orb"><svg class="icon"><use href="#i-spark"/></svg></div>
        <h2>从一个问题开始</h2>
        <p>当前模型：{{ modeInfo.activeModelLabel }}。点示例问题或在下方输入。</p>
        <div class="suggestions">
          <button v-for="q in suggestions" :key="q" class="suggest" @click="send(q)">{{ q }}</button>
        </div>
      </div>

      <div v-for="msg in messages" :key="msg.id" class="msg" :class="msg.role">
        <div class="msg-avatar"><svg class="icon"><use :href="avatarFor(msg.role)"/></svg></div>
        <div class="msg-body">
          <div class="msg-label">{{ labelFor(msg.role) }}</div>
          <div class="msg-text" v-html="msg.html"></div>
          <div class="msg-extra" v-if="msg.extra" v-html="msg.extra"></div>
        </div>
      </div>
    </div>

    <div class="composer">
      <div class="composer-box">
        <textarea
          v-model="input"
          rows="2"
          placeholder="输入问题，Enter 发送，Shift+Enter 换行"
          @keydown.enter.exact.prevent="send(input)"
        ></textarea>
        <button class="send-btn" @click="send(input)" :disabled="busy">
          <svg class="icon"><use href="#i-send"/></svg>
        </button>
      </div>
      <div class="composer-foot">
        <span>{{ modeInfo.hint }}</span>
        <span class="shortcut">Enter 发送</span>
      </div>
    </div>
  </main>
</template>
