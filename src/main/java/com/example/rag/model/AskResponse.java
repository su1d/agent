package com.example.rag.model;

import java.util.List;

/**
 * 问答接口返回：答案 + 检索到的出处（便于人工核验）。
 */
public class AskResponse {

    private final String question;
    private final String answer;
    private final List<SourceInfo> sources;

    public AskResponse(String question, String answer, List<SourceInfo> sources) {
        this.question = question;
        this.answer = answer;
        this.sources = sources;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public List<SourceInfo> getSources() {
        return sources;
    }

    /** 检索命中文档块的摘要信息 */
    public static class SourceInfo {
        private final String documentId;
        private final String source;
        private final String contentPreview;
        private final Double score;

        public SourceInfo(String documentId, String source, String contentPreview, Double score) {
            this.documentId = documentId;
            this.source = source;
            this.contentPreview = contentPreview;
            this.score = score;
        }

        public String getDocumentId() {
            return documentId;
        }

        public String getSource() {
            return source;
        }

        public String getContentPreview() {
            return contentPreview;
        }

        public Double getScore() {
            return score;
        }
    }
}
