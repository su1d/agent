# 第二阶段：一人一机跑通 Java AI RAG

这是《Java 工程师 AI 学习路线》第二阶段的可运行代码骨架，对应规划文档中的 RAG 七步流程：

> 文档解析 → 分块 → Embedding → 存入向量库 → 检索 → 拼入 Prompt → 生成回答

默认方案：**Spring AI 1.1.x + Ollama 本地模型 + SimpleVectorStore 内存向量库**，零 Docker、零 API 费用、首次下载模型后可断网运行。

---

## 目录结构：前端与后端源码已分离

```text
agent/
├─ pom.xml                   多模块父工程（聚合 + 统一版本管理）
├─ backend/                  Java Spring Boot 后端
│  ├─ pom.xml
│  ├─ src/main/java/         后端 Java 源码
│  ├─ src/main/resources/    后端配置与构建后的前端静态资源
│  ├─ agents/                动态智能体 JSON 配置
│  ├─ docs/                  RAG 知识库文档
│  ├─ eval/                  评估集与评估结果
│  └─ models/                本地模型配置（含 API Key，已忽略提交）
└─ frontend/                 Vue 3 + Vite 前端源码
   ├─ index.html             Vite HTML 入口
   ├─ vite.config.js         开发代理与构建输出配置
   ├─ package.json
   └─ src/
      ├─ App.vue
      ├─ main.js
      ├─ api.js
      ├─ styles.css
      └─ components/*.vue
```

前端是标准 Vue 单文件组件工程，源码均为 `.vue` 文件。构建产物会输出到：

```text
backend/src/main/resources/static/
```

因此 Java 服务启动后仍然只需要访问：

```text
http://localhost:8080
```

开发调试 Vue 时可以单独启动前端：

```bash
cd frontend
npm install
npm run dev
```

前端开发地址为 `http://localhost:5173`，Vite 会把 `/api` 请求代理到 `http://localhost:8080`。

> 下面提到的 `docs/`、`eval/`、`agents/`、`models/` 目录，现在均位于 `backend/` 下。

### 根 pom：多模块父工程

外层 `pom.xml` 是 Maven 父工程（`packaging=pom`），作用：

- 统一管理 Spring Boot、Spring AI 版本；
- 在 `<modules>` 中聚合 `backend`；
- 后续要扩展多个服务时，新建服务目录（目录里放自己的 `pom.xml`），并在根 `pom.xml` 的 `<modules>` 里加一行：

```xml
<module>新服务目录名</module>
```

`frontend` 是 Vue 工程，不进入 Maven 聚合，由 IDEA 作为 Web 模块单独识别。

在根目录即可构建整个后端：

```bash
mvn clean package -DskipTests
```

---

## 一、准备工作（首次需联网）

### 1. 安装 JDK 17+ 与 Maven

```bash
java -version    # 需 17 及以上
mvn -version
```

### 2. 安装 Ollama 并拉取模型

```bash
# 官网 https://ollama.com 下载安装后执行：
ollama pull nomic-embed-text      # Embedding 模型（约 270MB）
ollama pull qwen2.5:7b            # 生成模型（约 4.7GB，8GB 内存可跑）

# 确认本地服务在 http://localhost:11434
ollama list
```

> 内存只有 8GB 时，可把生成模型换成 `qwen2.5:3b`，并在 `application.yml` 中同步修改 `rag.chat.options.model`（实际配置为 `spring.ai.ollama.chat.options.model`）。

### 3. 替换知识库文档（可选）

把你的 1~3 份 `.md` / `.txt` 文档放进 `docs/` 目录，删除或保留示例文档均可。随后按你的文档改写 `eval/eval-cases.csv` 中的问题（**评估集问题必须从真实文档中来**）。

---

## 二、启动与运行

```bash
cd backend
mvn spring-boot:run
```

启动后按顺序调用：

```bash
# 1) 文档入库（解析 → 分块 → Embedding → 向量库）
curl -X POST http://localhost:8080/api/rag/ingest

# 2) 知识库问答
curl -X POST http://localhost:8080/api/rag/ask \
  -H "Content-Type: application/json" \
  -d "{\"question\":\"X200 的工作电压是多少？\"}"

# 3) 批量评估（30 题，本地 CPU 推理较慢，请耐心等待）
curl -X POST http://localhost:8080/api/rag/eval
```

评估明细自动写入 `eval/eval-result.csv`，包含每题的召回命中与答案关键词命中，可用 Excel 打开做人工复核。

