package com.example.rag.agent.model;

/** 工具执行失败时抛出，框架会把消息回灌给模型让它自我修正 */
public class ToolUseException extends RuntimeException {

    public ToolUseException(String message) {
        super(message);
    }
}
