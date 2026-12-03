# 智能体配置目录

这个目录里的每个 `.json` 文件就是一个智能体。**加文件 = 加智能体，改文件 = 改行为，删文件 = 下线**，不需要改 Java 代码。

改完后调用一次热更新即可生效：

```bash
curl -X POST http://localhost:8080/api/agents/reload
```

## 字段说明

| 字段 | 必填 | 说明 |
|---|---|---|
| `id` | 是 | 唯一标识，同时是主管调用它时的工具名，建议小写下划线 |
| `name` | 否 | 展示名称 |
| `description` | 是 | **最关键**：主管靠这段话决定要不要调用它。要写清「什么情况下用」 |
| `systemPrompt` | 是 | 系统提示词，决定行为边界 |
| `tools` | 否 | 工具名列表，只能引用 `/api/agents/tools` 里出现的名字 |
| `modelConfigId` | 否 | **指定本专家用哪个模型配置**（对应页面「模型配置」里的 ID，如 `local` / `deepseek`）。不写则用默认模型。这是本地/云端动态切换的关键字段 |
| `model` | 否 | 兼容旧字段，覆盖模型名；建议改用 `modelConfigId` |
| `temperature` | 否 | 覆盖默认温度，0~1 |
| `enabled` | 否 | 设为 false 可临时下线，不用删文件 |

## 三条边界

1. **配置能改的**：提示词、描述、用哪个模型（本地/云端）、温度、挂哪些工具、启用与否。模型本身在页面「模型配置」标签里配（含 API Key）。
2. **配置改不出来的**：工具背后的 Java 能力。想要新工具，得在 `ToolRegistry` 里注册一个方法，然后在 JSON 的 `tools` 里引用它的名字。
3. **`description` 写不好，路由就不准**。主管不读你的提示词，只读 description 来决定派谁。写成「我是XX专家」不如写成「当问题涉及XX时，使用本专家」。

## 示例：临时下线一个智能体

把 `enabled` 改成 `false`，reload 一下：

```bash
curl -X POST http://localhost:8080/api/agents/reload
curl http://localhost:8080/api/agents
```

## 示例：新增一个「售后政策专家」

新建 `04-policy-expert.json`：

```json
{
  "id": "policy_expert",
  "name": "售后政策专家",
  "description": "回答保修期、保修范围、售后服务流程、退换货政策类问题。涉及保修与售后政策时使用本专家。",
  "systemPrompt": "你是售后政策专家，只依据 rag_search 检索到的资料回答，不编造。",
  "tools": ["rag_search"],
  "temperature": 0.1,
  "enabled": true
}
```

然后 reload，主管下一次调用就自动多一个可选项。
