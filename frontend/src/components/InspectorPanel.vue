<script setup>
defineProps({
  tools: { type: Array, default: () => [] },
  selectedAgentObj: { type: Object, default: null },
  logs: { type: Array, default: () => [] }
});

const emit = defineEmits(['clearLogs']);
</script>

<template>
  <aside class="inspector">
    <section class="inspect-section">
      <div class="section-head"><h2>已注册工具</h2><span class="count-badge">{{ tools.length }}</span></div>
      <div class="tool-list">
        <div v-for="t in tools" :key="t.name" class="tool-card">
          <div class="tool-name"><svg class="icon"><use href="#i-tools"/></svg>{{ t.name }}</div>
          <div class="tool-desc">{{ t.description }}</div>
        </div>
      </div>
    </section>

    <section class="inspect-section">
      <div class="section-head"><h2>当前专家</h2></div>
      <div class="detail-card">
        <p v-if="!selectedAgentObj" class="muted">点击左侧智能体卡片查看完整配置。</p>
        <template v-else>
          <h3>{{ selectedAgentObj.name || selectedAgentObj.id }}</h3>
          <div class="detail-row"><span>id</span><span>{{ selectedAgentObj.id }}</span></div>
          <div class="detail-row"><span>模型</span><span>{{ selectedAgentObj.effectiveModel }}</span></div>
          <div class="detail-row"><span>modelConfigId</span><span>{{ selectedAgentObj.modelConfigId || '（默认）' }}</span></div>
          <div class="detail-row"><span>温度</span><span>{{ selectedAgentObj.temperature ?? '默认' }}</span></div>
          <div class="detail-row"><span>工具</span><span>{{ (selectedAgentObj.tools || []).join(', ') || '无' }}</span></div>
          <div class="detail-prompt">{{ selectedAgentObj.systemPrompt }}</div>
        </template>
      </div>
    </section>

    <section class="inspect-section">
      <div class="section-head">
        <h2>运行日志</h2>
        <button class="mini-btn ghost" @click="emit('clearLogs')">清空</button>
      </div>
      <div class="log-list">
        <div v-for="(l, i) in logs" :key="i" class="log-item" :class="l.type">
          <time>{{ l.time }}</time><span>{{ l.text }}</span>
        </div>
      </div>
    </section>
  </aside>
</template>
