package com.example.rag.agent.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.rag.agent.config.AgentRegistry;
import com.example.rag.agent.model.AgentDefinition;
import com.example.rag.modelcenter.service.ModelRouter;

/**
 * 主管 Agent：把「调用某个 Worker」包装成工具，让模型自己决定路由。
 *
 * <p>这是标准的主管—工人拓扑：只有一个决策点（主管），Worker 都是普通函数式工具。
 * 新增一个 Agent 只需加 JSON 配置并 reload()，主管下一次调用就自动多一个可选项。</p>
 */
@Service
public class SupervisorService {

    private static final Logger log = LoggerFactory.getLogger(SupervisorService.class);

    private static final String SUPERVISOR_SYSTEM = """
            你是任务调度主管。你的职责是把用户问题交给合适的专家处理，然后汇总结果。
            规则：
            1. 每次任务最多调用 3 个专家工具，避免重复调用同一个专家。
            2. 专家返回的内容就是事实依据，不要凭自己的知识补充或改写事实。
            3. 如果问题超出了所有专家的能力范围，直接说明无法回答，不要编造。
            4. 汇总时先给出结论，再简要说明依据了哪些专家的结果。
            """;

    private final ModelRouter modelRouter;
    private final AgentRegistry registry;
    private final AgentFactory factory;
    private final int maxIterations;
    private final String supervisorModelConfigId;

    public SupervisorService(ModelRouter modelRouter,
                             AgentRegistry registry,
                             AgentFactory factory,
                             @Value("${agent.supervisor.max-iterations:3}") int maxIterations,
                             @Value("${agent.supervisor.model-config-id:}") String supervisorModelConfigId) {
        this.modelRouter = modelRouter;
        this.registry = registry;
        this.factory = factory;
        this.maxIterations = maxIterations;
        this.supervisorModelConfigId = supervisorModelConfigId;
    }

    /**
     * 主管执行入口。
     *
     * @param question 用户问题
     * @return 汇总后的答案
     */
    public SupervisorResult run(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("问题不能为空");
        }

        List<AgentDefinition> agents = new ArrayList<>(registry.all());
        if (agents.isEmpty()) {
            return new SupervisorResult("当前没有启用的智能体，请检查 agents/ 目录配置。", List.of());
        }

        List<String> calls = new ArrayList<>();
        List<ToolCallback> agentTools = new ArrayList<>();
        for (AgentDefinition definition : agents) {
            AgentDefinition captured = definition;
            FunctionToolCallback<Map<String, Object>, String> tool = FunctionToolCallback
                    .builder(captured.getId(), (Map<String, Object> input) -> {
                        String subQuestion = input == null ? null : String.valueOf(input.get("question"));
                        if (subQuestion == null || subQuestion.isBlank()) {
                            return "缺少 question 参数";
                        }
                        // 硬护栏：超过上限后拒绝再调，强制主管收敛出答案，防死循环
                        if (calls.size() >= maxIterations) {
                            log.warn("已达到工具调用上限 {}，拒绝再次调用 [{}]", maxIterations, captured.getId());
                            return "已达到本次任务的工具调用上限（" + maxIterations
                                    + "），请直接基于已有结果给出最终答案。";
                        }
                        log.info("主管调用专家 [{}]，问题：{}", captured.getId(), subQuestion);
                        calls.add(captured.getName() + "（" + captured.getId() + "）");
                        try {
                            return factory.execute(captured, subQuestion);
                        } catch (Exception e) {
                            // 失败降级：把错误回灌给主管，让它换一个专家或改写问题重试
                            log.warn("专家 [{}] 执行失败：{}", captured.getId(), e.getMessage());
                            return "专家执行失败：" + e.getMessage() + "。请换个专家或改写问题重试。";
                        }
                    })
                    .description(captured.getDescription())
                    .inputType(Map.class)
                    .build();
            agentTools.add(tool);
        }

        // 主管模型同样由页面配置决定；为空则用默认模型
        ChatModel supervisorModel = modelRouter.resolve(supervisorModelConfigId);
        ChatClient supervisor = ChatClient.builder(supervisorModel)
                .defaultSystem(SUPERVISOR_SYSTEM)
                .defaultToolCallbacks(agentTools)
                .build();

        String answer = supervisor.prompt()
                .user(question)
                .call()
                .content();

        log.info("主管执行完成，共调用 {} 个专家（上限 {}）", calls.size(), maxIterations);
        return new SupervisorResult(answer, calls);
    }

    /** 主管执行结果：答案 + 实际调用了哪些专家，便于人工核验 */
    public static class SupervisorResult {
        private final String answer;
        private final List<String> agentsCalled;

        public SupervisorResult(String answer, List<String> agentsCalled) {
            this.answer = answer;
            this.agentsCalled = agentsCalled;
        }

        public String getAnswer() {
            return answer;
        }

        public List<String> getAgentsCalled() {
            return agentsCalled;
        }
    }
}
