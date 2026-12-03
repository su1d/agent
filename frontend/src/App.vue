<script setup>
import { computed, onMounted, ref } from 'vue';
import IconSprite from './components/IconSprite.vue';
import AppSidebar from './components/AppSidebar.vue';
import ChatPanel from './components/ChatPanel.vue';
import ModelPanel from './components/ModelPanel.vue';
import InspectorPanel from './components/InspectorPanel.vue';
import ToastMessage from './components/ToastMessage.vue';
import { api, friendlyError } from './api.js';

const MODE_TEXT = {
  supervisor: {
    title: '主管路由',
    desc: '主管自动选择专家完成任务，并返回调用了哪些智能体。',
    hint: '主管路由会调用最合适的专家，必要时可组合多个工具。'
  },
  rag: {
    title: '知识库问答',
    desc: '从 backend/docs 目录检索相关文档块，生成答案并给出出处。',
    hint: '需要先执行左侧「文档入库」；应用重启后需重新入库。'
  },
  invoke: {
    title: '指定专家',
    desc: '绕过主管，直接调用选中的智能体，适合调试单个配置。',
    hint: '直接调用选中的智能体，不会经过主管路由。'
  }
};

const sideTab = ref('chat');
const backendOk = ref(false);
const busy = ref(false);
const saving = ref(false);
const modes = [
  { key: 'supervisor', label: '主管路由' },
  { key: 'rag', label: '知识库' },
  { key: 'invoke', label: '指定专家' }
];
const mode = ref('supervisor');
const draft = ref('');
const agents = ref([]);
const tools = ref([]);
const models = ref([]);
const selectedAgent = ref(null);
const messages = ref([]);
const logs = ref([]);
const toast = ref({ text: '', type: '' });
const editingModel = ref(null);
let msgSeq = 0;

const suggestions = [
  'X200 的工作电压是多少？',
  'X200 支持语音助手控制吗？',
  '帮我计算 128 乘以 24',
  '售后政策里保修期是多久？'
];

const selectedAgentObj = computed(() => agents.value.find((a) => a.id === selectedAgent.value) || null);
const defaultModel = computed(() => models.value.find((m) => m.defaultModel) || models.value[0] || null);
const activeModelLabel = computed(() => {
  const m = defaultModel.value;
  return m ? `${m.name || m.id} · ${m.model || '默认'}` : '未配置模型';
});
const modeInfo = computed(() => ({
  ...MODE_TEXT[mode.value],
  activeModelLabel: activeModelLabel.value
}));

function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
  })[c]);
}

function now() {
  return new Date().toLocaleTimeString('zh-CN', { hour12: false });
}

function showToast(text, type = '') {
  toast.value = { text, type };
  setTimeout(() => {
    if (toast.value.text === text) toast.value = { text: '', type: '' };
  }, 3200);
}

function addLog(text, type = '') {
  logs.value.unshift({ time: now(), text, type });
  if (logs.value.length > 30) logs.value.pop();
}

async function loadHealth() {
  try {
    const data = await api.health();
    backendOk.value = !!(data && data.status === 'UP');
  } catch (error) {
    backendOk.value = false;
    addLog(`后端健康检查失败：${friendlyError(error)}`, 'bad');
  }
}

async function loadAgents() {
  try {
    agents.value = await api.listAgents();
    addLog(`已加载 ${agents.value.length} 个智能体`, 'ok');
  } catch (error) {
    addLog(`加载智能体失败：${friendlyError(error)}`, 'bad');
  }
}

async function loadTools() {
  try {
    const data = await api.listTools();
    tools.value = (data && data.tools) || [];
  } catch (error) {
    addLog(`加载工具失败：${friendlyError(error)}`, 'bad');
  }
}

async function loadModels() {
  try {
    const data = await api.listModels();
    models.value = (data && data.models) || [];
  } catch (error) {
    addLog(`加载模型配置失败：${friendlyError(error)}`, 'bad');
  }
}

async function reloadAgents() {
  try {
    const data = await api.reloadAgents();
    showToast(`智能体已重载：加载 ${data.loaded} 个`, data.skipped ? '' : 'ok');
    addLog(`智能体重载：${JSON.stringify(data.agents || [])}`, 'ok');
    await loadAgents();
  } catch (error) {
    showToast(friendlyError(error), 'bad');
  }
}

function setMode(key) {
  if (key === 'invoke' && !selectedAgent.value) return;
  mode.value = key;
}

function selectAgent(id) {
  selectedAgent.value = id;
  setMode('invoke');
}

function pushMessage(role, html, extra = '') {
  messages.value.push({ id: ++msgSeq, role, html, extra });
}