---

## 二·补充：Web 控制台页面（新增）

服务启动后，**浏览器打开 `http://localhost:8080/`** 即可看到控制台页面，不用再手敲 curl。

前端源码位于 `frontend/src/components/*.vue`，是 Vue 3 + Vite 单文件组件工程；构建后的静态资源位于 `backend/src/main/resources/static/`，随 Spring Boot 一起打包。当前**未做登录**，按「一人一机本地运行」的前提设计，后续需要时再加。

页面分三栏，功能与后端接口一一对应：

| 区域 | 功能 | 对应接口 |
|---|---|---|
| 左侧 · 智能体 | 列出当前启用的专家，点卡片切到「指定专家」模式 | `GET /api/agents` |
| 左侧 · 重载 | 改完 `agents/*.json` 后点一下热更新，无需重启 | `POST /api/agents/reload` |
| 左侧 · 快捷操作 | 文档入库、批量评估、清空向量库 | `POST /api/rag/{ingest,eval,clear}` |
| 中间 · 对话 | 主管路由 / 知识库 / 指定专家三种模式，Enter 发送 | `POST /api/agents/ask`、`/api/rag/ask`、`/api/agents/invoke/{id}` |
| 中间 · 结果展示 | 专家调用徽章、知识库出处与相似度、评估汇总与明细表 | 接口返回值直接渲染 |
| 右侧 · 面板 | 已注册工具、选中专家的完整配置、运行日志 | `GET /api/agents/tools` |

使用顺序建议：先点「文档入库」→ 在「知识库」模式问 `X200 的工作电压是多少？`（应返回 220V 和出处）→ 再切「主管路由」体验自动选专家 → 最后跑「批量评估」看汇总。

> 页面已内置 Ollama 未启动时的友好报错提示。问答、入库、评估都依赖 Ollama；而打开页面、查看智能体/工具列表、热更新配置不需要 Ollama。修改 JSON 后记得点「重载」或调用 reload 接口。

前端用 **Vue 3 + Vite + `.vue` 单文件组件**。源码入口是 `frontend/index.html` 与 `frontend/src/main.js`，页面组件在 `frontend/src/components/`。执行 `npm run build` 后，产物输出到 `backend/src/main/resources/static/`，Java 启动后从 `http://localhost:8080` 直接访问。

---

## 二·补充二：页面配置模型与 API Key（本地/云端动态切换）

页面「模型配置」标签可以新增、编辑、删除模型，**API Key 直接在页面上填**，改完立即生效，不用重启服务、不用改配置文件。

### 两种 provider

| provider | 用途 | 必填项 |
|---|---|---|
| `ollama` | 本地免费模型 | baseUrl（默认 `http://localhost:11434`）、model（如 `qwen2.5:7b`），无需 Key |
| `openai` | OpenAI 兼容端点：DeepSeek / 通义千问 / OpenAI 官方 | baseUrl、apiKey、model |

常见端点：
- DeepSeek：`baseUrl=https://api.deepseek.com`，`model=deepseek-chat`
- 通义千问 DashScope：`baseUrl=https://dashscope.aliyuncs.com/compatible-mode/v1`，`model=qwen-plus`
- OpenAI：`baseUrl=https://api.openai.com/v1`，`model=gpt-4o-mini`

### 怎么用

1. 页面切到「模型配置」→ 点「新增」→ 选类型、填地址和 Key → 保存。
2. 勾选「设为默认」则所有未指定模型的智能体都用它；也可以只让某个专家用云端：在 `agents/*.json` 里加 `"modelConfigId": "deepseek"` 后重载。
3. 主管本身用哪个模型由 `application.yml` 的 `agent.supervisor.model-config-id` 决定（留空用默认模型）。**没装 Ollama 时，建议把主管也指到云端模型**，否则主管第一步就连不上本地服务。

### 接口（页面就是调这些）

```bash
curl http://localhost:8080/api/models                    # 列表（API Key 脱敏，只显示后4位）
curl -X POST http://localhost:8080/api/models -H "Content-Type: application/json" \
  -d '{"id":"deepseek","name":"DeepSeek","provider":"openai","baseUrl":"https://api.deepseek.com","apiKey":"sk-xxx","model":"deepseek-chat","defaultModel":true,"enabled":true}'
curl -X DELETE http://localhost:8080/api/models/deepseek # 删除
curl -X POST http://localhost:8080/api/models/reload     # 手动改文件后重新加载
```

