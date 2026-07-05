package com.codecollab.server;

import com.codecollab.client.model.Group;
import com.codecollab.client.model.User;
import com.codecollab.common.Constants;
import com.codecollab.common.JsonUtil;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 群组管理器
 */
public class GroupManager {

    private final ConcurrentHashMap<String, Group> groups = new ConcurrentHashMap<>();
    private final UserManager userManager;

    private static final Type GROUPS_MAP_TYPE = new TypeToken<Map<String, Group>>() {}.getType();

    public GroupManager(UserManager userManager) {
        this.userManager = userManager;
    }

    // ==================== 持久化 ====================

    public void load() {
        Map<String, Group> loaded = JsonUtil.readFromFile(Constants.GROUPS_FILE, GROUPS_MAP_TYPE);
        if (loaded != null) {
            groups.putAll(loaded);
            System.out.println("[GroupManager] 已加载 " + groups.size() + " 个群组");
        }
    }

    public void save() {
        JsonUtil.writeToFile(Constants.GROUPS_FILE, new ConcurrentHashMap<>(groups));
    }

    // ==================== 操作 ====================

    /**
     * 创建群组。
     */
    public String createGroup(String groupName, String creator) {
        if (groupName == null || groupName.trim().isEmpty()) return "群名称不能为空";
        if (groupName.length() < 2 || groupName.length() > 30) return "群名称长度 2-30 个字符";

        Group existing = groups.putIfAbsent(groupName.trim(), new Group(groupName.trim(), creator));
        if (existing != null) return "群组已存在";

        save();
        System.out.println("[GroupManager] 群组创建: " + groupName + " by " + creator);
        return null;
    }

    /**
     * 加入群组。
     */
    public String joinGroup(String groupName, String username) {
        Group group = groups.get(groupName);
        if (group == null) return "群组不存在";
        if (group.hasMember(username)) return "你已经在群中";
        group.addMember(username);
        save();
        return null;
    }

    /**
     * 退出群组。
     */
    public void leaveGroup(String groupName, String username) {
        Group group = groups.get(groupName);
        if (group == null) return;
        group.removeMember(username);
        if (group.getMemberCount() == 0) {
            groups.remove(groupName);
        }
        save();
    }

    // ==================== 查询 ====================

    public Group getGroup(String groupName) {
        return groups.get(groupName);
    }

    /**
     * 获取用户所在的所有群组。
     */
    public List<Map<String, Object>> getUserGroups(String username) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Group g : groups.values()) {
            if (g.hasMember(username)) {
                Map<String, Object> gi = new HashMap<>();
                gi.put("name", g.getName());
                gi.put("creator", g.getCreator());
                gi.put("memberCount", g.getMemberCount());
                gi.put("members", new ArrayList<>(g.getMembers()));
                result.add(gi);
            }
        }
        return result;
    }

    // ==================== 广播 ====================

    /**
     * 向群内所有成员广播消息。
     */
    public void broadcastToGroup(String groupName, String type, Object data, String excludeUser) {
        Group group = groups.get(groupName);
        if (group == null) return;

        for (String member : group.getMembers()) {
            if (excludeUser != null && member.equals(excludeUser)) continue;
            ClientHandler handler = userManager.getOnlineHandler(member);
            if (handler != null) {
                handler.send(type, data);
            }
        }
    }
}
