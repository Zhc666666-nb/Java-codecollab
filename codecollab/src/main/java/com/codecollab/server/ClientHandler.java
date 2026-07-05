package com.codecollab.server;

import com.codecollab.client.model.Message;
import com.codecollab.client.model.User;
import com.codecollab.common.Protocol;
import com.codecollab.common.Constants;
import com.google.gson.JsonObject;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 客户端连接处理器
 * <p>
 * 每个在线用户对应一个 ClientHandler 实例，运行在独立线程中。
 * 负责：读取消息 → 路由到对应 Manager → 写回响应。
 * <p>
 * 线程安全：sendJson() 可能被其他线程调用（如转发消息），
 * 因此 out 的访问需要同步。
 */
public class ClientHandler extends Thread {

    private final Socket socket;
    private final ChatServer server;
    private final UserManager userManager;
    private final FriendManager friendManager;
    private final GroupManager groupManager;
    private final MessageStore messageStore;

    private BufferedReader reader;
    private final PrintWriter writer;
    private String username; // 登录后绑定

    public ClientHandler(Socket socket, ChatServer server,
                         UserManager userManager, FriendManager friendManager,
                         GroupManager groupManager, MessageStore messageStore) throws IOException {
        this.socket = socket;
        this.server = server;
        this.userManager = userManager;
        this.friendManager = friendManager;
        this.groupManager = groupManager;
        this.messageStore = messageStore;

        this.reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    // ==================== 运行 ====================

    @Override
    public void run() {
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                try {
                    JsonObject envelope = Protocol.parseLine(line);
                    handle(envelope);
                } catch (Exception e) {
                    System.err.println("[ClientHandler] 消息处理异常: " + e.getMessage());
                    sendError("消息格式错误: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            // 连接断开
            if (username != null) {
                System.out.println("[ClientHandler] 连接断开: " + username);
            }
        } finally {
            disconnect();
        }
    }

    // ==================== 消息路由 ====================

    private void handle(JsonObject envelope) {
        String type = Protocol.getType(envelope);
        JsonObject data = Protocol.getData(envelope);

        switch (type) {
            case Protocol.LOGIN          -> handleLogin(data);
            case Protocol.REGISTER       -> handleRegister(data);
            case Protocol.LOGOUT         -> handleLogout(data);
            case Protocol.FRIEND_ADD     -> handleFriendAdd(data);
            case Protocol.FRIEND_DELETE  -> handleFriendDelete(data);
            case Protocol.FRIEND_LIST    -> handleFriendList(data);
            case Protocol.PRIVATE_MSG    -> handlePrivateMsg(data);
            case Protocol.GROUP_CREATE   -> handleGroupCreate(data);
            case Protocol.GROUP_JOIN     -> handleGroupJoin(data);
            case Protocol.GROUP_LEAVE    -> handleGroupLeave(data);
            case Protocol.GROUP_MSG      -> handleGroupMsg(data);
            case Protocol.AI_CHAT        -> handleAIChat(data);
            case Protocol.HISTORY        -> handleHistory(data);
            case Protocol.SEARCH_USER    -> handleSearchUser(data);
            case Protocol.UPDATE_PROFILE -> handleUpdateProfile(data);
            case Protocol.TYPING         -> handleTyping(data);
            default -> sendError("未知消息类型: " + type);
        }
    }

    // ==================== 业务处理 ====================

    private void handleLogin(JsonObject data) {
        String username = data.get("username").getAsString();
        String password = data.get("password").getAsString();

        String error = userManager.login(username, password, this);
        if (error != null) {
            send(Protocol.LOGIN_RESPONSE, Map.of("success", false, "message", error));
            return;
        }

        this.username = username;
        User user = userManager.getUser(username);

        // 获取好友列表
        Set<String> friendSet = friendManager.getFriends(username);
        List<Map<String, Object>> friends = new ArrayList<>();
        if (friendSet != null) {
            for (String f : friendSet) {
                User fu = userManager.getUser(f);
                Map<String, Object> fi = new HashMap<>();
                fi.put("username", f);
                fi.put("nickname", fu != null ? fu.getNickname() : f);
                fi.put("online", userManager.isOnline(f));
                fi.put("techTags", fu != null ? fu.getTechTags() : List.of());
                friends.add(fi);
            }
        }

        // 获取群组列表
        var groups = groupManager.getUserGroups(username);

        // 获取离线消息
        var pending = messageStore.getAndClearOfflineMessages(username);

        Map<String, Object> resp = new HashMap<>();
        resp.put("success", true);
        resp.put("message", "登录成功");
        resp.put("user", user.safeCopy());
        resp.put("friends", friends);
        resp.put("groups", groups);
        resp.put("pendingMessages", pending != null ? pending : List.of());
        send(Protocol.LOGIN_RESPONSE, resp);

        // 广播好友上线
        friendManager.broadcastOnlineStatus(username, true);

        System.out.println("[ClientHandler] " + username + " 登录成功");
    }

    private void handleRegister(JsonObject data) {
        String username = data.get("username").getAsString();
        String password = data.get("password").getAsString();
        String nickname = data.has("nickname") ? data.get("nickname").getAsString() : username;

        String error = userManager.register(username, password, nickname);
        if (error != null) {
            send(Protocol.REGISTER_RESPONSE, Map.of("success", false, "message", error));
        } else {
            send(Protocol.REGISTER_RESPONSE, Map.of("success", true, "message", "注册成功"));
        }
    }

    private void handleLogout(JsonObject data) {
        if (username != null) {
            userManager.logout(username);
            friendManager.broadcastOnlineStatus(username, false);
        }
        send(Protocol.LOGOUT, Map.of("message", "已登出"));
    }

    private void handleFriendAdd(JsonObject data) {
        String from = data.get("from").getAsString();
        String to = data.get("to").getAsString();
        String error = friendManager.addFriend(from, to);
        if (error != null) {
            sendError(error);
            return;
        }
        // 通知被添加方
        User fromUser = userManager.getUser(from);
        ClientHandler target = userManager.getOnlineHandler(to);
        if (target != null) {
            Map<String, Object> fd = new HashMap<>();
            fd.put("username", from);
            fd.put("nickname", fromUser != null ? fromUser.getNickname() : from);
            fd.put("techTags", fromUser != null ? fromUser.getTechTags() : List.of());
            target.send(Protocol.FRIEND_ADDED, fd);
        }
        // 告知添加方成功，返回好友信息
        User toUser = userManager.getUser(to);
        Map<String, Object> resp = new HashMap<>();
        resp.put("username", to);
        resp.put("nickname", toUser != null ? toUser.getNickname() : to);
        resp.put("online", userManager.isOnline(to));
        resp.put("techTags", toUser != null ? toUser.getTechTags() : List.of());
        send(Protocol.FRIEND_LIST_RESPONSE, Map.of("added", resp));
    }

    private void handleFriendDelete(JsonObject data) {
        String from = data.get("from").getAsString();
        String to = data.get("to").getAsString();
        friendManager.removeFriend(from, to);
        send(Protocol.FRIEND_LIST_RESPONSE, Map.of("removed", to));
    }

    private void handleFriendList(JsonObject data) {
        String user = data.get("username").getAsString();
        Set<String> friendSet = friendManager.getFriends(user);
        List<Map<String, Object>> friends = new ArrayList<>();
        if (friendSet != null) {
            for (String f : friendSet) {
                User fu = userManager.getUser(f);
                Map<String, Object> fi = new HashMap<>();
                fi.put("username", f);
                fi.put("nickname", fu != null ? fu.getNickname() : f);
                fi.put("online", userManager.isOnline(f));
                fi.put("techTags", fu != null ? fu.getTechTags() : List.of());
                friends.add(fi);
            }
        }
        send(Protocol.FRIEND_LIST_RESPONSE, Map.of("friends", friends));
    }

    private void handlePrivateMsg(JsonObject data) {
        String from = data.get("from").getAsString();
        String to = data.get("to").getAsString();
        String content = data.get("content").getAsString();
        String contentType = data.has("contentType") ? data.get("contentType").getAsString() : "text";
        String language = data.has("language") ? data.get("language").getAsString() : null;

        // 检查目标是否为 AI
        if (to.equals(Constants.AI_USERNAME)) {
            handleAIChat(data);
            return;
        }

        Message msg = Message.privateText(from, to, content);
        msg.setContentType(contentType);
        msg.setLanguage(language);

        // 缓存消息
        messageStore.addPrivateMessage(from, to, msg);

        // 转发给目标
        ClientHandler target = userManager.getOnlineHandler(to);
        if (target != null) {
            target.send(Protocol.PRIVATE_MSG, msg);
        } else {
            // 离线消息
            messageStore.addOfflineMessage(to, msg);
            send(Protocol.PRIVATE_MSG, Map.of(
                    "from", from, "to", to, "content", content,
                    "contentType", contentType, "language", language != null ? language : "",
                    "timestamp", msg.getTimestamp(), "ack", true, "delivered", false));
        }
    }

    private void handleGroupCreate(JsonObject data) {
        String groupName = data.get("groupName").getAsString();
        String creator = data.get("creator").getAsString();
        String error = groupManager.createGroup(groupName, creator);
        if (error != null) {
            sendError(error);
            return;
        }
        Map<String, Object> resp = new HashMap<>();
        resp.put("groupName", groupName);
        resp.put("creator", creator);
        resp.put("members", List.of(creator));
        send(Protocol.GROUP_CREATE, resp);
    }

    private void handleGroupJoin(JsonObject data) {
        String groupName = data.get("groupName").getAsString();
        String username = data.get("username").getAsString();
        String error = groupManager.joinGroup(groupName, username);
        if (error != null) {
            sendError(error);
            return;
        }
        // 通知群内所有人
        groupManager.broadcastToGroup(groupName, Protocol.GROUP_MEMBER_JOIN,
                Map.of("groupName", groupName, "username", username), null);
    }

    private void handleGroupLeave(JsonObject data) {
        String groupName = data.get("groupName").getAsString();
        String username = data.get("username").getAsString();
        groupManager.leaveGroup(groupName, username);
        groupManager.broadcastToGroup(groupName, Protocol.GROUP_MEMBER_LEAVE,
                Map.of("groupName", groupName, "username", username), null);
    }

    private void handleGroupMsg(JsonObject data) {
        String groupName = data.get("groupName").getAsString();
        String from = data.get("from").getAsString();
        String content = data.get("content").getAsString();
        String contentType = data.has("contentType") ? data.get("contentType").getAsString() : "text";
        String language = data.has("language") ? data.get("language").getAsString() : null;

        Message msg = Message.groupMessage(groupName, from, content);
        msg.setContentType(contentType);
        msg.setLanguage(language);

        messageStore.addGroupMessage(groupName, msg);
        groupManager.broadcastToGroup(groupName, Protocol.GROUP_MSG, msg, null);
    }

    private void handleAIChat(JsonObject data) {
        String from = data.get("from").getAsString();
        String content = data.get("content").getAsString();
        String mode = data.has("mode") ? data.get("mode").getAsString() : "chat";

        // 发送"正在输入"提示
        send(Protocol.AI_RESPONSE, Map.of(
                "from", Constants.AI_USERNAME, "to", from,
                "content", "AI 正在思考中…", "contentType", "text",
                "timestamp", System.currentTimeMillis(), "mode", mode, "typing", true));

        // 异步调用 AI API
        AIService.sendAsync(from, content, mode, (responseContent, contentType) -> {
            Message aiMsg = Message.aiResponse(from, responseContent, contentType, mode);
            // 缓存 AI 消息
            messageStore.addPrivateMessage(Constants.AI_USERNAME, from, aiMsg);

            Map<String, Object> resp = new HashMap<>();
            resp.put("from", Constants.AI_USERNAME);
            resp.put("to", from);
            resp.put("content", responseContent);
            resp.put("contentType", contentType != null ? contentType : "text");
            resp.put("timestamp", aiMsg.getTimestamp());
            resp.put("mode", mode);
            resp.put("typing", false);
            send(Protocol.AI_RESPONSE, resp);
        });
    }

    private void handleHistory(JsonObject data) {
        String user1 = data.get("user1").getAsString();
        String user2 = data.has("user2") ? data.get("user2").getAsString() : null;
        String groupName = data.has("groupName") ? data.get("groupName").getAsString() : null;

        List<Message> history;
        if (groupName != null) {
            history = messageStore.getGroupHistory(groupName);
        } else if (user2 != null) {
            history = messageStore.getPrivateHistory(user1, user2);
        } else {
            history = List.of();
        }
        send(Protocol.HISTORY_RESPONSE, Map.of("messages", history != null ? history : List.of()));
    }

    private void handleSearchUser(JsonObject data) {
        String keyword = data.get("keyword").getAsString();
        List<User> users = userManager.searchUsers(keyword);
        List<Map<String, Object>> result = new ArrayList<>();
        for (User u : users) {
            Map<String, Object> ui = new HashMap<>();
            ui.put("username", u.getUsername());
            ui.put("nickname", u.getNickname());
            ui.put("techTags", u.getTechTags());
            ui.put("online", userManager.isOnline(u.getUsername()));
            result.add(ui);
        }
        send(Protocol.SEARCH_RESPONSE, Map.of("users", result));
    }

    private void handleUpdateProfile(JsonObject data) {
        String username = data.get("username").getAsString();
        String nickname = data.has("nickname") ? data.get("nickname").getAsString() : null;
        List<String> techTags = null;
        if (data.has("techTags")) {
            List<String> tags = new ArrayList<>();
            data.getAsJsonArray("techTags").forEach(t -> tags.add(t.getAsString()));
            techTags = tags;
        }
        String error = userManager.updateProfile(username, nickname, techTags);
        if (error != null) {
            sendError(error);
            return;
        }
        User u = userManager.getUser(username);
        Map<String, Object> profile = new HashMap<>();
        profile.put("username", username);
        profile.put("nickname", u.getNickname());
        profile.put("techTags", u.getTechTags());
        // 通知所有好友
        friendManager.broadcastToFriends(username, Protocol.PROFILE_UPDATED, profile);
    }

    /** 转发打字状态给私聊对方 */
    private void handleTyping(JsonObject data) {
        if (username == null) return;
        String to = data.get("to").getAsString();
        boolean typing = data.has("typing") && data.get("typing").getAsBoolean();
        ClientHandler target = userManager.getOnlineHandler(to);
        if (target != null) {
            target.send(Protocol.TYPING, Map.of(
                    "from", username, "to", to, "typing", typing));
        }
    }

    // ==================== 收发工具 ====================

    /**
     * 发送协议消息（线程安全）。
     */
    public synchronized void send(String type, Object data) {
        String line = Protocol.createMessage(type, data);
        writer.println(line);
        if (writer.checkError()) {
            System.err.println("[ClientHandler] 发送消息失败: " + username);
        }
    }

    /**
     * 发送错误消息。
     */
    public void sendError(String message) {
        send(Protocol.ERROR, Map.of("message", message));
    }

    /**
     * 踢掉连接（如重复登录时）。
     */
    public void kick(String reason) {
        sendError("您已被踢下线: " + reason);
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    // ==================== 清理 ====================

    private void disconnect() {
        if (username != null) {
            userManager.logout(username);
            friendManager.broadcastOnlineStatus(username, false);
            System.out.println("[ClientHandler] " + username + " 断开连接");
        }
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    public String getUsername() {
        return username;
    }
}
