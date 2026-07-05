package com.codecollab.common;

/**
 * 全局常量定义
 */
public final class Constants {

    private Constants() {}

    /** 服务端默认端口 */
    public static final int SERVER_PORT = 8888;

    /** 默认服务器地址（客户端连接用） */
    public static final String DEFAULT_HOST = "127.0.0.1";

    /** 聊天记录缓存上限（条） */
    public static final int MESSAGE_CACHE_SIZE = 50;

    /** AI API 连接超时（毫秒） */
    public static final int AI_CONNECT_TIMEOUT = 10_000;

    /** AI API 读取超时（毫秒） */
    public static final int AI_READ_TIMEOUT = 30_000;

    /** 数据存储目录 */
    public static final String DATA_DIR = "data";

    /** 用户数据文件 */
    public static final String USERS_FILE = "data/users.json";

    /** 好友关系文件 */
    public static final String FRIENDS_FILE = "data/friends.json";

    /** 群组数据文件 */
    public static final String GROUPS_FILE = "data/groups.json";

    /** 配置文件 */
    public static final String CONFIG_FILE = "config.properties";

    /** AI 虚拟助手用户名 */
    public static final String AI_USERNAME = "AI小助手";

    /** AI 虚拟助手昵称 */
    public static final String AI_NICKNAME = "AI小助手";
}
