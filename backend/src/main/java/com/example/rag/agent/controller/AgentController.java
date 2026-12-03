package com.example.rag.agent.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.rag.agent.config.AgentRegistry;
import com.example.rag.agent.config.ToolRegistry;
import com.example.rag.agent.model.AgentDefinition;
import com.example.rag.agent.service.AgentFactory;
import com.example.rag.agent.service.SupervisorService;

/**
 * 动态多智能体的 HTTP 接口。
 *
 * <p>原有 /api/rag/* 完全不动，这套接口是增量添加的。</p>
 */
@RestController
@RequestMapping("/api/agents")
public class AgentController {

    private static final Logger log = LoggerFactory.getLogger(AgentController.class);

    private final AgentRegistry registry;
    private final ToolRegistry toolRegistry;
    private final AgentFactory factory;
    private final SupervisorService supervisor;
    private final com.example.rag.modelcenter.service.ModelRouter modelRouter;

    public AgentController(AgentRegistry registry,
                           ToolRegistry toolRegistry,
                           AgentFactory factory,
                           SupervisorService supervisor,
                           com.example.rag.modelcenter.service.ModelRouter modelRouter) {
        this.registry = registry;
        this.toolRegistry = toolRegistry;
        this.factory = factory;
        this.supervisor = supervisor;
        this.modelRouter = modelRouter;
    }

    /** 列出当前启用的所有智能体（可看到提示词、工具、模型，便于核验配置是否生效） */
    @GetMapping
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (AgentDefinition def : registry.all()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", def.getId());
            item.put("name", def.getName());
            item.put("description", def.getDescription());
            item.put("systemPrompt", def.getSystemPrompt());
            item.put("tools", def.getTools());
            item.put("modelConfigId", def.getModelConfigId());
            item.put("effectiveModel", modelRouter.describe(def.getModelConfigId()));
            item.put("model", def.getModel());
            item.put("temperature", def.getTemperature());
            result.add(item);
        }
        return result;
    }

    /** 列出已注册的 Java 工具（配置只能引用这里出现的名字） */
    @GetMapping("/tools")
    public Map<String, Object> tools() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (String name : toolRegistry.names()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", name);
            item.put("description", toolRegistry.description(name));
            items.add(item);
        }
        return Map.of("tools", items);
    }

    /** 热更新：重新扫描 agents/ 目录，改完 JSON 调一下就生效 */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        AgentRegistry.ReloadReport report = registry.reload();
        log.info("智能体配置热更新：加载 {} 个，跳过 {} 个", report.getLoaded(), report.getSkipped());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("loaded", report.getLoaded());
        result.put("skipped", report.getSkipped());
        result.put("errors", report.getErrors());
        result.put("agents", registry.all().stream().map(AgentDefinition::getId).toList());
        return result;
    }

    /** 主管路由：自动选专家 → 执行 → 汇总 */
    @PostMapping("/ask")
    public Map<String, Object> ask(@RequestBody Map<String, String> body) {
        String question = body.get("question");
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        SupervisorService.SupervisorResult result = supervisor.run(question);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("question", question);
        response.put("answer", result.getAnswer());
        response.put("agentsCalled", result.getAgentsCalled());
        return response;
    }

    /** 直接调用指定 Agent（绕过主管，调试单个智能体时用） */
    @PostMapping("/invoke/{id}")
    public Map<String, Object> invoke(@PathVariable String id,
                                      @RequestBody Map<String, String> body) {
        AgentDefinition def = registry.get(id);
        if (def == null) {
            throw new IllegalArgumentException("智能体不存在或未启用：" + id
                    + "；当前可用：" + registry.all().stream().map(AgentDefinition::getId).toList());
        }
        String question = body.get("question");
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        String answer = factory.execute(def, question);
        return Map.of("agent", id, "question", question, "answer", answer);
    }
}
