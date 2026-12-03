package com.example.rag.agent.service;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import com.example.rag.agent.config.ToolRegistry;
import com.example.rag.agent.model.AgentDefinition;
import com.example.rag.modelcenter.model.ModelConfig;
import com.example.rag.modelcenter.service.ModelRegistry;
import com.example.rag.modelcenter.service.ModelRouter;

/**
 * 智能体工厂：把 AgentDefinition 现场装配成可调用的 ChatClient。
 *
 * <p>模型来自 ModelRouter（页面可配、支持本地/云端切换），提示词与工具来自 Agent 配置。
 * 改 JSON 或改模型配置后调用 reload，下次执行即生效。</p>
 */
@Component
public class AgentFactory {

    private final ModelRouter modelRouter;
    private final ModelRegistry modelRegistry;
    private final ToolRegistry toolRegistry;

    public AgentFactory(ModelRouter modelRouter,
                        ModelRegistry modelRegistry,
                        ToolRegistry toolRegistry) {
        this.modelRouter = modelRouter;
        this.modelRegistry = modelRegistry;
        this.toolRegistry = toolRegistry;
    }

    /** 按定义构建一个全新的 ChatClient */
    public ChatClient build(AgentDefinition definition) {
        // 模型由 modelConfigId 决定（本地/云端动态切换）
        ChatModel model = modelRouter.resolve(definition.getModelConfigId());
        ChatClient.Builder builder = ChatClient.builder(model)
                .defaultSystem(definition.getSystemPrompt());

        // Agent 级温度覆盖：按 provider 用对应的 options 类型
        Double temperature = definition.getTemperature();
        if (temperature != null) {
            ModelConfig cfg = definition.getModelConfigId() == null || definition.getModelConfigId().isBlank()
                    ? modelRegistry.getDefault() : modelRegistry.get(definition.getModelConfigId());
            boolean isOpenAi = cfg != null && "openai".equalsIgnoreCase(cfg.getProvider());
            if (isOpenAi) {
                builder.defaultOptions(org.springframework.ai.openai.OpenAiChatOptions.builder()
                        .temperature(temperature).build());
            } else {
                builder.defaultOptions(org.springframework.ai.ollama.api.OllamaChatOptions.builder()
                        .temperature(temperature).build());
            }
        }

        List<ToolCallback> tools = toolRegistry.resolve(definition.getTools());
        if (!tools.isEmpty()) {
            builder.defaultToolCallbacks(tools);
        }

        return builder.build();
    }

    /** 执行一次 Agent 调用 */
    public String execute(AgentDefinition definition, String question) {
        return build(definition).prompt().user(question).call().content();
    }
}
