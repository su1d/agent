package com.example.rag.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.example.rag.config.RagProperties;
import com.example.rag.model.AskResponse;

/**
 * RAG 流水线后半段：检索 → 拼 Prompt → 生成回答（第 5~7 步）。
 *
 * <p>拼 Prompt 与生成由 QuestionAnswerAdvisor 自动完成（见 RagConfig），
 * 这里额外做一次检索是为了把「出处」返回给调用方，便于人工核验。</p>
 */
@Service
public class RagQueryService {

    private static final Logger log = LoggerFactory.getLogger(RagQueryService.class);

    private final ChatClient ragChatClient;
    private final VectorStore vectorStore;
    private final RagProperties properties;

    public RagQueryService(@Qualifier("ragChatClient") ChatClient ragChatClient,
                           VectorStore vectorStore,
                           RagProperties properties) {
        this.ragChatClient = ragChatClient;
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    /**
     * 检索 + 问答。
     *
     * @param question 用户问题
     * @return 答案与检索出处
     */
    public AskResponse ask(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("问题不能为空");
        }

        // 第 5 步：检索 Top-K 个相关文档块，同时保留出处信息
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(properties.getTopK())
                .similarityThreshold(properties.getSimilarityThreshold())
                .build();
        List<Document> hits = vectorStore.similaritySearch(searchRequest);
        log.info("问题「{}」检索到 {} 个相关文档块", question, hits.size());

        List<AskResponse.SourceInfo> sources = hits.stream()
                .map(this::toSourceInfo)
                .toList();

        // 第 6、7 步：QuestionAnswerAdvisor 检索并拼 Prompt，模型基于上下文生成回答
        String answer = ragChatClient.prompt()
                .user(question)
                .call()
                .content();

        return new AskResponse(question, answer, sources);
    }

    /** 只检索不生成，供评估集判「召回命中」用 */
    public List<Document> retrieve(String question) {
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(properties.getTopK())
                .similarityThreshold(properties.getSimilarityThreshold())
                .build();
        return vectorStore.similaritySearch(searchRequest);
    }

    /** 只生成答案，供评估集用（内部仍走 Advisor） */
    public String answerOnly(String question) {
        return ragChatClient.prompt().user(question).call().content();
    }

    private AskResponse.SourceInfo toSourceInfo(Document document) {
        Object source = document.getMetadata().get("source");
        String content = document.getText();
        String preview = content.length() > 120 ? content.substring(0, 120) + "…" : content;
        return new AskResponse.SourceInfo(
                document.getId(),
                source == null ? "unknown" : source.toString(),
                preview,
                document.getScore());
    }
}
