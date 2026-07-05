package com.codecollab.common;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 通信协议定义
 * <p>
 * 每条消息 = 一行 JSON，以 \n 结尾。
 * 统一信封格式：{"type": "MESSAGE_TYPE", "data": { ... }}
 * <p>
 * 消息体中的换行符由 Gson 自动转义为 \n，不会破坏行协议。
 */
public final class Protocol {

    private Protocol() {}

    // ==================== 消息类型枚举 ====================

    /** 客户端 → 服务端 */
    public static final String LOGIN          = "LOGIN";
    public static final String REGISTER       = "REGISTER";
    public static final String LOGOUT         = "LOGOUT";
    public static final String FRIEND_ADD     = "FRIEND_ADD";
    public static final String FRIEND_DELETE  = "FRIEND_DELETE";
    public static final String FRIEND_LIST    = "FRIEND_LIST";
    public static final String PRIVATE_MSG    = "PRIVATE_MSG";
    public static final String GROUP_CREATE   = "GROUP_CREATE";
    public static final String GROUP_JOIN     = "GROUP_JOIN";
    public static final String GROUP_LEAVE    = "GROUP_LEAVE";
    public static final String GROUP_MSG      = "GROUP_MSG";
    public static final String AI_CHAT        = "AI_CHAT";
    public static final String HISTORY        = "HISTORY";
    public static final String SEARCH_USER    = "SEARCH_USER";
    public static final String UPDATE_PROFILE = "UPDATE_PROFILE";
    public static final String TYPING         = "TYPING";          // 打字状态

    /** 服务端 → 客户端 */
    public static final String LOGIN_RESPONSE    = "LOGIN_RESPONSE";
    public static final String REGISTER_RESPONSE = "REGISTER_RESPONSE";
    public static final String FRIEND_LIST_RESPONSE = "FRIEND_LIST_RESPONSE";
    public static final String FRIEND_ONLINE     = "FRIEND_ONLINE";
    public static final String FRIEND_OFFLINE    = "FRIEND_OFFLINE";
    public static final String FRIEND_ADDED      = "FRIEND_ADDED";
    public static final String GROUP_INVITE      = "GROUP_INVITE";
    public static final String GROUP_MEMBER_JOIN = "GROUP_MEMBER_JOIN";
    public static final String GROUP_MEMBER_LEAVE = "GROUP_MEMBER_LEAVE";
    public static final String AI_RESPONSE       = "AI_RESPONSE";
    public static final String HISTORY_RESPONSE  = "HISTORY_RESPONSE";
    public static final String SEARCH_RESPONSE   = "SEARCH_RESPONSE";
    public static final String PROFILE_UPDATED   = "PROFILE_UPDATED";
    public static final String ERROR             = "ERROR";

    /** 内容类型 */
    public static final String CONTENT_TEXT = "text";
    public static final String CONTENT_CODE = "code";

    /** AI 模式 */
    public static final String AI_MODE_CHAT      = "chat";
    public static final String AI_MODE_REVIEW    = "review";
    public static final String AI_MODE_INTERVIEW = "interview";

    // ==================== 工厂方法 ====================

    private static final Gson gson = new Gson();

    /**
     * 创建一条协议消息（用于发送）。
     *
     * @param type 消息类型
     * @param data 数据对象（POJO 或 Map）
     * @return JSON 字符串（不含换行符）
     */
    public static String createMessage(String type, Object data) {
        JsonObject envelope = new JsonObject();
        envelope.addProperty("type", type);
        envelope.add("data", gson.toJsonTree(data));
        return gson.toJson(envelope);
    }

    /**
     * 解析一行 JSON 为协议信封。
     *
     * @param line 原始 JSON 行
     * @return 解析后的 JsonObject，包含 type 和 data
     */
    public static JsonObject parseLine(String line) {
        return JsonParser.parseString(line).getAsJsonObject();
    }

    /**
     * 从信封中提取 type 字段。
     */
    public static String getType(JsonObject envelope) {
        return envelope.get("type").getAsString();
    }

    /**
     * 从信封中提取 data 字段。
     */
    public static JsonObject getData(JsonObject envelope) {
        return envelope.getAsJsonObject("data");
    }

    /**
     * 将 data 转换为指定 Java 类型。
     */
    public static <T> T parseData(JsonObject envelope, Class<T> clazz) {
        return gson.fromJson(envelope.get("data"), clazz);
    }

    /**
     * 获取全局 Gson 实例。
     */
    public static Gson gson() {
        return gson;
    }
}
