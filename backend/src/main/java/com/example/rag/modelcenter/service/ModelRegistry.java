package com.example.rag.modelcenter.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.rag.modelcenter.model.ModelConfig;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 模型配置注册表：页面可增删改查，持久化到单个 models.json 文件。
 *
 * <p>配置变更会通知 ModelRouter 清空缓存，下一次调用按新配置现场构建模型，
 * 无需重启。API Key 明文保存在本地文件，适合一人一机场景；已在 .gitignore 排除。</p>
 */
@Component
public class ModelRegistry {

    private static final Logger log = LoggerFactory.getLogger(ModelRegistry.class);

    private final ObjectMapper objectMapper;
    private final Path configFile;
    private final List<Runnable> changeListeners = new ArrayList<>();

    /** volatile 保证热更新后其他线程立即可见；深拷贝进出，防止外部改动内部状态 */
    private volatile Map<String, ModelConfig> configs = Collections.emptyMap();

    public ModelRegistry(ObjectMapper objectMapper,
                         @Value("${model.config-path:models/models.json}") String configPath) {
        this.objectMapper = objectMapper;
        this.configFile = Paths.get(configPath);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        load();
    }

    /** 注册配置变更监听器（ModelRouter 用它清缓存） */
    public void onChange(Runnable listener) {
        changeListeners.add(listener);
    }

