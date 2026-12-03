<script setup>
import { computed } from 'vue';

const props = defineProps({
  sideTab: { type: String, required: true },
  agents: { type: Array, default: () => [] },
  models: { type: Array, default: () => [] },
  busy: { type: Boolean, default: false },
  mode: { type: String, default: 'supervisor' },
  selectedAgent: { type: String, default: null }
});

const emit = defineEmits([
  'update:sideTab',
  'reloadAgents',
  'selectAgent',
  'runAction',
  'openNewModel',
  'editModel',
  'reloadModels',
  'loadModels'
]);

const tab = computed({
  get: () => props.sideTab,
  set: (value) => emit('update:sideTab', value)
});

function switchToModels() {
  tab.value = 'models';
  emit('loadModels');
}
</script>

<template>
  <aside class="sidebar">
    <div class="side-tabs">
      <button :class="['side-tab', tab === 'chat' ? 'active' : '']" @click="tab = 'chat'">工作台</button>
      <button :class="['side-tab', tab === 'models' ? 'active' : '']" @click="switchToModels">模型配置</button>
    </div>

    <template v-if="tab === 'chat'">
      <section class="side-section">
        <div class="section-head">
          <h2>智能体</h2>
          <button class="mini-btn" @click="emit('reloadAgents')" :disabled="busy">
            <svg class="icon"><use href="#i-refresh"/></svg>重载
          </button>
        </div>
        <div class="agent-list">
          <div v-if="agents.length === 0" class="muted" style="font-size:11px;padding:6px">未发现启用的智能体</div>
          <button
            v-for="a in agents"
            :key="a.id"
            class="agent-card"
            :class="{ active: mode === 'invoke' && selectedAgent === a.id }"
            @click="emit('selectAgent', a.id)"
          >
            <div class="agent-top">
              <span class="agent-avatar"><svg class="icon"><use href="#i-spark"/></svg></span>
              <span class="agent-name">{{ a.name || a.id }}</span>
            </div>
            <div class="agent-id">{{ a.id }}</div>
            <p class="agent-desc">{{ a.description }}</p>
            <div class="agent-meta">
              <span class="tag teal">{{ a.effectiveModel }}</span>
              <span v-for="t in a.tools" :key="t" class="tag">{{ t }}</span>
            </div>
          </button>
        </div>
      </section>

      <section class="side-section">
        <div class="section-head"><h2>快捷操作</h2></div>
        <div class="action-stack">
          <button class="action-btn" @click="emit('runAction', 'ingest')" :disabled="busy">
            <svg class="icon"><use href="#i-db"/></svg><span>文档入库</span><small>解析 docs 并向量化</small>
          </button>
          <button class="action-btn" @click="emit('runAction', 'eval')" :disabled="busy">
            <svg class="icon"><use href="#i-chart"/></svg><span>批量评估</span><small>跑 30 题，耗时较长</small>
          </button>
          <button class="action-btn danger" @click="emit('runAction', 'clear')" :disabled="busy">
            <svg class="icon"><use href="#i-trash"/></svg><span>清空向量库</span><small>重启后也可重新入库</small>
          </button>
        </div>
      </section>

      <div class="sidebar-foot">单机运行 · 登录暂未启用</div>
    </template>

    <template v-else>
      <section class="side-section">
        <div class="section-head">
          <h2>模型列表</h2>
          <button class="mini-btn" @click="emit('openNewModel')">
            <svg class="icon"><use href="#i-plus"/></svg>新增
          </button>
        </div>
        <div class="model-list">
          <div v-if="models.length === 0" class="muted" style="font-size:11px;padding:6px">暂无模型配置</div>
          <div
            v-for="m in models"
            :key="m.id"
            class="model-card"
            @click="emit('editModel', m)"
          >
            <div class="model-top">
              <span class="model-avatar"><svg class="icon"><use href="#i-cpu"/></svg></span>
              <span class="model-name">{{ m.name || m.id }}</span>
              <span v-if="m.defaultModel" class="tag teal">默认</span>
            </div>
            <div class="model-id">{{ m.id }}</div>
            <div class="model-meta">
              <span class="tag">{{ m.provider }}</span>
              <span class="tag">{{ m.model || '默认模型名' }}</span>
              <span v-if="m.hasApiKey" class="tag">Key 已设</span>
            </div>
          </div>
        </div>
        <button class="mini-btn" style="margin-top:10px" @click="emit('reloadModels')">
          <svg class="icon"><use href="#i-refresh"/></svg>从文件重新加载
        </button>
      </section>
      <div class="sidebar-foot">配置保存在 backend/models/models.json</div>
    </template>
  </aside>
</template>
