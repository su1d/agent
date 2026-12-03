const $ = (sel) => document.querySelector(sel);
const state = { mode: 'supervisor', agentId: null, busy: false, agents: [], tools: [] };

const MODE_TEXT = {
  supervisor: {
    title: '主管路由',
    desc: '主管自动选择专家完成任务，并返回调用了哪些智能体。',
    hint: '主管路由会调用最合适的专家，必要时可组合多个工具。',
    pill: '主管路由'
  },
  rag: {
    title: '知识库问答',
    desc: '从 docs 目录检索相关文档块，生成答案并给出出处。',
    hint: '需要先执行左侧「文档入库」；应用重启后需重新入库。',
    pill: '知识库'
  },
  invoke: {
    title: '指定专家',
    desc: '绕过主管，直接调用选中的智能体，适合调试单个配置。',
    hint: '直接调用选中的智能体，不会经过主管路由。',
    pill: '指定专家'
  }
};

function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[c]);
}

function now() {
  return new Date().toLocaleTimeString('zh-CN', { hour12: false });
}

async function api(path, options = {}) {
  const response = await fetch(path, {
    method: options.method || 'GET',
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    body: options.body
  });
  const text = await response.text();
  let data;
  try { data = text ? JSON.parse(text) : null; } catch (_) { data = text; }
  if (!response.ok) {
    const message = (data && (data.message || data.error)) || text || ('HTTP ' + response.status);
    throw new Error(message);
  }
  return data;
}

function friendlyError(error) {
  const raw = String(error && error.message ? error.message : error);
  const lower = raw.toLowerCase();
  if (/11434|ollama|connection refused|failed to connect|econnrefused/.test(lower)) {
    return '无法连接 Ollama（localhost:11434）。请先安装并启动 Ollama，再拉取模型：ollama pull nomic-embed-text 与 ollama pull qwen2.5:7b。原始信息：' + raw;
  }
  if (/timeout|timed out|read timed/.test(lower)) {
    return '本地模型推理超时。CPU 跑 7B 模型较慢，可改用更小的模型或在 application.yml 调大超时。原始信息：' + raw;
  }
  return raw;
}

function toast(message, type = '') {
  const el = $('#toast');
  el.textContent = message;
  el.className = 'toast show ' + type;
  clearTimeout(toast._timer);
  toast._timer = setTimeout(() => { el.className = 'toast'; }, 3200);
}

function log(message, type = '') {
  const list = $('#logList');
  const empty = list.querySelector('.muted');
  if (empty) empty.remove();
  const row = document.createElement('div');
  row.className = 'log-item ' + type;
  row.innerHTML = '<time>' + esc(now()) + '</time><span>' + esc(message) + '</span>';
  list.insertBefore(row, list.firstChild);
  while (list.children.length > 30) list.removeChild(list.lastChild);
}

function setBackend(ok, text) {
  $('#backendPill').querySelector('.dot').className = 'dot ' + (ok ? 'ok' : 'bad');
  $('#backendText').textContent = ok ? ('服务在线' + (text ? ' · ' + text : '')) : '服务未连接';
}

async function loadHealth() {
  try {
    const data = await api('/api/rag/health');
    setBackend(true, data && data.status);
  } catch (error) {
    setBackend(false);
    log('后端健康检查失败：' + friendlyError(error), 'bad');
  }
}

function renderAgents() {
  const list = $('#agentList');
  if (!state.agents.length) {
    list.innerHTML = '<div class="muted" style="font-size:11px;padding:6px">未发现启用的智能体，请检查 agents 目录。</div>';
    return;
  }
  list.innerHTML = state.agents.map((a) => {
    const tags = (a.tools || []).map((t) => '<span class="tag">' + esc(t) + '</span>').join('');
    const model = a.model ? '<span class="tag teal">' + esc(a.model) + '</span>' : '';
    const active = state.mode === 'invoke' && state.agentId === a.id ? ' active' : '';
    return '<button class="agent-card' + active + '" data-id="' + esc(a.id) + '">'
      + '<div class="agent-top"><span class="agent-avatar"><svg class="icon"><use href="#i-spark"/></svg></span>'
      + '<span class="agent-name">' + esc(a.name || a.id) + '</span></div>'
      + '<div class="agent-id">' + esc(a.id) + '</div>'
      + '<p class="agent-desc">' + esc(a.description || '') + '</p>'
      + '<div class="agent-meta">' + tags + model + '</div></button>';
  }).join('');
  list.querySelectorAll('.agent-card').forEach((card) => {
    card.addEventListener('click', () => selectAgent(card.dataset.id));
  });
}