function callsHtml(calls, label) {
  if (!calls || !calls.length) return '';
  return `<div class="extra-row"><span class="extra-label">${esc(label)}</span>`
    + calls.map((c) => `<span class="call-badge">${esc(c)}</span>`).join('')
    + '</div>';
}

function sourcesHtml(sources) {
  if (!sources || !sources.length) return '';
  return '<div class="extra-row"><span class="extra-label">引用出处</span></div>'
    + sources.map((s) => `<div class="source-card"><div class="source-top">`
      + `<span class="source-id">${esc(s.documentId)}</span>`
      + `<span class="muted">${esc(s.source)}</span>`
      + `<span class="source-score">score ${esc(s.score)}</span></div>`
      + `<div class="source-content">${esc(s.contentPreview)}</div></div>`).join('');
}

function ingestRenderer(data) {
  return `<div class="extra-row"><span class="call-badge">文件 ${esc(data.fileCount)}</span>`
    + `<span class="call-badge">分块 ${esc(data.chunkCount)}</span></div>`
    + `<div class="source-content">${esc((data.fileNames || []).join('、'))}</div>`;
}

function evalRenderer(data) {
  const s = data.summary || {};
  const rows = (data.results || []).map((r) => {
    const c = r.evalCase || {};
    return `<tr><td>${esc(c.id)}</td><td>${esc(c.question)}</td>`
      + `<td class="${r.recallHit ? 'yes' : 'no'}">${r.recallHit ? '命中' : '未中'}</td>`
      + `<td class="${r.keywordHit ? 'yes' : 'no'}">${r.keywordHit ? '命中' : '未中'}</td></tr>`;
  }).join('');
  return '<div class="summary-grid">'
    + `<div class="summary-box"><b>${esc(s.total)}</b><span>总题数</span></div>`
    + `<div class="summary-box"><b class="yes">${esc(s.recallHits)}</b><span>召回命中</span></div>`
    + `<div class="summary-box"><b class="yes">${esc(s.keywordHits)}</b><span>答案命中</span></div></div>`
    + `<table class="eval-table"><thead><tr><th>编号</th><th>问题</th><th>召回</th><th>答案</th></tr></thead><tbody>${rows}</tbody></table>`;
}

function removeMessage(id) {
  const idx = messages.value.findIndex((m) => m.id === id);
  if (idx >= 0) messages.value.splice(idx, 1);
}

async function sendQuestion(question) {
  const q = String(question || '').trim();
  if (busy.value || !q) return;
  busy.value = true;
  draft.value = '';
  pushMessage('user', esc(q));
  const loadingId = ++msgSeq;
  messages.value.push({
    id: loadingId,
    role: 'assistant',
    html: '已发送请求，正在等待模型响应…<span class="typing"><i></i><i></i><i></i></span>',
    extra: ''
  });

  try {
    let data;
    if (mode.value === 'supervisor') {
      data = await api.askSupervisor(q);
      removeMessage(loadingId);
      pushMessage('assistant', esc(data.answer || ''), callsHtml(data.agentsCalled, '调用专家'));
    } else if (mode.value === 'rag') {
      data = await api.askRag(q);
      removeMessage(loadingId);
      pushMessage('assistant', esc(data.answer || ''), sourcesHtml(data.sources));
    } else {
      data = await api.invokeAgent(selectedAgent.value, q);
      removeMessage(loadingId);
      pushMessage('assistant', esc(data.answer || ''), callsHtml([data.agent], '执行专家'));
    }
    addLog(`问答完成：${q.slice(0, 30)}`, 'ok');
  } catch (error) {
    removeMessage(loadingId);
    const message = friendlyError(error);
    pushMessage('error', esc(message));
    addLog(`问答失败：${message}`, 'bad');
  } finally {
    busy.value = false;
  }
}

const actionApis = {
  ingest: api.ingest,
  eval: api.evaluate,
  clear: api.clearVectorStore
};

const actionMessages = {
  ingest: '文档入库完成',
  eval: '批量评估完成',
  clear: '向量库已清空'
};

async function runAction(key) {
  if (busy.value) return;
  busy.value = true;
  const loadingId = ++msgSeq;
  messages.value.push({
    id: loadingId,
    role: 'assistant',
    html: '处理中…<span class="typing"><i></i><i></i><i></i></span>',
    extra: ''
  });

  try {
    const data = await actionApis[key]();
    const successMessage = actionMessages[key];
    removeMessage(loadingId);
    const renderer = key === 'ingest' ? ingestRenderer : (key === 'eval' ? evalRenderer : null);
    pushMessage('assistant', esc(successMessage), renderer ? renderer(data) : '');
    showToast(successMessage, 'ok');
    addLog(successMessage, 'ok');
  } catch (error) {
    removeMessage(loadingId);
    const message = friendlyError(error);
    pushMessage('error', esc(message));
    showToast(message, 'bad');
    addLog(message, 'bad');
  } finally {
    busy.value = false;
  }
}

