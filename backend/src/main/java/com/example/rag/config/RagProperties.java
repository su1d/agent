package com.example.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RAG 可调参数，对应 application.yml 中的 rag.* 配置。
 *
 * <p>分块、Top-K、相似度阈值是对答案质量影响最大的三个参数，
 * 把它们外置到配置文件，便于用评估集反复对比而不用改代码。</p>
 */
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    /** 知识库文档目录（项目根目录下的相对路径） */
    private String docsPath = "docs";

    /** 分块大小（token 数） */
    private int chunkSize = 800;

    /** 分块重叠（token 数） */
    private int chunkOverlap = 120;

    /** 检索返回文档块数量 */
    private int topK = 4;

    /** 相似度阈值，0~1 */
    private double similarityThreshold = 0.35;

    /** 评估集 CSV 路径 */
    private String evalCasesPath = "eval/eval-cases.csv";

    /** 评估结果输出路径 */
    private String evalResultPath = "eval/eval-result.csv";

    public String getDocsPath() {
        return docsPath;
    }

    public void setDocsPath(String docsPath) {
        this.docsPath = docsPath;
    }

    public int getChunkSize() {
        return chunkSize;
    }

    public void setChunkSize(int chunkSize) {
        this.chunkSize = chunkSize;
    }

    public int getChunkOverlap() {
        return chunkOverlap;
    }

    public void setChunkOverlap(int chunkOverlap) {
        this.chunkOverlap = chunkOverlap;
    }

    public int getTopK() {
        return topK;
    }

    public void setTopK(int topK) {
        this.topK = topK;
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public void setSimilarityThreshold(double similarityThreshold) {
        this.similarityThreshold = similarityThreshold;
    }

    public String getEvalCasesPath() {
        return evalCasesPath;
    }

    public void setEvalCasesPath(String evalCasesPath) {
        this.evalCasesPath = evalCasesPath;
    }

    public String getEvalResultPath() {
        return evalResultPath;
    }

    public void setEvalResultPath(String evalResultPath) {
        this.evalResultPath = evalResultPath;
    }
}
