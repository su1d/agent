package com.example.rag.agent.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.rag.agent.model.AgentDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 智能体注册表：扫描 agents/ 目录下的 JSON 定义，支持运行时热更新。
 *
 * <p>这是「动态配置智能体」的核心：加一个 JSON 文件、删一个文件、改一段提示词，
 * 调用 reload() 即可生效，不需要改 Java 代码、不需要重新打包。</p>
 */
@Component
public class AgentRegistry {

    private static final Logger log = LoggerFactory.getLogger(AgentRegistry.class);

    private final ObjectMapper objectMapper;
    private final String definitionsPath;

    /** volatile 保证热更新后其他线程立即可见 */
    private volatile Map<String, AgentDefinition> definitions = Collections.emptyMap();

    public AgentRegistry(ObjectMapper objectMapper,
                         @Value("${agent.definitions-path:agents}") String definitionsPath) {
        this.objectMapper = objectMapper;
        this.definitionsPath = definitionsPath;
    }

    /** 应用启动完成后自动加载一次 */
    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        reload();
    }

    /**
     * 重新扫描目录并替换注册表。单个文件解析失败不影响其他 Agent，
     * 只记录警告并跳过——避免一个坏配置拖垮整个应用。
     */
    public synchronized ReloadReport reload() {
        Path dir = Paths.get(definitionsPath);
        if (!Files.isDirectory(dir)) {
            log.warn("智能体配置目录不存在：{}", dir.toAbsolutePath());
            definitions = Collections.emptyMap();
            return new ReloadReport(0, 0, List.of("目录不存在：" + dir.toAbsolutePath()));
        }

        Map<String, AgentDefinition> loaded = new LinkedHashMap<>();
        java.util.List<String> errors = new java.util.ArrayList<>();

        try (Stream<Path> paths = Files.walk(dir)) {
            List<Path> files = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted()
                    .toList();

            for (Path file : files) {
                try {
                    String json = Files.readString(file, StandardCharsets.UTF_8);
                    AgentDefinition def = objectMapper.readValue(json, AgentDefinition.class);
                    if (def.getId() == null || def.getId().isBlank()) {
                        throw new IllegalArgumentException("缺少 id 字段");
                    }
                    if (def.getDescription() == null || def.getDescription().isBlank()) {
                        throw new IllegalArgumentException("缺少 description 字段（主管靠它路由）");
                    }
                    if (def.getSystemPrompt() == null || def.getSystemPrompt().isBlank()) {
                        throw new IllegalArgumentException("缺少 systemPrompt 字段");
                    }
                    if (loaded.containsKey(def.getId())) {
                        throw new IllegalArgumentException("重复的 id：" + def.getId());
                    }
                    if (def.isEnabled()) {
                        loaded.put(def.getId(), def);
                    }
                    log.info("已加载智能体定义：{}（{}）", def.getId(), file.getFileName());
                } catch (Exception e) {
                    String message = file.getFileName() + ": " + e.getMessage();
                    errors.add(message);
                    log.warn("跳过无效的智能体配置 {}", message);
                }
            }
        } catch (IOException e) {
            errors.add("扫描目录失败：" + e.getMessage());
        }

        definitions = Collections.unmodifiableMap(loaded);
        log.info("智能体注册表更新完成，启用 {} 个，跳过 {} 个", loaded.size(), errors.size());
        return new ReloadReport(loaded.size(), errors.size(), errors);
    }

    public Collection<AgentDefinition> all() {
        return definitions.values();
    }

    public AgentDefinition get(String id) {
        return definitions.get(id);
    }

    public int size() {
        return definitions.size();
    }

    /** 热更新结果 */
    public static class ReloadReport {
        private final int loaded;
        private final int skipped;
        private final List<String> errors;

        public ReloadReport(int loaded, int skipped, List<String> errors) {
            this.loaded = loaded;
            this.skipped = skipped;
            this.errors = errors;
        }

        public int getLoaded() {
            return loaded;
        }

        public int getSkipped() {
            return skipped;
        }

        public List<String> getErrors() {
            return errors;
        }
    }
}