function openNewModel() {
  editingModel.value = {
    id: '',
    name: '',
    provider: 'openai',
    baseUrl: '',
    apiKey: '',
    model: '',
    temperature: null,
    defaultModel: false,
    enabled: true,
    hasApiKey: false,
    _isNew: true
  };
}

function editModel(m) {
  editingModel.value = Object.assign({}, m, { _isNew: false });
}

async function saveModel() {
  const m = editingModel.value;
  if (!m || !m.id || !m.id.trim()) {
    showToast('请填写模型 ID', 'bad');
    return;
  }
  saving.value = true;
  try {
    const payload = {
      id: m.id.trim(),
      name: m.name,
      provider: m.provider,
      baseUrl: m.baseUrl,
      apiKey: m.apiKey,
      model: m.model,
      temperature: m.temperature === '' || m.temperature == null ? null : Number(m.temperature),
      defaultModel: !!m.defaultModel,
      enabled: !!m.enabled
    };
    const data = await api.saveModel(payload);
    showToast(data.message || '保存成功', 'ok');
    addLog(`保存模型配置：${m.id}`, 'ok');
    editingModel.value = null;
    await Promise.all([loadModels(), loadAgents()]);
  } catch (error) {
    showToast(friendlyError(error), 'bad');
    addLog(`保存模型失败：${friendlyError(error)}`, 'bad');
  } finally {
    saving.value = false;
  }
}

async function deleteModel() {
  const m = editingModel.value;
  if (!m || m._isNew) return;
  if (!window.confirm(`确定删除模型配置「${m.id}」吗？`)) return;
  try {
    const data = await api.deleteModel(m.id);
    showToast(data.message || '已删除', 'ok');
    addLog(`删除模型配置：${m.id}`, 'ok');
    editingModel.value = null;
    await Promise.all([loadModels(), loadAgents()]);
  } catch (error) {
    showToast(friendlyError(error), 'bad');
  }
}

async function reloadModels() {
  try {
    const data = await api.reloadModels();
    showToast(`模型配置已重新加载：${data.count} 个`, 'ok');
    await Promise.all([loadModels(), loadAgents()]);
  } catch (error) {
    showToast(friendlyError(error), 'bad');
  }
}

onMounted(() => {
  loadHealth();
  loadAgents();
  loadTools();
  loadModels();
});
</script>

<template>
  <IconSprite />
  <div class="app">
    <header class="topbar">
      <div class="brand">
        <div class="brand-mark"><svg class="icon"><use href="#i-network"/></svg></div>
        <div class="brand-text">
          <div class="brand-name">Agent Console</div>
          <div class="brand-sub">RAG · 多智能体 · 动态模型配置</div>
        </div>
      </div>
      <div class="topbar-right">
        <span class="pill" :class="backendOk ? '' : 'bad-pill'">
          <span class="dot" :class="backendOk ? 'ok' : 'bad'"></span>
          {{ backendOk ? '服务在线' : '服务未连接' }}
        </span>
        <span class="pill muted-pill">
          <svg class="icon" style="width:12px;height:12px"><use href="#i-cpu"/></svg>
          {{ activeModelLabel }}
        </span>
      </div>
    </header>

    <div class="layout">
      <AppSidebar
        v-model:sideTab="sideTab"
        :agents="agents"
        :models="models"
        :busy="busy"
        :mode="mode"
        :selected-agent="selectedAgent"
        @reload-agents="reloadAgents"
        @select-agent="selectAgent"
        @run-action="runAction"
        @open-new-model="openNewModel"
        @edit-model="editModel"
        @reload-models="reloadModels"
        @load-models="loadModels"
      />

      <ChatPanel
        v-if="sideTab === 'chat'"
        v-model:mode="mode"
        v-model:draft="draft"
        :modes="modes"
        :mode-info="modeInfo"
        :messages="messages"
        :busy="busy"
        :suggestions="suggestions"
        :selected-agent="selectedAgent"
        @send-question="sendQuestion"
      />

      <ModelPanel
        v-else
        :model="editingModel"
        :saving="saving"
        @update:model="editingModel = $event"
        @save="saveModel"
        @delete="deleteModel"
        @close="editingModel = null"
      />

      <InspectorPanel
        v-if="sideTab === 'chat'"
        :tools="tools"
        :selected-agent-obj="selectedAgentObj"
        :logs="logs"
        @clear-logs="logs = []"
      />
    </div>

    <ToastMessage :toast="toast" />
  </div>
</template>
