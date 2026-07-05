package com.codecollab.server;

import com.codecollab.client.model.User;
import com.codecollab.common.Constants;
import com.codecollab.common.JsonUtil;
import com.codecollab.common.Protocol;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 好友管理器
 * <p>
 * 好友关系为双向：添加后双方互为好友。
 * 复合操作（双向添加/删除）使用 synchronized 块保证原子性。
 */
public class FriendManager {

    private final ConcurrentHashMap<String, Set<String>> friendships = new ConcurrentHashMap<>();
    private final UserManager userManager;

    private static final Type FRIENDS_MAP_TYPE = new TypeToken<Map<String, Set<String>>>() {}.getType();

    public FriendManager(UserManager userManager) {
        this.userManager = userManager;
    }

    // ==================== 持久化 ====================

    public void load() {
        Map<String, Set<String>> loaded = JsonUtil.readFromFile(Constants.FRIENDS_FILE, FRIENDS_MAP_TYPE);
        if (loaded != null) {
            friendships.putAll(loaded);
            System.out.println("[FriendManager] 已加载好友数据");
        }
    }

    public void save() {
        JsonUtil.writeToFile(Constants.FRIENDS_FILE, new ConcurrentHashMap<>(friendships));
    }

    // ==================== 操作 ====================

    /**
     * 添加好友（双向）。
     */
    public String addFriend(String from, String to) {
        if (from.equals(to)) return "不能添加自己为好友";
        if (to.equals(Constants.AI_USERNAME)) return "AI小助手是所有人的默认好友，无需添加";

        User toUser = userManager.getUser(to);
        if (toUser == null) return "用户不存在";

        // 同步块保证双向写入原子性
        synchronized (this) {
            friendships.computeIfAbsent(from, k -> ConcurrentHashMap.newKeySet()).add(to);
            friendships.computeIfAbsent(to, k -> ConcurrentHashMap.newKeySet()).add(from);
        }
        save();
        System.out.println("[FriendManager] " + from + " 和 " + to + " 成为好友");
        return null;
    }

    /**
     * 删除好友（双向）。
     */
    public void removeFriend(String from, String to) {
        synchronized (this) {
            Set<String> f1 = friendships.get(from);
            if (f1 != null) f1.remove(to);
            Set<String> f2 = friendships.get(to);
            if (f2 != null) f2.remove(from);
        }
        save();
    }

    // ==================== 查询 ====================

    public Set<String> getFriends(String username) {
        return friendships.getOrDefault(username, Collections.emptySet());
    }

    public boolean isFriend(String user1, String user2) {
        Set<String> friends = friendships.get(user1);
        return friends != null && friends.contains(user2);
    }

    // ==================== 广播 ====================

    /**
     * 广播好友上下线状态。
     */
    public void broadcastOnlineStatus(String username, boolean online) {
        Set<String> friends = friendships.get(username);
        if (friends == null) return;

        String type = online ? Protocol.FRIEND_ONLINE : Protocol.FRIEND_OFFLINE;
        Map<String, Object> data = Map.of("username", username);

        for (String f : friends) {
            ClientHandler handler = userManager.getOnlineHandler(f);
            if (handler != null) {
                handler.send(type, data);
            }
        }
    }

    /**
     * 向所有好友广播消息。
     */
    public void broadcastToFriends(String username, String type, Object data) {
        Set<String> friends = friendships.get(username);
        if (friends == null) return;

        for (String f : friends) {
            ClientHandler handler = userManager.getOnlineHandler(f);
            if (handler != null) {
                handler.send(type, data);
            }
        }
    }
}
