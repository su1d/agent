<script setup>
import { computed, ref, watch } from 'vue';

const props = defineProps({
  model: { type: Object, default: null },
  saving: { type: Boolean, default: false }
});

const emit = defineEmits(['update:model', 'save', 'delete', 'close']);

const form = ref(null);

watch(
  () => props.model,
  (value) => {
    form.value = value ? { ...value } : null;
  },
  { immediate: true }
);

function update(field, value) {
  if (!form.value) return;
  const next = { ...form.value, [field]: value };
  form.value = next;
  emit('update:model', next);
}

const idField = computed({ get: () => form.value?.id || '', set: (v) => update('id', v) });
const nameField = computed({ get: () => form.value?.name || '', set: (v) => update('name', v) });
const providerField = computed({ get: () => form.value?.provider || 'openai', set: (v) => update('provider', v) });
const baseUrlField = computed({ get: () => form.value?.baseUrl || '', set: (v) => update('baseUrl', v) });
const modelField = computed({ get: () => form.value?.model || '', set: (v) => update('model', v) });
const apiKeyField = computed({ get: () => form.value?.apiKey || '', set: (v) => update('apiKey', v) });
const temperatureField = computed({ get: () => form.value?.temperature ?? '', set: (v) => update('temperature', v) });
const defaultField = computed({ get: () => !!form.value?.defaultModel, set: (v) => update('defaultModel', v) });
const enabledField = computed({ get: () => !!form.value?.enabled, set: (v) => update('enabled', v) });
</script>

<template>
  <main class="model-panel">
    <div v-if="!form" class="model-empty">
      <div class="empty-orb"><svg class="icon"><use href="#i-cpu"/></svg></div>
      <h2>配置你的模型</h2>
      <p>本地 Ollama 免费离线；云端填 DeepSeek / 通义千问 / OpenAI 的兼容端点与 API Key。</p>
      <p class="muted">保存后即可在左侧智能体上指定使用该模型，无需重启服务。</p>
    </div>

    <div v-else class="model-form">
      <div class="form-head">
        <h1>{{ form._isNew ? '新增模型' : `编辑模型 · ${form.id}` }}</h1>
        <button class="mini-btn ghost" @click="emit('close')">
          <svg class="icon"><use href="#i-close"/></svg>关闭
        </button>
      </div>

      <div class="form-grid">
        <label>
          标识 ID<small>英文小写，智能体引用它</small>
          <input v-model="idField" :disabled="!form._isNew" placeholder="如 deepseek" />
        </label>
        <label>
          显示名称<input v-model="nameField" placeholder="如 DeepSeek 云端" />
        </label>
        <label>
          类型
          <select v-model="providerField">
            <option value="ollama">本地 Ollama</option>
            <option value="openai">OpenAI 兼容（云端）</option>
          </select>
        </label>
        <label>
          服务地址 baseUrl
          <input v-model="baseUrlField" :placeholder="form.provider === 'openai' ? 'https://api.deepseek.com' : 'http://localhost:11434'" />
        </label>
        <label>
          模型名
          <input v-model="modelField" :placeholder="form.provider === 'openai' ? 'deepseek-chat' : 'qwen2.5:7b'" />
        </label>
        <label>
          API Key
          <small v-if="form.hasApiKey">当前已设置：{{ form.apiKeyMasked }}，留空或保持脱敏值则不改</small>
          <small v-else>本地 Ollama 无需填写</small>
          <input v-model="apiKeyField" type="password" :placeholder="form.provider === 'openai' ? 'sk-...' : '本地模型无需 API Key'" />
        </label>
        <label>
          温度<small>留空用模型默认</small>
          <input v-model="temperatureField" type="number" step="0.1" min="0" max="2" placeholder="如 0.3" />
        </label>
        <div class="form-checks">
          <label class="check"><input type="checkbox" v-model="defaultField" /> 设为默认模型</label>
          <label class="check"><input type="checkbox" v-model="enabledField" /> 启用</label>
        </div>
      </div>

      <div class="form-actions">
        <button class="primary-btn" @click="emit('save')" :disabled="saving">
          <svg class="icon"><use href="#i-check"/></svg>{{ saving ? '保存中…' : '保存配置' }}
        </button>
        <button v-if="!form._isNew" class="danger-btn" @click="emit('delete')">
          <svg class="icon"><use href="#i-trash"/></svg>删除
        </button>
      </div>

      <p class="form-note">
        API Key 明文保存在本地 backend/models/models.json（已在 .gitignore 排除，不会提交到 Git）。页面只显示后 4 位。
      </p>
    </div>
  </main>
</template>
