package com.example.rag.agent.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.stereotype.Component;

import com.example.rag.agent.model.ToolUseException;
import com.example.rag.service.RagQueryService;

/**
 * 工具注册表：把 Java 能力包装成 ToolCallback，供配置按名称引用。
 *
 * <p>关键边界：配置只能「选择并描述」已注册的工具，不能凭空造出新能力。
 * 要新增能力，就在这里注册一个新工具，然后 Agent JSON 里引用它的名字。</p>
 */
@Component
public class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    private final Map<String, ToolCallback> callbacks = new LinkedHashMap<>();
    private final Map<String, String> descriptions = new LinkedHashMap<>();

    public ToolRegistry(RagQueryService ragQueryService) {
        registerTextTool(
                "rag_search",
                "检索产品知识库。当问题涉及产品规格、参数、安装、保修、售后、配网等操作或事实时使用。输入 question 为要检索的问题，返回相关文档片段。",
                input -> {
                    String question = stringOf(input, "question");
                    if (question == null || question.isBlank()) {
                        throw new ToolUseException("rag_search 需要提供 question 参数");
                    }
                    List<Document> hits = ragQueryService.retrieve(question);
                    if (hits.isEmpty()) {
                        return "知识库中没有相关信息";
                    }
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < hits.size(); i++) {
                        Document doc = hits.get(i);
                        Object source = doc.getMetadata().get("source");
                        sb.append("参考资料 ").append(i + 1)
                                .append("（来源：").append(source == null ? "unknown" : source).append("）：\n")
                                .append(doc.getText()).append("\n\n");
                    }
                    return sb.toString().trim();
                });

        registerTextTool(
                "calculator",
                "计算简单数学表达式（加减乘除与括号）。当问题涉及数值计算时使用。输入 expression 为表达式字符串。",
                input -> {
                    String expression = stringOf(input, "expression");
                    if (expression == null || expression.isBlank()) {
                        throw new ToolUseException("calculator 需要提供 expression 参数");
                    }
                    return evaluate(expression);
                });
    }

    /** 注册一个「输入 Map、输出文本」的工具 */
    public void registerTextTool(String name, String description,
                                 java.util.function.Function<Map<String, Object>, String> handler) {
        FunctionToolCallback<Map<String, Object>, String> callback = FunctionToolCallback
                .builder(name, handler)
                .description(description)
                .inputType(Map.class)
                .build();
        callbacks.put(name, callback);
        descriptions.put(name, description);
        log.info("已注册工具：{}", name);
    }

    /** 按配置中的工具名列表取出对应回调；未知名字直接忽略并记录警告 */
    public List<ToolCallback> resolve(Collection<String> names) {
        List<ToolCallback> resolved = new ArrayList<>();
        if (names == null) {
            return resolved;
        }
        for (String name : names) {
            ToolCallback callback = callbacks.get(name);
            if (callback == null) {
                log.warn("配置引用了未注册的工具「{}」，已忽略", name);
            } else {
                resolved.add(callback);
            }
        }
        return resolved;
    }

    public Collection<String> names() {
        return Collections.unmodifiableCollection(callbacks.keySet());
    }

    public String description(String name) {
        return descriptions.get(name);
    }

    private static String stringOf(Map<String, Object> input, String key) {
        if (input == null) {
            return null;
        }
        Object value = input.get(key);
        return value == null ? null : value.toString();
    }

    /** 只支持四则运算与括号的安全求值，不用脚本引擎，避免执行任意代码 */
    private static String evaluate(String expression) {
        try {
            return String.valueOf(new ExpressionEvaluator(expression).evaluate());
        } catch (Exception e) {
            throw new ToolUseException("表达式计算失败：" + e.getMessage());
        }
    }

    /** 极简四则运算求值器（递归下降），仅处理数字与 + - * / ( ) */
    private static class ExpressionEvaluator {
        private final String source;
        private int pos = 0;

        ExpressionEvaluator(String source) {
            this.source = source.replaceAll("\\s+", "");
        }

        double evaluate() {
            double value = term();
            while (pos < source.length()) {
                char op = source.charAt(pos);
                if (op != '+' && op != '-') {
                    break;
                }
                pos++;
                double right = term();
                value = op == '+' ? value + right : value - right;
            }
            return value;
        }

        private double term() {
            double value = factor();
            while (pos < source.length()) {
                char op = source.charAt(pos);
                if (op != '*' && op != '/') {
                    break;
                }
                pos++;
                double right = factor();
                if (op == '/' && right == 0) {
                    throw new IllegalArgumentException("除数不能为 0");
                }
                value = op == '*' ? value * right : value / right;
            }
            return value;
        }

        private double factor() {
            if (pos >= source.length()) {
                throw new IllegalArgumentException("表达式不完整");
            }
            char c = source.charAt(pos);
            if (c == '(') {
                pos++;
                double value = evaluate();
                if (pos >= source.length() || source.charAt(pos) != ')') {
                    throw new IllegalArgumentException("括号不匹配");
                }
                pos++;
                return value;
            }
            if (c == '-') {
                pos++;
                return -factor();
            }
            if (c == '+') {
                pos++;
                return factor();
            }
            int start = pos;
            while (pos < source.length() && (Character.isDigit(source.charAt(pos)) || source.charAt(pos) == '.')) {
                pos++;
            }
            if (start == pos) {
                throw new IllegalArgumentException("非法字符：" + c);
            }
            return Double.parseDouble(source.substring(start, pos));
        }
    }
}
