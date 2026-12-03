package com.example.rag.modelcenter.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.rag.modelcenter.model.ModelConfig;
import com.example.rag.modelcenter.service.ModelRegistry;

/**
 * 模型配置的页面接口：列表、新增/更新、删除、重新加载。
 * API Key 在列表接口中脱敏，只在保存时接收明文。
 */
@RestController
@RequestMapping("/api/models")
public class ModelController {

    private final ModelRegistry registry;

    public ModelController(ModelRegistry registry) {
        this.registry = registry;
    }

    /** 模型列表（API Key 脱敏） */
    @GetMapping
    public Map<String, Object> list() {
        return Map.of("models", registry.allForPage());
    }

    /** 新增或更新模型配置 */
    @PostMapping
    public Map<String, Object> save(@RequestBody ModelConfig config) {
        boolean created = registry.upsert(config);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", created);
        result.put("id", config.getId());
        result.put("message", created ? "模型配置已新增" : "模型配置已更新");
        return result;
    }

    /** 删除模型配置 */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable String id) {
        boolean deleted = registry.delete(id);
        return Map.of("deleted", deleted,
                "message", deleted ? "模型配置已删除" : "模型配置不存在：" + id);
    }

    /** 重新从 models.json 加载（手动改文件后用） */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        registry.load();
        return Map.of("message", "模型配置已重新加载", "count", registry.all().size());
    }
}