function selectAgent(id) {
  state.agentId = id;
  setMode('invoke');
  const agent = state.agents.find((a) => a.id === id);
  if (!agent) return;
  $('#agentDetail').innerHTML = '<h3>' + esc(agent.name || agent.id) + '</h3>'
    + '<div class="detail-row"><span>id</span><span>' + esc(agent.id) + '</span></div>'
    + '<div class="detail-row"><span>模型</span><span>' + esc(agent.model || '默认') + '</span></div>'
    + '<div class="detail-row"><span>温度</span><span>' + esc(agent.temperature ?? '默认') + '</span></div>'
    + '<div class="detail-row"><span>工具</span><span>' + esc((agent.tools || []).join(', ') || '无') + '</span></div>'
    + '<div class="detail-prompt">' + esc(agent.systemPrompt || '') + '</div>';
}

async function loadAgents() {
  try {
    state.agents = await api('/api/agents');
    renderAgents();
    log('已加载 ' + state.agents.length + ' 个智能体', 'ok');
  } catch (error) {
    renderAgents();
    log('加载智能体失败：' + friendlyError(error), 'bad');
  }
}

async function loadTools() {
  try {
    const data = await api('/api/agents/tools');
    state.tools = data.tools || [];
    $('#toolCount').textContent = state.tools.length;
    $('#toolList').innerHTML = state.tools.length
      ? state.tools.map((t) => '<div class="tool-card"><div class="tool-name"><svg class="icon"><use href="#i-tools"/></svg>' + esc(t.name) + '</div><div class="tool-desc">' + esc(t.description || '') + '</div></div>').join('')
      : '<div class="muted" style="font-size:11px">暂无注册工具</div>';
  } catch (error) {
    log('加载工具列表失败：' + friendlyError(error), 'bad');
  }
}

function setMode(mode) {
  if (mode === 'invoke' && !state.agentId) mode = 'supervisor';
  state.mode = mode;
  const text = MODE_TEXT[mode];
  $('#chatTitle').textContent = text.title;
  $('#chatDesc').textContent = text.desc;
  $('#composerHint').textContent = text.hint;
  $('#modePill').textContent = text.pill;
  document.querySelectorAll('.mode-btn').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.mode === mode);
  });
  const invokeBtn = document.querySelector('.mode-btn[data-mode="invoke"]');
  if (invokeBtn) invokeBtn.hidden = !state.agentId;
  renderAgents();
}

function clearEmpty() {
  const empty = $('#emptyState');
  if (empty) empty.remove();
}

function appendMessage(role, html, extraHtml = '') {
  clearEmpty();
  const wrap = document.createElement('div');
  wrap.className = 'msg ' + role;
  const avatar = role === 'user' ? '#i-user' : (role === 'error' ? '#i-alert' : '#i-spark');
  const label = role === 'user' ? '你' : (role === 'error' ? '错误' : 'Agent Console');
  wrap.innerHTML = '<div class="msg-avatar"><svg class="icon"><use href="' + avatar + '"/></svg></div>'
    + '<div class="msg-body"><div class="msg-label">' + label + '</div>'
    + '<div class="msg-text">' + html + '</div>'
    + (extraHtml ? '<div class="msg-extra">' + extraHtml + '</div>' : '') + '</div>';
  $('#messages').appendChild(wrap);
  $('#messages').scrollTop = $('#messages').scrollHeight;
  return wrap;
}

function appendLoading() {
  clearEmpty();
  const wrap = appendMessage('assistant', '<span class="typing"><i></i><i></i><i></i></span>');
  wrap.id = 'loadingMsg';
  return wrap;
}

function removeLoading() {
  const el = $('#loadingMsg');
  if (el) el.remove();
}

function callsHtml(calls, label) {
  if (!calls || !calls.length) return '';
  return '<div class="extra-row"><span class="extra-label">' + esc(label) + '</span>'
    + calls.map((c) => '<span class="call-badge">' + esc(c) + '</span>').join('') + '</div>';
}

function sourcesHtml(sources) {
  if (!sources || !sources.length) return '';
  return '<div class="extra-row"><span class="extra-label">引用出处</span></div>'
    + sources.map((s) => '<div class="source-card"><div class="source-top">'
      + '<span class="source-id">' + esc(s.documentId) + '</span>'
      + '<span class="muted">' + esc(s.source) + '</span>'
      + '<span class="source-score">score ' + esc(s.score) + '</span></div>'
      + '<div class="source-content">' + esc(s.contentPreview) + '</div></div>').join('');
}

function evalHtml(data) {
  const s = data.summary || {};
  const rows = (data.results || []).map((r) => {
    const c = r.evalCase || {};
    return '<tr><td>' + esc(c.id) + '</td><td>' + esc(c.question) + '</td>'
      + '<td class="' + (r.recallHit ? 'yes' : 'no') + '">' + (r.recallHit ? '命中' : '未中') + '</td>'
      + '<td class="' + (r.keywordHit ? 'yes' : 'no') + '">' + (r.keywordHit ? '命中' : '未中') + '</td></tr>';
  }).join('');
  return '<div class="summary-grid">'
    + '<div class="summary-box"><b>' + esc(s.total) + '</b><span>总题数</span></div>'
    + '<div class="summary-box"><b class="yes">' + esc(s.recallHits) + '</b><span>召回命中</span></div>'
    + '<div class="summary-box"><b class="yes">' + esc(s.keywordHits) + '</b><span>答案命中</span></div></div>'
    + '<table class="eval-table"><thead><tr><th>编号</th><th>问题</th><th>召回</th><th>答案</th></tr></thead><tbody>' + rows + '</tbody></table>';
}

