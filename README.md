# 第二阶段：一人一机跑通 Java AI RAG

这是《Java 工程师 AI 学习路线》第二阶段的可运行代码骨架，对应规划文档中的 RAG 七步流程：

> 文档解析 → 分块 → Embedding → 存入向量库 → 检索 → 拼入 Prompt → 生成回答

默认方案：**Spring AI 1.1.x + Ollama 本地模型 + SimpleVectorStore 内存向量库**，零 Docker、零 API 费用、首次下载模型后可断网运行。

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
cd java-ai-rag-project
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

**Q：本文档里的依赖版本会过时吗？**
会。框架迭代快，升级时只改 `pom.xml` 中的 `<spring-ai.version>`（当前 1.1.4 稳定线），并对照官方文档核对 artifactId 与配置键。