### 安全与边界

- API Key **明文保存在 `models/models.json`**，该目录已写入 `.gitignore`，不会提交到 Git。页面列表只返回脱敏值（`****后4位`）；编辑时保持脱敏值不变就不会覆盖真 Key。
- 这是本地单机工具的便利设计。**若要对外开放端口，必须先补鉴权**，否则任何人都能通过接口读到配置。
- **Embedding（文档入库/检索）仍走 Ollama 的 `nomic-embed-text`**，与聊天模型解耦。聊天切到云端后，向量化那步依旧需要本地 Ollama（或后续单独配置云端 Embedding）。
- 实现上排除了 Spring AI 的 OpenAI 自动装配（`spring.autoconfigure.exclude`），由 `ModelRouter` 按配置现场构建 `ChatModel`，避免与 Ollama 出现两个 ChatModel Bean 冲突。

---

## 二·补充：动态多智能体（新增）

原有 `/api/rag/*` 全部保留可用。新增的多智能体能力采用「主管—工人」拓扑，智能体定义放在 `agents/*.json`，**改配置不用改代码、不用重新打包**。

### 接口一览

```bash
# 1) 查看当前启用的智能体（含提示词、工具、温度）
curl http://localhost:8080/api/agents

# 2) 查看可用的 Java 工具（配置只能引用这里出现的名字）
curl http://localhost:8080/api/agents/tools

# 3) 热更新：改完 agents/*.json 后调用一次即生效，无需重启
curl -X POST http://localhost:8080/api/agents/reload

# 4) 主管路由：自动选专家 → 执行 → 汇总，返回 agentsCalled 便于核验
curl -X POST http://localhost:8080/api/agents/ask \
  -H "Content-Type: application/json" \
  -d "{\"question\":\"X200 的工作电压是多少？\"}"

# 5) 直接调用指定专家，绕过主管，调试单个智能体时用
curl -X POST http://localhost:8080/api/agents/invoke/rag_expert \
  -H "Content-Type: application/json" \
  -d "{\"question\":\"X200 的工作电压是多少？\"}"
```

### 三个内置专家

| id | 用途 | 工具 |
|---|---|---|
| `rag_expert` | 产品手册事实性问题 | `rag_search` |
| `calc_expert` | 数值计算 | `calculator` |
| `general_expert` | 文本润色与整理 | 无 |
| `policy_expert` | 售后政策类问题 | `rag_search` |

### 动态配置的边界

- **能改**：提示词、描述、用哪个模型（本地/云端）、温度、挂哪些工具、启用与否。
- **改不出来**：工具背后的 Java 能力。新增能力要在 `ToolRegistry` 注册方法，再在 JSON 的 `tools` 里引用。
- **`description` 决定路由质量**：主管只读 description 决定派谁，要写清「什么情况下用」。

配置格式、字段说明和新增示例见 `agents/README.md`。

### 三道护栏（对应第三阶段/第四阶段的工程要求）

1. **最大调用次数**：`agent.supervisor.max-iterations`（默认 3），硬限制防死循环与 token 失控。
2. **失败降级**：Worker 抛错时把错误回灌给主管，让它换专家或改写问题重试，而不是整个请求崩掉。
3. **调用可追溯**：`/api/agents/ask` 返回 `agentsCalled`，日志里记录每次专家调用，出问题能回放。

> 注意：主管路由与专家调用都依赖 Ollama 正在运行且模型已拉取。如果只验证配置与热更新，不需要 Ollama——`GET /api/agents` 和 `POST /api/agents/reload` 可以离线跑。

---

## 三、代码结构与七步流程对照