async function sendQuestion(question) {
  if (state.busy || !question || !question.trim()) return;
  const q = question.trim();
  state.busy = true;
  $('#sendBtn').disabled = true;
  $('#questionInput').value = '';
  appendMessage('user', esc(q));
  appendLoading();
  try {
    let data;
    if (state.mode === 'supervisor') {
      data = await api('/api/agents/ask', { method: 'POST', body: JSON.stringify({ question: q }) });
      removeLoading();
      appendMessage('assistant', esc(data.answer || ''), callsHtml(data.agentsCalled, '调用专家'));
    } else if (state.mode === 'rag') {
      data = await api('/api/rag/ask', { method: 'POST', body: JSON.stringify({ question: q }) });
      removeLoading();
      appendMessage('assistant', esc(data.answer || ''), sourcesHtml(data.sources));
    } else {
      data = await api('/api/agents/invoke/' + encodeURIComponent(state.agentId), { method: 'POST', body: JSON.stringify({ question: q }) });
      removeLoading();
      appendMessage('assistant', esc(data.answer || ''), callsHtml([data.agent], '执行专家'));
    }
    log('问答完成：' + q.slice(0, 30), 'ok');
  } catch (error) {
    removeLoading();
    const message = friendlyError(error);
    appendMessage('error', esc(message));
    log('问答失败：' + message, 'bad');
  } finally {
    state.busy = false;
    $('#sendBtn').disabled = false;
    $('#questionInput').focus();
  }
}

async function runAction(btn, path, successMessage, renderer) {
  if (state.busy) return;
  state.busy = true;
  btn.disabled = true;
  appendLoading();
  try {
    const data = await api(path, { method: 'POST' });
    removeLoading();
    appendMessage('assistant', esc(successMessage), renderer ? renderer(data) : '');
    toast(successMessage, 'ok');
    log(successMessage, 'ok');
  } catch (error) {
    removeLoading();
    const message = friendlyError(error);
    appendMessage('error', esc(message));
    toast(message, 'bad');
    log(message, 'bad');
  } finally {
    state.busy = false;
    btn.disabled = false;
  }
}

function bindEvents() {
  document.querySelectorAll('.mode-btn').forEach((btn) => {
    btn.addEventListener('click', () => setMode(btn.dataset.mode));
  });

  document.querySelectorAll('.suggest').forEach((btn) => {
    btn.addEventListener('click', () => sendQuestion(btn.dataset.q));
  });

  $('#sendBtn').addEventListener('click', () => sendQuestion($('#questionInput').value));

  $('#questionInput').addEventListener('keydown', (event) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      sendQuestion($('#questionInput').value);
    }
  });

  $('#reloadBtn').addEventListener('click', async (event) => {
    const btn = event.currentTarget;
    btn.disabled = true;
    try {
      const data = await api('/api/agents/reload', { method: 'POST' });
      toast('配置已重载：加载 ' + data.loaded + ' 个，跳过 ' + data.skipped + ' 个', data.skipped ? '' : 'ok');
      log('配置重载：' + JSON.stringify(data.agents || []), data.skipped ? 'bad' : 'ok');
      state.agentId = null;
      await loadAgents();
      $('#agentDetail').innerHTML = '<p class="muted">点击左侧智能体卡片查看完整配置。</p>';
      setMode(state.mode === 'invoke' ? 'supervisor' : state.mode);
    } catch (error) {
      toast(friendlyError(error), 'bad');
      log('重载失败：' + friendlyError(error), 'bad');
    } finally {
      btn.disabled = false;
    }
  });

  $('#ingestBtn').addEventListener('click', (event) => {
    runAction(event.currentTarget, '/api/rag/ingest', '文档入库完成', (data) =>
      '<div class="extra-row"><span class="call-badge">文件 ' + esc(data.fileCount) + '</span>'
      + '<span class="call-badge">分块 ' + esc(data.chunkCount) + '</span></div>'
      + '<div class="source-content">' + esc((data.fileNames || []).join('、')) + '</div>');
  });

  $('#evalBtn').addEventListener('click', (event) => {
    runAction(event.currentTarget, '/api/rag/eval', '批量评估完成', evalHtml);
  });

  $('#clearBtn').addEventListener('click', (event) => {
    runAction(event.currentTarget, '/api/rag/clear', '向量库已清空（内存库，重启后本就为空）');
  });

  $('#clearLogBtn').addEventListener('click', () => {
    $('#logList').innerHTML = '<div class="log-item muted">等待操作…</div>';
  });
}

async function init() {
  bindEvents();
  setMode('supervisor');
  await Promise.all([loadHealth(), loadAgents(), loadTools()]);
}

init();
