package com.codecollab.server;

import com.codecollab.client.model.Message;
import com.codecollab.common.Constants;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 消息存储
 * <p>
 * 维护两类存储：
 * 1. 聊天记录缓存（最近 50 条，内存中）
 * 2. 离线消息队列（用户上线时推送）
 */
public class MessageStore {

    /** 私聊记录：key = "alice:bob"（字母排序），value = 最近 50 条 */
    private final ConcurrentHashMap<String, LinkedList<Message>> privateCache = new ConcurrentHashMap<>();

    /** 群聊记录：key = groupName */
    private final ConcurrentHashMap<String, LinkedList<Message>> groupCache = new ConcurrentHashMap<>();

    /** 离线消息：username → 消息队列 */
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<Message>> offlineQueue = new ConcurrentHashMap<>();

    // ==================== 私聊 ====================

    private static String privateKey(String user1, String user2) {
        return user1.compareTo(user2) < 0 ? user1 + ":" + user2 : user2 + ":" + user1;
    }

    public void addPrivateMessage(String from, String to, Message msg) {
        String key = privateKey(from, to);
        LinkedList<Message> list = privateCache.computeIfAbsent(key, k -> new LinkedList<>());
        synchronized (list) {
            list.addLast(msg);
            while (list.size() > Constants.MESSAGE_CACHE_SIZE) {
                list.removeFirst();
            }
        }
    }

    public List<Message> getPrivateHistory(String user1, String user2) {
        String key = privateKey(user1, user2);
        LinkedList<Message> list = privateCache.get(key);
        if (list == null) return List.of();
        synchronized (list) {
            return new ArrayList<>(list);
        }
    }

    // ==================== 群聊 ====================

    public void addGroupMessage(String groupName, Message msg) {
        LinkedList<Message> list = groupCache.computeIfAbsent(groupName, k -> new LinkedList<>());
        synchronized (list) {
            list.addLast(msg);
            while (list.size() > Constants.MESSAGE_CACHE_SIZE) {
                list.removeFirst();
            }
        }
    }

    public List<Message> getGroupHistory(String groupName) {
        LinkedList<Message> list = groupCache.get(groupName);
        if (list == null) return List.of();
        synchronized (list) {
            return new ArrayList<>(list);
        }
    }

    // ==================== 离线消息 ====================

    public void addOfflineMessage(String username, Message msg) {
        ConcurrentLinkedQueue<Message> queue = offlineQueue.computeIfAbsent(
                username, k -> new ConcurrentLinkedQueue<>());
        queue.offer(msg);
    }

    /**
     * 获取并清空离线消息。
     */
    public List<Message> getAndClearOfflineMessages(String username) {
        Queue<Message> queue = offlineQueue.remove(username);
        if (queue == null) return List.of();
        return new ArrayList<>(queue);
    }
}
