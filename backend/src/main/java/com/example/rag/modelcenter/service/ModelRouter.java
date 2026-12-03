package com.example.rag.modelcenter.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.example.rag.modelcenter.model.ModelConfig;

import io.micrometer.observation.ObservationRegistry;

/**
 * 模型路由器：按 ModelConfig 现场构建 ChatModel，支持 ollama / openai 兼容两种 provider。
 *
 * <p>关键点：不依赖 Spring 自动装配的 ChatModel Bean（引入 openai starter 后会有两个
 * ChatModel 导致注入冲突）。这里自己 new，配置变了就清缓存重建，实现页面动态切换。</p>
 */
@Component
public class ModelRouter {

    private static final Logger log = LoggerFactory.getLogger(ModelRouter.class);

    private final ModelRegistry registry;
    private final ToolCallingManager toolCallingManager;
    private final ObservationRegistry observationRegistry;
    private final String defaultOllamaBaseUrl;
    private final String defaultOllamaModel;

    /** 缓存 key = 配置全部关键字段拼成的指纹，配置变更自动失效 */
    private final ConcurrentHashMap<String, ChatModel> cache = new ConcurrentHashMap<>();

    public ModelRouter(ModelRegistry registry,
                       @Lazy ToolCallingManager toolCallingManager,
                       ObjectProvider<ObservationRegistry> observationRegistryProvider,
                       @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String defaultOllamaBaseUrl,
                       @Value("${spring.ai.ollama.chat.options.model:qwen2.5:7b}") String defaultOllamaModel) {
        this.registry = registry;
        this.toolCallingManager = toolCallingManager;
        this.observationRegistry = observationRegistryProvider.getIfAvailable(() -> ObservationRegistry.NOOP);
        this.defaultOllamaBaseUrl = defaultOllamaBaseUrl;
        this.defaultOllamaModel = defaultOllamaModel;
        // 配置变更时清空模型缓存，下次调用按新配置重建
        registry.onChange(cache::clear);
    }

    /** 按 modelConfigId 取模型；id 为空或找不到时用默认配置 */
    public ChatModel resolve(String modelConfigId) {
        ModelConfig config = (modelConfigId == null || modelConfigId.isBlank())
                ? registry.getDefault()
                : registry.get(modelConfigId);
        if (config == null) {
            config = registry.getDefault();
        }
        if (config == null) {
            throw new IllegalStateException("没有可用的模型配置，请在页面「模型配置」中添加");
        }
        if (!config.isEnabled()) {
            throw new IllegalStateException("模型配置 [" + config.getId() + "] 已停用");
        }
        String fingerprint = fingerprint(config);
        final ModelConfig resolved = config;
        return cache.computeIfAbsent(fingerprint, key -> build(resolved));
    }

    /** 返回某个配置当前生效的模型名，供页面展示 */
    public String describe(String modelConfigId) {
        ModelConfig config = (modelConfigId == null || modelConfigId.isBlank())
                ? registry.getDefault()
                : registry.get(modelConfigId);
        if (config == null) {
            return "未配置";
        }
        return config.getProvider() + " / " + (config.getModel() == null ? "默认" : config.getModel());
    }

    private ChatModel build(ModelConfig config) {
        String provider = config.getProvider() == null ? "ollama" : config.getProvider().toLowerCase();
        log.info("构建模型：{}（provider={}, model={}）", config.getId(), provider, config.getModel());
        if ("openai".equals(provider)) {
            return buildOpenAi(config);
        }
        return buildOllama(config);
    }

    private ChatModel buildOllama(ModelConfig config) {
        String baseUrl = config.getBaseUrl() == null || config.getBaseUrl().isBlank()
                ? defaultOllamaBaseUrl : config.getBaseUrl();
        String model = config.getModel() == null || config.getModel().isBlank()
                ? defaultOllamaModel : config.getModel();

        OllamaApi api = OllamaApi.builder().baseUrl(baseUrl).build();
        OllamaChatOptions.Builder options = OllamaChatOptions.builder().model(model);
        if (config.getTemperature() != null) {
            options.temperature(config.getTemperature());
        }
        return OllamaChatModel.builder()
                .ollamaApi(api)
                .defaultOptions(options.build())
                .toolCallingManager(toolCallingManager)
                .observationRegistry(observationRegistry)
                .build();
    }

    private ChatModel buildOpenAi(ModelConfig config) {
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl(config.getBaseUrl())
                .apiKey(config.getApiKey())
                .build();
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder().model(config.getModel());
        if (config.getTemperature() != null) {
            options.temperature(config.getTemperature());
        }
        return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(options.build())
                .toolCallingManager(toolCallingManager)
                .observationRegistry(observationRegistry)
                .build();
    }

    /** 配置指纹：任一影响调用的字段变了都重建模型 */
    private String fingerprint(ModelConfig c) {
        return String.valueOf(c.getProvider()) + "|"
                + String.valueOf(c.getBaseUrl()) + "|"
                + String.valueOf(c.getApiKey()) + "|"
                + String.valueOf(c.getModel()) + "|"
                + String.valueOf(c.getTemperature());
    }
}
