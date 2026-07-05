package com.codecollab.server;

import com.codecollab.client.model.User;
import com.codecollab.common.Constants;
import com.codecollab.common.JsonUtil;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户管理器
 * <p>
 * 负责注册、登录、资料修改、数据持久化。
 * 所有共享状态使用 ConcurrentHashMap 保证线程安全。
 * 复合操作（如注册去重）使用 computeIfAbsent 保证原子性。
 */
public class UserManager {

    /** 全部注册用户：username → User（包含密码） */
    private final ConcurrentHashMap<String, User> users = new ConcurrentHashMap<>();

    /** 在线用户：username → ClientHandler */
    private final ConcurrentHashMap<String, ClientHandler> onlineClients = new ConcurrentHashMap<>();

    private static final Type USERS_MAP_TYPE = new TypeToken<Map<String, User>>() {}.getType();

    // ==================== 生命周期 ====================

    /** 从文件加载用户数据 */
    public void load() {
        Map<String, User> loaded = JsonUtil.readFromFile(Constants.USERS_FILE, USERS_MAP_TYPE);
        if (loaded != null) {
            users.putAll(loaded);
            System.out.println("[UserManager] 已加载 " + users.size() + " 个用户");
        } else {
            System.out.println("[UserManager] 用户数据文件不存在，初始化为空");
        }
    }

    /** 持久化用户数据到文件 */
    public void save() {
        JsonUtil.writeToFile(Constants.USERS_FILE, new ConcurrentHashMap<>(users));
    }

    // ==================== 注册 ====================

    /**
     * 注册新用户。
     *
     * @return null 表示成功，否则返回错误消息
     */
    public String register(String username, String password, String nickname) {
        if (username == null || username.trim().isEmpty()) return "用户名不能为空";
        if (password == null || password.trim().isEmpty()) return "密码不能为空";
        if (username.length() < 3 || username.length() > 20) return "用户名长度 3-20 个字符";
        if (password.length() < 4) return "密码至少 4 位";
        if (username.equalsIgnoreCase(Constants.AI_USERNAME)) return "该用户名被保留";

        User newUser = new User(username.trim(), password, (nickname != null && !nickname.trim().isEmpty())
                ? nickname.trim() : username.trim());

        User existing = users.putIfAbsent(username.trim(), newUser);
        if (existing != null) {
            return "用户名已存在";
        }

        save();
        System.out.println("[UserManager] 新用户注册: " + username);
        return null; // 成功
    }

    // ==================== 登录 ====================

    /**
     * 验证登录。
     *
     * @return null 表示成功，否则返回错误消息
     */
    public String login(String username, String password, ClientHandler handler) {
        if (username == null || password == null) return "用户名或密码不能为空";

        User user = users.get(username);
        if (user == null) return "用户不存在";
        if (!user.getPassword().equals(password)) return "密码错误";

        // 踢掉旧连接（同一账号重复登录）
        ClientHandler old = onlineClients.get(username);
        if (old != null) {
            old.kick("您的账号在另一处登录");
            onlineClients.remove(username);
        }

        onlineClients.put(username, handler);
        System.out.println("[UserManager] 用户登录: " + username + " (在线: " + onlineClients.size() + ")");
        return null; // 成功
    }

    // ==================== 登出 ====================

    public void logout(String username) {
        onlineClients.remove(username);
        System.out.println("[UserManager] 用户登出: " + username + " (在线: " + onlineClients.size() + ")");
    }

    // ==================== 资料 ====================

    public User getUser(String username) {
        return users.get(username);
    }

    /**
     * 更新个人资料。
     * @return null 表示成功，否则返回错误消息
     */
    public String updateProfile(String username, String newNickname, java.util.List<String> techTags) {
        User user = users.get(username);
        if (user == null) return "用户不存在";

        if (newNickname != null && !newNickname.trim().isEmpty()) {
            user.setNickname(newNickname.trim());
        }
        if (techTags != null) {
            user.setTechTags(techTags);
        }
        save();
        System.out.println("[UserManager] 用户资料更新: " + username);
        return null;
    }

    // ==================== 查询 ====================

    /** 判断用户是否在线 */
    public boolean isOnline(String username) {
        return onlineClients.containsKey(username);
    }

    /** 获取在线用户的 ClientHandler */
    public ClientHandler getOnlineHandler(String username) {
        return onlineClients.get(username);
    }

    /** 搜索用户（模糊匹配 username 或 nickname） */
    public java.util.List<User> searchUsers(String keyword) {
        java.util.List<User> result = new java.util.ArrayList<>();
        String lowerKeyword = keyword.toLowerCase();
        for (User u : users.values()) {
            if (u.getUsername().toLowerCase().contains(lowerKeyword)
                    || u.getNickname().toLowerCase().contains(lowerKeyword)) {
                result.add(u.safeCopy());
            }
        }
        return result;
    }

    /** 获取所有在线用户名 */
    public java.util.Set<String> getOnlineUsernames() {
        return onlineClients.keySet();
    }

    /** 获取用户总数 */
    public int getUserCount() {
        return users.size();
    }

    /** 获取在线用户数 */
    public int getOnlineCount() {
        return onlineClients.size();
    }
}
