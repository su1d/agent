package com.example.rag.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.rag.model.AskResponse;
import com.example.rag.service.EvaluationService;
import com.example.rag.service.EvaluationService.EvalReport;
import com.example.rag.service.IngestionService;
import com.example.rag.service.IngestionService.IngestReport;
import com.example.rag.service.RagQueryService;

/**
 * RAG 问答与评估的 HTTP 接口。
 */
@RestController
@RequestMapping("/api/rag")
public class RagController {

    private final IngestionService ingestionService;
    private final RagQueryService ragQueryService;
    private final EvaluationService evaluationService;

    public RagController(IngestionService ingestionService,
                         RagQueryService ragQueryService,
                         EvaluationService evaluationService) {
        this.ingestionService = ingestionService;
        this.ragQueryService = ragQueryService;
        this.evaluationService = evaluationService;
    }

    /** 健康检查 */
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "stage", "2 - RAG");
    }

    /** 文档入库：POST /api/rag/ingest */
    @PostMapping("/ingest")
    public IngestReport ingest() {
        return ingestionService.ingest();
    }

    /** 清空向量库 */
    @PostMapping("/clear")
    public Map<String, String> clear() {
        ingestionService.clear();
        return Map.of("message", "向量库已清空");
    }

    /** 知识库问答：POST /api/rag/ask  {"question": "..."} */
    @PostMapping("/ask")
    public AskResponse ask(@RequestBody Map<String, String> body) {
        String question = body.get("question");
        return ragQueryService.ask(question);
    }

    /** 批量评估：POST /api/rag/eval（30~50 题，耗时较长） */
    @PostMapping("/eval")
    public EvalReport evaluate() {
        return evaluationService.run();
    }
}
