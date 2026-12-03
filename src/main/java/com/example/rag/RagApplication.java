package com.example.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.example.rag.config.RagProperties;

/**
 * 第二阶段 RAG 实战项目启动类。
 *
 * <p>一人一机运行步骤见项目根目录 README.md。</p>
 */
@SpringBootApplication
@EnableConfigurationProperties(RagProperties.class)
public class RagApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagApplication.class, args);
    }
}
