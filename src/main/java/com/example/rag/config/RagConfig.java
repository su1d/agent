package com.example.rag.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 核心装配：向量库 + 带 QuestionAnswerAdvisor 的 ChatClient。
 *
 * <p>一人一机默认用 SimpleVectorStore（纯内存、零 Docker），适合学习与验证；
 * 需要持久化时再按 README 切换到 PGVector，业务代码不用改。</p>
 *
 * <p>注意：Spring AI 1.0+ 的 QuestionAnswerAdvisor 包路径为
 * {@code org.springframework.ai.chat.client.advisor.vectorstore}。</p>
 */
@Configuration
public class RagConfig {

    /** 提示词约束：只依据上下文回答，并要求给出出处，抑制模型硬编 */
    private static final String USER_TEXT_ADVISE = """
            请严格依据下面的参考资料回答用户问题。
            如果参考资料中没有答案，请直接回答「知识库中没有相关信息」，不要编造。
            回答末尾请注明参考了哪一段资料（如：参考资料 1）。

            参考资料：
            {question_answer_context}

            用户问题：{question}
            """;

    /**
     * 向量库：SimpleVectorStore 由本地 Ollama Embedding 模型驱动。
     * EmbeddingModel 由 spring-ai-starter-model-ollama 自动装配。
     */
    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }

    /**
     * RAG ChatClient：QuestionAnswerAdvisor 负责「检索 → 拼 Prompt → 生成」三步。
     * Top-K 与相似度阈值来自配置，便于用评估集反复调优。
     */
    @Bean(name = "ragChatClient")
    public ChatClient ragChatClient(ChatClient.Builder builder,
                                    VectorStore vectorStore,
                                    RagProperties properties) {
        SearchRequest searchRequest = SearchRequest.builder()
                .topK(properties.getTopK())
                .similarityThreshold(properties.getSimilarityThreshold())
                .build();

        // Spring AI 1.1.x：旧版 userTextAdvise(String) 已改为 promptTemplate(PromptTemplate)
        QuestionAnswerAdvisor qaAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(searchRequest)
                .promptTemplate(new PromptTemplate(USER_TEXT_ADVISE))
                .build();

        return builder
                .defaultAdvisors(qaAdvisor)
                .build();
    }
}
