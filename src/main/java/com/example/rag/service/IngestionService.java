package com.example.rag.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import com.example.rag.config.RagProperties;

/**
 * RAG 流水线前半段：文档解析 → 分块 → Embedding → 存入向量库（第 1~4 步）。
 *
 * <p>一人一机起步只处理 .md / .txt，零额外依赖；需要 PDF/Word 时按 README
 * 引入 TikaDocumentReader 即可，分块与入库逻辑不变。</p>
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final VectorStore vectorStore;
    private final RagProperties properties;

    public IngestionService(VectorStore vectorStore, RagProperties properties) {
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    /** 入库结果统计 */
    public static class IngestReport {
        private final int fileCount;
        private final int chunkCount;
        private final List<String> fileNames;

        public IngestReport(int fileCount, int chunkCount, List<String> fileNames) {
            this.fileCount = fileCount;
            this.chunkCount = chunkCount;
            this.fileNames = fileNames;
        }

        public int getFileCount() {
            return fileCount;
        }

        public int getChunkCount() {
            return chunkCount;
        }

        public List<String> getFileNames() {
            return fileNames;
        }

        @Override
        public String toString() {
            return String.format("入库完成：%d 个文件，切分为 %d 个文档块", fileCount, chunkCount);
        }
    }

    /**
     * 扫描 docs 目录，把 .md / .txt 解析、分块、向量化后写入向量库。
     * 重复调用会追加；需要全量重建时先调用 clear()。
     */
    public IngestReport ingest() {
        Path docsDir = Paths.get(properties.getDocsPath());
        if (!Files.isDirectory(docsDir)) {
            throw new IllegalStateException("知识库目录不存在：" + docsDir.toAbsolutePath());
        }

        // 第 1 步：文档解析 —— 读成 Document，metadata 保留来源文件名
        List<Document> documents = new ArrayList<>();
        List<String> fileNames = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(docsDir)) {
            List<Path> files = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase();
                        return name.endsWith(".md") || name.endsWith(".txt");
                    })
                    .sorted()
                    .toList();

            for (Path file : files) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                if (content.isBlank()) {
                    continue;
                }
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("source", docsDir.relativize(file).toString().replace('\\', '/'));
                documents.add(new Document(content, metadata));
                fileNames.add(metadata.get("source").toString());
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取知识库文档失败：" + e.getMessage(), e);
        }

        if (documents.isEmpty()) {
            throw new IllegalStateException("知识库目录里没有 .md 或 .txt 文件：" + docsDir.toAbsolutePath());
        }
        log.info("文档解析完成，读取 {} 个文件", documents.size());

        // 第 2 步：分块 —— chunk size / overlap 来自配置，可用评估集反复调优
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(properties.getChunkSize())
                .withMinChunkSizeChars(Math.max(20, properties.getChunkOverlap()))
                .withMinChunkLengthToEmbed(20)
                .withMaxNumChunks(10000)
                .withKeepSeparator(true)
                .build();
        List<Document> chunks = splitter.apply(documents);
        log.info("分块完成，共 {} 个文档块（chunkSize={}, overlap={}）",
                chunks.size(), properties.getChunkSize(), properties.getChunkOverlap());

        // 第 3、4 步：Embedding + 入库 —— 由 Ollama Embedding 模型与 VectorStore 自动完成
        vectorStore.add(chunks);
        IngestReport report = new IngestReport(fileNames.size(), chunks.size(), fileNames);
        log.info("{}", report);
        return report;
    }

    /** 清空向量库（SimpleVectorStore 为内存库，重启也会清空） */
    public void clear() {
        vectorStore.delete((org.springframework.ai.vectorstore.filter.Filter.Expression) null);
        log.info("向量库已清空");
    }
}
