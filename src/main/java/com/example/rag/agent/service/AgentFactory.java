package com.example.rag.agent.service;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import com.example.rag.agent.config.ToolRegistry;
import com.example.rag.agent.model.AgentDefinition;

/**
 * 智能体工厂：把 AgentDefinition 现场装配成可调用的 ChatClient。
 *
 * <p>这是动态配置的关键——每个 Agent 的提示词、温度、模型、工具都来自配置，
 * 而不是写死的 Bean。改 JSON 后调用 reload()，下次执行就用新配置。</p>
 */
@Component
public class AgentFactory {

    private final ChatModel chatModel;
    private final ToolRegistry toolRegistry;

    public AgentFactory(ChatModel chatModel, ToolRegistry toolRegistry) {
        this.chatModel = chatModel;
        this.toolRegistry = toolRegistry;
    }

    /** 按定义构建一个全新的 ChatClient */
    public ChatClient build(AgentDefinition definition) {
        ChatClient.Builder builder = ChatClient.builder(chatModel)
                .defaultSystem(definition.getSystemPrompt());

        // 覆盖模型 / 温度：只覆盖配置里显式写了的字段，其余沿用 application.yml 默认值
        if (definition.getModel() != null || definition.getTemperature() != null) {
            OllamaChatOptions.Builder options = OllamaChatOptions.builder();
            if (definition.getModel() != null && !definition.getModel().isBlank()) {
                options.model(definition.getModel());
            }
            if (definition.getTemperature() != null) {
                options.temperature(definition.getTemperature());
            }
            builder.defaultOptions(options.build());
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
