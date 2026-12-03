package com.example.rag.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import com.example.rag.config.RagProperties;
import com.example.rag.model.EvalCase;
import com.example.rag.model.EvalResult;
import com.example.rag.model.EvalResult.Summary;

/**
 * 批量评估：30~50 题的召回命中 + 答案关键词命中（第二阶段的关键产出）。
 *
 * <p>召回与答案分开统计：答案错了先查「没检索到」还是「检索到了但模型没用好」，
 * 两者修复方向完全不同。</p>
 */
@Service
public class EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

    private final RagQueryService ragQueryService;
    private final RagProperties properties;

    public EvaluationService(RagQueryService ragQueryService, RagProperties properties) {
        this.ragQueryService = ragQueryService;
        this.properties = properties;
    }

    /** 运行完整评估，返回明细与汇总 */
    public EvalReport run() {
        List<EvalCase> cases = loadCases();
        log.info("加载评估集 {} 题：{}", cases.size(), properties.getEvalCasesPath());

        List<EvalResult> results = new ArrayList<>();
        for (EvalCase c : cases) {
            // 召回侧：Top-K 中是否包含期望文档
            List<Document> hits = ragQueryService.retrieve(c.getQuestion());
            boolean recallHit = hits.stream()
                    .map(d -> d.getMetadata().get("source"))
                    .filter(java.util.Objects::nonNull)
                    .map(Object::toString)
                    .anyMatch(source -> source.contains(c.getExpectedSource()));

            // 答案侧：答案是否包含期望关键词（简化判分，人工可复核 CSV）
            String answer = ragQueryService.answerOnly(c.getQuestion());
            boolean keywordHit = checkKeywords(answer, c.getExpectedKeywords());

            results.add(new EvalResult(c, recallHit, answer, keywordHit));
            log.info("[{}] {} 召回={} 关键词={}", c.getId(), c.getType(), recallHit, keywordHit);
        }

        Summary summary = EvalResult.summarize(results);
        log.info("{}", summary);
        writeResultCsv(results);
        return new EvalReport(results, summary);
    }

    /** 读取 CSV：id,question,type,expectedSource,expectedKeywords（第一行表头跳过） */
    private List<EvalCase> loadCases() {
        Path path = Paths.get(properties.getEvalCasesPath());
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("评估集文件不存在：" + path.toAbsolutePath());
        }
        List<EvalCase> cases = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] cols = splitCsv(line);
                if (cols.length < 5) {
                    log.warn("跳过格式不正确的评估行：{}", line);
                    continue;
                }
                cases.add(new EvalCase(cols[0], cols[1], cols[2], cols[3], cols[4]));
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取评估集失败：" + e.getMessage(), e);
        }
        return cases;
    }

    /** 支持双引号包裹字段的简单 CSV 解析器（评估集由自己维护，无需通用 CSV 库） */
    private static String[] splitCsv(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                fields.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString().trim());
        return fields.toArray(new String[0]);
    }

    /** 拒答型：期望答案含「没有相关信息」；其余：包含任一关键词 */
    private boolean checkKeywords(String answer, String expectedKeywords) {
        if (answer == null) {
            return false;
        }
        String lower = answer.toLowerCase(Locale.ROOT);
        if (expectedKeywords == null || expectedKeywords.isBlank()) {
            return true;
        }
        for (String keyword : expectedKeywords.split("\\|")) {
            if (!keyword.isBlank() && lower.contains(keyword.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private void writeResultCsv(List<EvalResult> results) {
        Path path = Paths.get(properties.getEvalResultPath());
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            List<String> lines = new ArrayList<>();
            lines.add("id,question,type,召回命中,关键词命中,answer");
            for (EvalResult r : results) {
                lines.add(r.toCsvRow());
            }
            Files.write(path, lines, StandardCharsets.UTF_8);
            log.info("评估明细已写入 {}", path.toAbsolutePath());
        } catch (IOException e) {
            log.warn("写入评估结果失败：{}", e.getMessage());
        }
    }

    /** 评估报告：明细 + 汇总 */
    public static class EvalReport {
        private final List<EvalResult> results;
        private final Summary summary;

        public EvalReport(List<EvalResult> results, Summary summary) {
            this.results = results;
            this.summary = summary;
        }

        public List<EvalResult> getResults() {
            return results;
        }

        public Summary getSummary() {
            return summary;
        }
    }
}
