const API_BASE = import.meta.env.VITE_API_BASE || '';

async function request(path, options = {}) {
  const controller = new AbortController();
  const timeoutMs = options.timeout || 60000;
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    const response = await fetch(`${API_BASE}${path}`, {
      method: options.method || 'GET',
      headers: {
        'Content-Type': 'application/json',
        ...(options.headers || {})
      },
      body: options.body,
      signal: controller.signal
    });

    const text = await response.text();
    let data;
    try {
      data = text ? JSON.parse(text) : null;
    } catch (_) {
      data = text;
    }

    if (!response.ok) {
      const message = (data && (data.message || data.error)) || text || `HTTP ${response.status}`;
      throw new Error(message);
    }
    return data;
  } catch (error) {
    if (error.name === 'AbortError') {
      throw new Error(`请求超时（${Math.round(timeoutMs / 1000)} 秒）：模型服务无响应`);
    }
    throw error;
  } finally {
    clearTimeout(timer);
  }
}

export function friendlyError(error) {
  const raw = String(error && error.message ? error.message : error);
  const lower = raw.toLowerCase();
  if (/11434|ollama|connection refused|failed to connect|econnrefused/.test(lower)) {
    return `无法连接 Ollama（localhost:11434）。请在「模型配置」里切换到云端模型，或安装并启动 Ollama。原始信息：${raw}`;
  }
  if (/401|unauthorized|invalid api key|authentication/.test(lower)) {
    return `API Key 无效或已过期，请在「模型配置」里检查。原始信息：${raw}`;
  }
  if (/timeout|timed out|请求超时/.test(lower)) {
    return `请求超时：模型服务无响应。本地 7B 模型推理较慢，可换更小模型或云端模型。原始信息：${raw}`;
  }
  return raw;
}

export const api = {
  health: () => request('/api/rag/health'),
  listAgents: () => request('/api/agents'),
  listTools: () => request('/api/agents/tools'),
  reloadAgents: () => request('/api/agents/reload', { method: 'POST' }),

  askSupervisor: (question) => request('/api/agents/ask', {
    method: 'POST',
    body: JSON.stringify({ question })
  }),
  askRag: (question) => request('/api/rag/ask', {
    method: 'POST',
    body: JSON.stringify({ question })
  }),
  invokeAgent: (id, question) => request(`/api/agents/invoke/${encodeURIComponent(id)}`, {
    method: 'POST',
    body: JSON.stringify({ question })
  }),

  ingest: () => request('/api/rag/ingest', { method: 'POST', timeout: 180000 }),
  evaluate: () => request('/api/rag/eval', { method: 'POST', timeout: 180000 }),
  clearVectorStore: () => request('/api/rag/clear', { method: 'POST' }),

  listModels: () => request('/api/models'),
  saveModel: (payload) => request('/api/models', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  deleteModel: (id) => request(`/api/models/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  reloadModels: () => request('/api/models/reload', { method: 'POST' })
};
