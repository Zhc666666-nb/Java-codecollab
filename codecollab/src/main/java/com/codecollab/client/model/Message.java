package com.codecollab.client.model;

import java.util.UUID;

/**
 * 消息数据模型（纯 POJO）
 * <p>
 * contentType: "text" | "code"
 * mode: "chat" | "review" | "interview"（仅 AI 消息使用）
 */
public class Message {

    private String id;
    private String from;
    private String to;
    private String groupName;
    private String content;
    private String contentType;   // text / code
    private String language;      // java / python / ...（代码块语言）
    private String mode;          // chat / review / interview
    private long timestamp;

    public Message() {
        this.id = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
        this.contentType = "text";
    }

    /** 创建私聊文本消息 */
    public static Message privateText(String from, String to, String content) {
        Message m = new Message();
        m.from = from;
        m.to = to;
        m.content = content;
        m.contentType = "text";
        return m;
    }

    /** 创建私聊代码消息 */
    public static Message privateCode(String from, String to, String content, String language) {
        Message m = new Message();
        m.from = from;
        m.to = to;
        m.content = content;
        m.contentType = "code";
        m.language = language;
        return m;
    }

    /** 创建群聊消息 */
    public static Message groupMessage(String groupName, String from, String content) {
        Message m = new Message();
        m.groupName = groupName;
        m.from = from;
        m.content = content;
        m.contentType = "text";
        return m;
    }

    /** 创建 AI 对话消息 */
    public static Message aiChat(String from, String content, String mode) {
        Message m = new Message();
        m.from = from;
        m.to = "AI小助手";
        m.content = content;
        m.contentType = "text";
        m.mode = (mode != null) ? mode : "chat";
        return m;
    }

    /** 创建 AI 响应消息 */
    public static Message aiResponse(String to, String content, String contentType, String mode) {
        Message m = new Message();
        m.from = "AI小助手";
        m.to = to;
        m.content = content;
        m.contentType = (contentType != null) ? contentType : "text";
        m.mode = (mode != null) ? mode : "chat";
        return m;
    }

    // ==================== Getter/Setter ====================

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getFrom() { return from; }
    public void setFrom(String from) { this.from = from; }

    public String getTo() { return to; }
    public void setTo(String to) { this.to = to; }

    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    /** 判断是否群聊消息 */
    public boolean isGroupMessage() {
        return groupName != null && !groupName.isEmpty();
    }

    @Override
    public String toString() {
        return "Message{" + "from='" + from + "', to='" + to + "', content='" +
               (content != null && content.length() > 30 ? content.substring(0, 30) + "..." : content) + "'}";
    }
}