| 文件 | 对应步骤 | 作用 |
|------|----------|------|
| `service/IngestionService.java` | 第 1~4 步 | 文档解析、分块、Embedding、入库 |
| `service/RagQueryService.java` | 第 5~7 步 | 检索、拼 Prompt、生成回答、返回出处 |
| `config/RagConfig.java` | 第 5~7 步 | QuestionAnswerAdvisor + Top-K/阈值配置 |
| `service/EvaluationService.java` | 评估体系 | 30~50 题批量评估，召回与答案分开统计 |
| `model/EvalCase.java` / `EvalResult.java` | 评估体系 | 评估集与结果数据结构 |
| `controller/RagController.java` | 接口层 | `/api/rag/{health,ingest,ask,eval,clear}` |
| `docs/产品手册示例.md` | 知识库 | 示例文档 |
| `eval/eval-cases.csv` | 评估集 | 30 个示例问题（事实/多跳/边界/拒答四类） |
| `agent/model/AgentDefinition.java` | 多智能体 | 智能体配置模型，对应 `agents/*.json` |
| `agent/config/AgentRegistry.java` | 多智能体 | 配置扫描与热更新 |
| `agent/config/ToolRegistry.java` | 多智能体 | Java 工具注册（配置的能力边界） |
| `agent/service/AgentFactory.java` | 多智能体 | 按配置现场构建 ChatClient |
| `agent/service/SupervisorService.java` | 多智能体 | 主管路由 + Worker 执行 + 汇总 + 护栏 |
| `agent/controller/AgentController.java` | 多智能体 | `/api/agents/*` 接口 |
| `agents/*.json` | 多智能体 | 智能体定义（改这里就能改行为） |
| `static/index.html` / `app.css` / `app.js` | 前端页面 | Web 控制台，对接上面所有接口 |

---

## 四、关键可调参数（在 application.yml）

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `rag.chunk-size` | 800 | 分块大小（token 数），常见 500~1000 |
| `rag.chunk-overlap` | 120 | 分块重叠，常见为 chunk-size 的 10%~20% |
| `rag.top-k` | 4 | 检索返回块数，常见 3~5 |
| `rag.similarity-threshold` | 0.35 | 相似度阈值，用边界型与拒答型问题校准 |
| `spring.ai.ollama.chat.options.model` | qwen2.5:7b | 生成模型 |
| `spring.ai.ollama.embedding.options.model` | nomic-embed-text | Embedding 模型 |

> 调参纪律：改一个参数 → 跑一次 `/api/rag/eval` → 对比 `eval-result.csv`。用数字说话，不要凭感觉。

---

## 五、可选：切换到 PGVector 持久化向量库

SimpleVectorStore 为内存库，重启后需重新入库。需要持久化时：

1. 在本机用 Docker 起 PGVector：

```bash
docker run -d --name pgvector \
  -e POSTGRES_PASSWORD=postgres \
  -e POSTGRES_DB=ragdb \
  -p 5432:5432 \
  pgvector/pgvector:pg16
```

2. 打开 `pom.xml` 中被注释的 `spring-ai-starter-vector-store-pgvector` 依赖。
3. 在 `application.yml` 增加：

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/ragdb
    username: postgres
    password: postgres
  ai:
    vectorstore:
      pgvector:
        index-type: HNSW
        distance-type: COSINE
        dimensions: 768    # nomic-embed-text 的向量维度
        initialize-schema: true
```

4. 删除 `RagConfig.java` 中的 `vectorStore()` Bean（starter 会自动装配 PGVector 的 VectorStore），其余业务代码不用改——这就是 VectorStore 统一抽象的价值。

---

## 六、常见问题

**Q：启动报连接 11434 失败？**
确认 Ollama 已启动：`ollama list` 能列出模型；Windows 上 Ollama 安装完成后通常在后台运行。

**Q：检索结果为空 / 答案总是「知识库中没有相关信息」？**
先检查是否调用了 `/api/rag/ingest`；再把 `rag.similarity-threshold` 调低（如 0.25）后重跑评估。

**Q：答案里有编造？**
`RagConfig.java` 的 `USER_TEXT_ADVISE` 已加入拒答约束；用评估集中 Q23~Q26 四个拒答型问题验证，仍失败可换更强的生成模型。

**Q：为什么用 SimpleVectorStore 而不是直接上 PGVector？**
一人一机阶段先跑通闭环最重要，少装一个 Docker 就少一类环境故障。需要持久化或数据量变大时再按第五节切换。

**Q：Web 页面需要登录吗？**
当前不需要，直接访问 `http://localhost:8080/`。这是本地单机工具，登录功能留待后续接入；真要对外开放时，务必先补鉴权再暴露端口。

**Q：改了前端 JS/CSS，页面没变化？**
浏览器缓存导致，按 Ctrl+F5 强制刷新；IDEA 里改静态资源一般不用重启服务，打包进 JAR 时需要重新 `mvn package`。

**Q：本文档里的依赖版本会过时吗？**
会。框架迭代快，升级时只改 `pom.xml` 中的 `<spring-ai.version>`（当前 1.1.4 稳定线），并对照官方文档核对 artifactId 与配置键。
