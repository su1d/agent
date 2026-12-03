package com.example.rag.model;

/**
 * 评估集中的一个测试问题。
 * 对应 eval/eval-cases.csv 的一行。
 */
public class EvalCase {

    /** 编号，如 Q01 */
    private final String id;

    /** 用户问题 */
    private final String question;

    /** 类型：事实型 / 多跳型 / 边界型 / 拒答型 */
    private final String type;

    /** 期望命中的文档文件名（判召回用）；拒答型可留空 */
    private final String expectedSource;

    /** 期望答案包含的关键词，多个用 | 分隔（判答案用）；拒答型可留空 */
    private final String expectedKeywords;

    public EvalCase(String id, String question, String type,
                    String expectedSource, String expectedKeywords) {
        this.id = id;
        this.question = question;
        this.type = type;
        this.expectedSource = expectedSource;
        this.expectedKeywords = expectedKeywords;
    }

    public String getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }

    public String getType() {
        return type;
    }

    public String getExpectedSource() {
        return expectedSource;
    }

    public String getExpectedKeywords() {
        return expectedKeywords;
    }
}
