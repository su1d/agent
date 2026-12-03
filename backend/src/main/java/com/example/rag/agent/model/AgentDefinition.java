package com.example.rag.agent.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 智能体定义：一个 Agent 的全部行为由这份配置决定，改配置即改行为，无需改代码。
 *
 * <p>对应 agents/*.json 文件。字段说明见 agents/README.md。</p>
 */
public class AgentDefinition {

    /** 唯一标识，同时作为主管可调用的工具名（建议小写下划线） */
    private String id;

    /** 展示名称 */
    private String name;

    /**
     * 能力描述 —— 主管靠这段话决定要不要调用本 Agent。
     * 必须写清「什么情况下用」，而不是只写「我是谁」。
     */
    private String description;

    /** 系统提示词，决定这个 Agent 的行为边界 */
    private String systemPrompt;

    /** 允许使用的工具名列表，引用 ToolRegistry 中注册的工具 */
    private List<String> tools = new ArrayList<>();

    /**
     * 引用 ModelConfig 的 id，决定本专家调用哪个模型（本地/云端由页面配置）。
     * 为空则使用默认模型配置。
     */
    private String modelConfigId;

    /** 兼容旧字段：覆盖模型名，仅在不使用 modelConfigId 时生效 */
    private String model;

    /** 覆盖温度，为空则用默认温度 */
    private Double temperature;

    /** 是否启用：false 的 Agent 不会被注册，方便临时下线 */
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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    public List<String> getTools() {
        return tools;
    }

    public void setTools(List<String> tools) {
        this.tools = tools == null ? new ArrayList<>() : tools;
    }

    public String getModelConfigId() {
        return modelConfigId;
    }

    public void setModelConfigId(String modelConfigId) {
        this.modelConfigId = modelConfigId;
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

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
