package com.example.rag.modelcenter.model;

/**
 * 模型配置：一个可动态切换的模型端点，由页面配置并持久化到 models.json。
 *
 * <p>provider 两种取值：
 * <ul>
 *   <li>{@code ollama} —— 本地 Ollama，baseUrl 默认 http://localhost:11434，无需 apiKey</li>
 *   <li>{@code openai} —— OpenAI 兼容端点，可填 DeepSeek / 通义千问 / OpenAI 官方等，
 *       需要 baseUrl + apiKey + model</li>
 * </ul>
 * </p>
 */
public class ModelConfig {

    /** 唯一标识，Agent 通过 modelConfigId 引用 */
    private String id;

    /** 展示名称 */
    private String name;

    /** 类型：ollama 或 openai */
    private String provider = "ollama";

    /** 服务地址；为空时按 provider 用默认地址 */
    private String baseUrl;

    /** API Key（openai 类型必填）；页面脱敏展示，文件里明文保存 */
    private String apiKey;

    /** 模型名，如 qwen2.5:7b / deepseek-chat / qwen-plus */
    private String model;

    /** 温度，为空用模型默认 */
    private Double temperature;

    /** 是否为默认模型（Agent 未指定 modelConfigId 时使用） */
    private boolean defaultModel = false;

    /** 是否启用 */
    private boolean enabled = true;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public boolean isDefaultModel() {
        return defaultModel;
    }

    public void setDefaultModel(boolean defaultModel) {
        this.defaultModel = defaultModel;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 页面展示用：API Key 脱敏，只留后 4 位 */
    public String getMaskedApiKey() {
        if (apiKey == null || apiKey.isBlank()) {
            return "";
        }
        if (apiKey.length() <= 4) {
            return "****";
        }
        return "****" + apiKey.substring(apiKey.length() - 4);
    }
}