    /** 从文件加载；文件不存在时创建一个本地 Ollama 默认配置 */
    public synchronized void load() {
        try {
            if (!Files.isRegularFile(configFile)) {
                log.warn("模型配置文件不存在，创建默认配置：{}", configFile.toAbsolutePath());
                List<ModelConfig> defaults = new ArrayList<>();
                ModelConfig local = new ModelConfig();
                local.setId("local");
                local.setName("本地 Ollama");
                local.setProvider("ollama");
                local.setBaseUrl("http://localhost:11434");
                local.setModel("qwen2.5:7b");
                local.setDefaultModel(true);
                defaults.add(local);
                saveLocked(defaults);
                Map<String, ModelConfig> loaded = new LinkedHashMap<>();
                loaded.put(local.getId(), local);
                configs = Collections.unmodifiableMap(loaded);
                notifyChange();
                log.info("已创建默认模型配置：local（本地 Ollama）");
                return;
            }
            String json = Files.readString(configFile, StandardCharsets.UTF_8);
            List<ModelConfig> list = objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, ModelConfig.class));
            Map<String, ModelConfig> loaded = new LinkedHashMap<>();
            for (ModelConfig c : list) {
                if (c.getId() == null || c.getId().isBlank()) {
                    log.warn("跳过无 id 的模型配置");
                    continue;
                }
                loaded.put(c.getId(), c);
            }
            configs = Collections.unmodifiableMap(loaded);
            notifyChange();
            log.info("模型配置加载完成，共 {} 个", loaded.size());
        } catch (IOException e) {
            log.error("加载模型配置失败：{}", e.getMessage());
            configs = Collections.emptyMap();
        }
    }

    public List<ModelConfig> all() {
        List<ModelConfig> result = new ArrayList<>();
        for (ModelConfig c : configs.values()) {
            result.add(copy(c));
        }
        return result;
    }

    /** 页面展示用（API Key 脱敏） */
    public List<Map<String, Object>> allForPage() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ModelConfig c : configs.values()) {
            result.add(toPageMap(c));
        }
        return result;
    }

    public ModelConfig get(String id) {
        ModelConfig c = configs.get(id);
        return c == null ? null : copy(c);
    }

    /** 取默认模型；没有标记默认时取第一个启用的 */
    public ModelConfig getDefault() {
        for (ModelConfig c : configs.values()) {
            if (c.isEnabled() && c.isDefaultModel()) {
                return copy(c);
            }
        }
        for (ModelConfig c : configs.values()) {
            if (c.isEnabled()) {
                return copy(c);
            }
        }
        return null;
    }

    /** 新增或更新一个模型配置（按 id 覆盖），返回是否新建 */
    public synchronized boolean upsert(ModelConfig incoming) {
        if (incoming == null || incoming.getId() == null || incoming.getId().isBlank()) {
            throw new IllegalArgumentException("模型 id 不能为空");
        }
        String provider = incoming.getProvider() == null ? "ollama" : incoming.getProvider().toLowerCase();
        if (!"ollama".equals(provider) && !"openai".equals(provider)) {
            throw new IllegalArgumentException("provider 只能是 ollama 或 openai，收到：" + provider);
        }
        if ("openai".equals(provider)
                && (incoming.getBaseUrl() == null || incoming.getBaseUrl().isBlank()
                    || incoming.getApiKey() == null || incoming.getApiKey().isBlank()
                    || incoming.getModel() == null || incoming.getModel().isBlank())) {
            throw new IllegalArgumentException("openai 类型必须填写 baseUrl、apiKey 和 model");
        }

        boolean isNew = !configs.containsKey(incoming.getId());
        Map<String, ModelConfig> updated = new LinkedHashMap<>(configs);
        ModelConfig stored = copy(incoming);
        stored.setProvider(provider);

        // API Key 若为脱敏占位（****xxxx）则保留原值，避免页面编辑时把真 key 覆盖掉
        if (stored.getApiKey() != null && stored.getApiKey().startsWith("****")) {
            ModelConfig old = configs.get(incoming.getId());
            stored.setApiKey(old == null ? null : old.getApiKey());
        }

        // 设为默认时，取消其他配置的默认标记
        if (stored.isDefaultModel()) {
            for (ModelConfig c : updated.values()) {
                if (c.isDefaultModel()) {
                    c.setDefaultModel(false);
                }
            }
        }
        updated.put(stored.getId(), stored);
        configs = Collections.unmodifiableMap(updated);
        saveLocked(new ArrayList<>(updated.values()));
        notifyChange();
        log.info("模型配置已保存：{}（provider={}）", stored.getId(), stored.getProvider());
        return isNew;
    }

    /** 删除模型配置，返回是否删除成功 */
    public synchronized boolean delete(String id) {
        if (!configs.containsKey(id)) {
            return false;
        }
        Map<String, ModelConfig> updated = new LinkedHashMap<>(configs);
        updated.remove(id);
        configs = Collections.unmodifiableMap(updated);
        saveLocked(new ArrayList<>(updated.values()));
        notifyChange();
        log.info("模型配置已删除：{}", id);
        return true;
    }

    private void saveLocked(List<ModelConfig> list) {
        try {
            if (configFile.getParent() != null) {
                Files.createDirectories(configFile.getParent());
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(configFile.toFile(), list);
        } catch (IOException e) {
            throw new IllegalStateException("保存模型配置失败：" + e.getMessage(), e);
        }
    }

    private void notifyChange() {
        for (Runnable listener : changeListeners) {
            try {
                listener.run();
            } catch (Exception e) {
                log.warn("模型配置变更通知失败：{}", e.getMessage());
            }
        }
    }

    private ModelConfig copy(ModelConfig src) {
        ModelConfig c = new ModelConfig();
        c.setId(src.getId());
        c.setName(src.getName());
        c.setProvider(src.getProvider());
        c.setBaseUrl(src.getBaseUrl());
        c.setApiKey(src.getApiKey());
        c.setModel(src.getModel());
        c.setTemperature(src.getTemperature());
        c.setDefaultModel(src.isDefaultModel());
        c.setEnabled(src.isEnabled());
        return c;
    }

    private Map<String, Object> toPageMap(ModelConfig c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("provider", c.getProvider());
        m.put("baseUrl", c.getBaseUrl());
        m.put("apiKeyMasked", c.getMaskedApiKey());
        m.put("hasApiKey", c.getApiKey() != null && !c.getApiKey().isBlank());
        m.put("model", c.getModel());
        m.put("temperature", c.getTemperature());
        m.put("defaultModel", c.isDefaultModel());
        m.put("enabled", c.isEnabled());
        return m;
    }
}
