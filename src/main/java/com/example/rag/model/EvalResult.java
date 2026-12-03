package com.example.rag.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 单条评估记录 + 汇总结果。
 *
 * <p>召回质量与答案质量分开统计：答案错了先查「没检索到」还是
 * 「检索到了但模型没用好」，两者修复方向完全不同。</p>
 */
public class EvalResult {

    private final EvalCase evalCase;
    private final boolean recallHit;
    private final String answer;
    private final boolean keywordHit;

    public EvalResult(EvalCase evalCase, boolean recallHit, String answer, boolean keywordHit) {
        this.evalCase = evalCase;
        this.recallHit = recallHit;
        this.answer = answer;
        this.keywordHit = keywordHit;
    }

    public EvalCase getEvalCase() {
        return evalCase;
    }

    public boolean isRecallHit() {
        return recallHit;
    }

    public String getAnswer() {
        return answer;
    }

    public boolean isKeywordHit() {
        return keywordHit;
    }

    public String toCsvRow() {
        return String.join(",",
                csv(evalCase.getId()),
                csv(evalCase.getQuestion()),
                csv(evalCase.getType()),
                String.valueOf(recallHit),
                String.valueOf(keywordHit),
                csv(answer.replace("\n", " ")));
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    /** 汇总报告 */
    public static class Summary {
        private final int total;
        private final int recallHits;
        private final int keywordHits;

        public Summary(int total, int recallHits, int keywordHits) {
            this.total = total;
            this.recallHits = recallHits;
            this.keywordHits = keywordHits;
        }

        public int getTotal() {
            return total;
        }

        public int getRecallHits() {
            return recallHits;
        }

        public int getKeywordHits() {
            return keywordHits;
        }

        public double getRecallRate() {
            return total == 0 ? 0 : (double) recallHits / total;
        }

        public double getKeywordHitRate() {
            return total == 0 ? 0 : (double) keywordHits / total;
        }

        @Override
        public String toString() {
            return String.format("评估完成：共 %d 题，召回命中 %d (%.1f%%)，关键词命中 %d (%.1f%%)",
                    total, recallHits, getRecallRate() * 100, keywordHits, getKeywordHitRate() * 100);
        }
    }

    /** 由明细列表生成汇总 */
    public static Summary summarize(List<EvalResult> results) {
        int recall = 0;
        int keyword = 0;
        for (EvalResult r : results) {
            if (r.isRecallHit()) {
                recall++;
            }
            if (r.isKeywordHit()) {
                keyword++;
            }
        }
        return new Summary(results.size(), recall, keyword);
    }

    /** 明细列表（便于 Controller 返回） */
    public static List<EvalResult> copyOf(List<EvalResult> results) {
        return new ArrayList<>(results);
    }
}
