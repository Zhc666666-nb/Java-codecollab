package com.codecollab.client.ui;

import com.codecollab.client.ChatClient;
import com.codecollab.client.model.Message;
import com.codecollab.client.model.User;
import com.codecollab.common.Constants;
import com.codecollab.common.Protocol;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 主窗口 — 登录成功后的核心界面。
 * <p>
 * 左侧：AI 助手入口 + 好友列表 + 群组列表
 * 右侧：聊天 Tab 面板
 * <p>
 * 所有 UI 操作都在 EDT 执行（SwingUtilities.invokeLater）。
 */
public class MainFrame extends JFrame {

    private final ChatClient client;
    private final String username;
    private final User currentUser;

    // 好友数据模型
    private DefaultListModel<FriendItem> friendListModel;
    private JList<FriendItem> friendList;
    private final Map<String, FriendItem> friendMap = new ConcurrentHashMap<>();

    // 群组数据模型
    private DefaultListModel<String> groupListModel;
    private JList<String> groupList;

    // 聊天 Tab
    private JTabbedPane chatTabs;
    private final Map<String, ChatPanel> chatPanelMap = new ConcurrentHashMap<>();
    // 记录已接收消息 ID（去重）
    private final Set<String> receivedMsgIds = ConcurrentHashMap.newKeySet();

    // ==================== 构造 ====================

    public MainFrame(ChatClient client, User user,
                     List<Map<String, Object>> friends,
                     List<Map<String, Object>> groups) {
        this.client = client;
        this.username = user.getUsername();
        this.currentUser = user;

        setTitle("CodeCollab — " + user.getDisplayName());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 650);
        setMinimumSize(new Dimension(700, 450));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                client.send(Protocol.LOGOUT, Map.of("username", username));
                client.disconnect();
            }
        });

        initMenuBar();
        initUI(friends, groups);
        registerListener();

        setLocationRelativeTo(null);
    }

    // ==================== 菜单栏 ====================

    private void initMenuBar() {
        JMenuBar menuBar = new JMenuBar();

        JMenu contactMenu = new JMenu("联系人");
        JMenuItem addFriendItem = new JMenuItem("添加好友");
        addFriendItem.addActionListener(e -> showAddFriendDialog());
        contactMenu.add(addFriendItem);

        JMenuItem searchItem = new JMenuItem("搜索用户");
        searchItem.addActionListener(e -> showSearchDialog());
        contactMenu.add(searchItem);

        menuBar.add(contactMenu);

        JMenu groupMenu = new JMenu("群组");
        JMenuItem createGroupItem = new JMenuItem("创建群组");
        createGroupItem.addActionListener(e -> showCreateGroupDialog());
        groupMenu.add(createGroupItem);

        JMenuItem joinGroupItem = new JMenuItem("加入群组");
        joinGroupItem.addActionListener(e -> showJoinGroupDialog());
        groupMenu.add(joinGroupItem);

        menuBar.add(groupMenu);

        JMenu meMenu = new JMenu("我的");
        JMenuItem profileItem = new JMenuItem("修改资料");
        profileItem.addActionListener(e -> showProfileDialog());
        meMenu.add(profileItem);

        menuBar.add(meMenu);

        setJMenuBar(menuBar);
    }

    // ==================== 主界面布局 ====================

    private void initUI(List<Map<String, Object>> friends,
                        List<Map<String, Object>> groups) {
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(220);
        splitPane.setDividerSize(3);

        // —— 左侧面板 ——
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        // 用户信息
        JPanel userInfoPanel = new JPanel(new BorderLayout());
        userInfoPanel.setBorder(BorderFactory.createEmptyBorder(0, 5, 8, 5));
        JLabel userLabel = new JLabel(currentUser.getDisplayName());
        userLabel.setFont(new Font("SansSerif", Font.BOLD, 15));
        userInfoPanel.add(userLabel, BorderLayout.NORTH);
        String tags = currentUser.getTechTags() != null && !currentUser.getTechTags().isEmpty()
                ? String.join(" · ", currentUser.getTechTags()) : "暂无标签";
        JLabel tagLabel = new JLabel(tags);
        tagLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        tagLabel.setForeground(Color.GRAY);
        userInfoPanel.add(tagLabel, BorderLayout.CENTER);
        leftPanel.add(userInfoPanel, BorderLayout.NORTH);

        // TabbedPane：好友 + 群组
        JTabbedPane leftTabs = new JTabbedPane(JTabbedPane.TOP);

        // --- 好友列表 ---
        friendListModel = new DefaultListModel<>();

        // AI 助手（始终在最上面，独立渲染）
        FriendItem aiItem = new FriendItem(Constants.AI_USERNAME, Constants.AI_NICKNAME, true, List.of());
        friendListModel.addElement(aiItem);
        friendMap.put(Constants.AI_USERNAME, aiItem);

        for (Map<String, Object> f : friends) {
            String fname = (String) f.get("username");
            String fnick = (String) f.getOrDefault("nickname", fname);
            boolean online = (boolean) f.getOrDefault("online", false);
            @SuppressWarnings("unchecked")
            List<String> ttags = (List<String>) f.getOrDefault("techTags", List.of());
            FriendItem fi = new FriendItem(fname, fnick, online, ttags);
            friendListModel.addElement(fi);
            friendMap.put(fname, fi);
        }

        friendList = new JList<>(friendListModel);
        friendList.setCellRenderer(new FriendListRenderer());
        friendList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        friendList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    FriendItem fi = friendList.getSelectedValue();
                    if (fi != null) {
                        openChatTab(fi.username, fi.username.equals(Constants.AI_USERNAME) ? "ai" : "private");
                    }
                }
            }
        });
        // 右键菜单
        friendList.addMouseListener(new FriendMouseAdapter());

        JScrollPane friendScroll = new JScrollPane(friendList);
        leftTabs.addTab("好友", friendScroll);

        // --- 群组列表 ---
        groupListModel = new DefaultListModel<>();
        for (Map<String, Object> g : groups) {
            groupListModel.addElement((String) g.get("name"));
        }
        groupList = new JList<>(groupListModel);
        groupList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        groupList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    String gn = groupList.getSelectedValue();
                    if (gn != null) openChatTab(gn, "group");
                }
            }
        });

        JScrollPane groupScroll = new JScrollPane(groupList);
        leftTabs.addTab("群组", groupScroll);

        // --- 频道列表 ---
        DefaultListModel<String> channelListModel = new DefaultListModel<>();
        channelListModel.addElement("#java");
        channelListModel.addElement("#python");
        channelListModel.addElement("#algorithm");
        JList<String> channelList = new JList<>(channelListModel);
        channelList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        channelList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    String ch = channelList.getSelectedValue();
                    if (ch != null) {
                        // 自动加入频道
                        client.send(Protocol.GROUP_JOIN, Map.of("groupName", ch, "username", username));
                        if (!groupListModel.contains(ch)) groupListModel.addElement(ch);
                        openChatTab(ch, "group");
                    }
                }
            }
        });
        JScrollPane channelScroll = new JScrollPane(channelList);
        leftTabs.addTab("频道", channelScroll);

        leftPanel.add(leftTabs, BorderLayout.CENTER);
        splitPane.setLeftComponent(leftPanel);

        // —— 右侧聊天面板 ——
        chatTabs = new JTabbedPane(JTabbedPane.TOP);
        chatTabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        splitPane.setRightComponent(chatTabs);

        add(splitPane);
    }

    // ==================== 消息监听 ====================

    private void registerListener() {
        client.addListener(envelope -> {
            String type = Protocol.getType(envelope);
            JsonObject data = Protocol.getData(envelope);

            switch (type) {
                case Protocol.PRIVATE_MSG -> handlePrivateMsg(data);
                case Protocol.GROUP_MSG -> handleGroupMsg(data);
                case Protocol.AI_RESPONSE -> handleAIResponse(data);
                case Protocol.FRIEND_ONLINE -> handleFriendOnline(data);
                case Protocol.FRIEND_OFFLINE -> handleFriendOffline(data);
                case Protocol.FRIEND_ADDED -> handleFriendAdded(data);
                case Protocol.FRIEND_LIST_RESPONSE -> handleFriendListUpdate(data);
                case Protocol.GROUP_MEMBER_JOIN -> handleGroupMemberJoin(data);
                case Protocol.GROUP_MEMBER_LEAVE -> handleGroupMemberLeave(data);
                case Protocol.HISTORY_RESPONSE -> handleHistoryResponse(data);
                case Protocol.GROUP_CREATE -> handleGroupCreated(data);
                case Protocol.PROFILE_UPDATED -> handleProfileUpdated(data);
                case Protocol.ERROR -> handleError(data);
            }
        });
    }

    // ==================== 消息处理 ====================

    private void handlePrivateMsg(JsonObject data) {
        Message msg = Protocol.gson().fromJson(data, Message.class);
        if (!receivedMsgIds.add(msg.getId())) return; // 去重

        String other = msg.getFrom().equals(username) ? msg.getTo() : msg.getFrom();
        if (other == null) other = msg.getFrom();

        ChatPanel cp = openChatTab(other, "private");
        cp.appendMessage(msg);
    }

    private void handleGroupMsg(JsonObject data) {
        Message msg = Protocol.gson().fromJson(data, Message.class);
        if (!receivedMsgIds.add(msg.getId())) return;

        String gn = msg.getGroupName();
        ChatPanel cp = openChatTab(gn, "group");
        cp.appendMessage(msg);
    }

    private void handleAIResponse(JsonObject data) {
        // 跳过 "正在思考" 的 typing 消息
        if (data.has("typing") && data.get("typing").getAsBoolean()) {
            return;
        }
        Message msg = Protocol.gson().fromJson(data, Message.class);
        if (!receivedMsgIds.add(msg.getId())) return;

        ChatPanel cp = openChatTab(Constants.AI_USERNAME, "ai");
        cp.appendMessage(msg);
    }

    private void handleFriendOnline(JsonObject data) {
        String fname = data.get("username").getAsString();
        FriendItem fi = friendMap.get(fname);
        if (fi != null) {
            fi.online = true;
            friendList.repaint();
        }
    }

    private void handleFriendOffline(JsonObject data) {
        String fname = data.get("username").getAsString();
        FriendItem fi = friendMap.get(fname);
        if (fi != null) {
            fi.online = false;
            friendList.repaint();
        }
    }

    private void handleFriendAdded(JsonObject data) {
        String fname = data.get("username").getAsString();
        String fnick = data.has("nickname") ? data.get("nickname").getAsString() : fname;
        @SuppressWarnings("unchecked")
        List<String> ttags = new ArrayList<>();
        if (data.has("techTags")) {
            JsonArray arr = data.getAsJsonArray("techTags");
            arr.forEach(t -> ttags.add(t.getAsString()));
        }
        FriendItem fi = new FriendItem(fname, fnick, false, ttags);
        friendMap.put(fname, fi);
        friendListModel.addElement(fi);
        JOptionPane.showMessageDialog(this, fname + " 添加你为好友！");
    }

    private void handleFriendListUpdate(JsonObject data) {
        // 添加好友后的确认
        if (data.has("added")) {
            JsonObject added = data.getAsJsonObject("added");
            String fname = added.get("username").getAsString();
            String fnick = added.has("nickname") ? added.get("nickname").getAsString() : fname;
            boolean online = added.has("online") && added.get("online").getAsBoolean();
            @SuppressWarnings("unchecked")
            List<String> ttags = new ArrayList<>();
            if (added.has("techTags")) {
                JsonArray arr = added.getAsJsonArray("techTags");
                arr.forEach(t -> ttags.add(t.getAsString()));
            }
            FriendItem fi = new FriendItem(fname, fnick, online, ttags);
            friendMap.put(fname, fi);
            friendListModel.addElement(fi);
        }
        if (data.has("removed")) {
            String removed = data.get("removed").getAsString();
            friendMap.remove(removed);
            for (int i = 0; i < friendListModel.size(); i++) {
                if (friendListModel.get(i).username.equals(removed)) {
                    friendListModel.remove(i);
                    break;
                }
            }
        }
    }

    private void handleGroupMemberJoin(JsonObject data) {
        String gn = data.get("groupName").getAsString();
        String member = data.get("username").getAsString();
        ChatPanel cp = chatPanelMap.get(gn);
        if (cp != null) {
            cp.appendSystemMessage(member + " 加入了群聊");
        }
    }

    private void handleGroupMemberLeave(JsonObject data) {
        String gn = data.get("groupName").getAsString();
        String member = data.get("username").getAsString();
        ChatPanel cp = chatPanelMap.get(gn);
        if (cp != null) {
            cp.appendSystemMessage(member + " 退出了群聊");
        }
    }

    private void handleProfileUpdated(JsonObject data) {
        String uname = data.get("username").getAsString();
        FriendItem fi = friendMap.get(uname);
        if (fi != null && data.has("nickname")) {
            fi.nickname = data.get("nickname").getAsString();
            if (data.has("techTags")) {
                fi.techTags = new ArrayList<>();
                data.getAsJsonArray("techTags").forEach(t -> fi.techTags.add(t.getAsString()));
            }
            friendList.repaint();
        }
    }

    private void handleHistoryResponse(JsonObject data) {
        if (!data.has("messages")) return;
        JsonArray arr = data.getAsJsonArray("messages");
        if (arr.size() == 0) return;
        List<Message> history = new ArrayList<>();
        for (int i = 0; i < arr.size(); i++) {
            Message m = Protocol.gson().fromJson(arr.get(i), Message.class);
            if (receivedMsgIds.add(m.getId())) {
                history.add(m);
            }
        }
        // 根据第一条消息推断 chatId
        Message first = history.isEmpty() ? null : history.get(0);
        if (first == null) return;
        String chatId;
        if (first.getGroupName() != null && !first.getGroupName().isEmpty()) {
            chatId = first.getGroupName();
        } else if (first.getFrom().equals(username)) {
            chatId = first.getTo();
        } else {
            chatId = first.getFrom();
        }
        if (chatId == null) return;
        ChatPanel cp = chatPanelMap.get(chatId);
        if (cp != null) {
            cp.loadHistory(history);
        }
    }

    private void handleGroupCreated(JsonObject data) {
        String gn = data.get("groupName").getAsString();
        if (!groupListModel.contains(gn)) {
            groupListModel.addElement(gn);
        }
        JOptionPane.showMessageDialog(this, "群组 " + gn + " 创建成功！");
    }

    private void handleError(JsonObject data) {
        String msg = data.get("message").getAsString();
        JOptionPane.showMessageDialog(this, msg, "错误", JOptionPane.ERROR_MESSAGE);
    }

    // ==================== Tab 管理 ====================

    private ChatPanel openChatTab(String id, String type) {
        ChatPanel existing = chatPanelMap.get(id);
        if (existing != null) {
            // 已存在，切换到该 tab
            chatTabs.setSelectedComponent(existing);
            return existing;
        }

        ChatPanel cp = new ChatPanel(id, type, username);
        if ("ai".equals(type)) {
            cp.setSendCallback((chatId, content) -> {
                String mode = cp.getAiMode();
                if (mode == null || mode.isEmpty()) mode = "chat";
                // 本地立即回显
                Message echoMsg = new Message();
                echoMsg.setFrom(username);
                echoMsg.setTo("AI小助手");
                echoMsg.setContent(content);
                echoMsg.setContentType(content.contains("```") ? "code" : "text");
                echoMsg.setMode(mode);
                echoMsg.setTimestamp(System.currentTimeMillis());
                echoLocally(chatId, echoMsg);
                client.send(Protocol.AI_CHAT, Map.of(
                        "from", username, "content", content, "mode", mode, "contentType", "text"));
            });
        } else {
            cp.setSendCallback((chatId, content) -> sendChatMessage(chatId, content, type));
        }
        chatPanelMap.put(id, cp);
        chatTabs.addTab(tabTitle(id, type), cp);
        chatTabs.setSelectedComponent(cp);
        cp.focusInput();

        // 请求历史消息
        if ("private".equals(type)) {
            client.send(Protocol.HISTORY, Map.of("user1", username, "user2", id));
        } else if ("group".equals(type)) {
            client.send(Protocol.HISTORY, Map.of("user1", username, "groupName", id));
        } else if ("ai".equals(type)) {
            client.send(Protocol.HISTORY, Map.of("user1", username, "user2", Constants.AI_USERNAME));
        }

        return cp;
    }

    private String tabTitle(String id, String type) {
        return switch (type) {
            case "ai" -> "🤖 AI";
            case "group" -> "# " + id;
            default -> {
                FriendItem fi = friendMap.get(id);
                yield fi != null ? fi.nickname : id;
            }
        };
    }

    private void sendChatMessage(String chatId, String content, String type) {
        // 本地创建消息对象
        Message echoMsg = new Message();
        echoMsg.setFrom(username);
        echoMsg.setTimestamp(System.currentTimeMillis());
        echoMsg.setContent(content);
        echoMsg.setContentType(content.contains("```") ? "code" : "text");

        switch (type) {
            case "ai" -> {
                String mode = "chat";
                if (content.contains("@AI review") || content.toLowerCase().contains("review")) {
                    mode = "review";
                } else if (content.startsWith("/interview")) {
                    mode = "interview";
                }
                echoMsg.setMode(mode);
                echoMsg.setTo("AI小助手");
                // 本地立即显示
                echoLocally(chatId, echoMsg);
                client.send(Protocol.AI_CHAT, Map.of(
                        "from", username, "content", content, "mode", mode,
                        "contentType", "text"));
            }
            case "group" -> {
                echoMsg.setGroupName(chatId);
                echoLocally(chatId, echoMsg);
                client.send(Protocol.GROUP_MSG, Map.of(
                        "groupName", chatId, "from", username, "content", content,
                        "contentType", "text"));
            }
            default -> {
                echoMsg.setTo(chatId);
                echoLocally(chatId, echoMsg);
                client.send(Protocol.PRIVATE_MSG, Map.of(
                        "from", username, "to", chatId, "content", content,
                        "contentType", "text"));
            }
        }
    }

    /** 本地回显消息（避免等待服务器转发回来） */
    private void echoLocally(String chatId, Message msg) {
        receivedMsgIds.add(msg.getId());
        ChatPanel cp = chatPanelMap.get(chatId);
        if (cp != null) {
            cp.appendMessage(msg);
        }
    }

    // ==================== 对话框 ====================

    private void showAddFriendDialog() {
        String name = JOptionPane.showInputDialog(this, "输入要添加的好友用户名：", "添加好友", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.trim().isEmpty() && !name.trim().equals(username)) {
            client.send(Protocol.FRIEND_ADD, Map.of("from", username, "to", name.trim()));
        }
    }

    private void showSearchDialog() {
        String keyword = JOptionPane.showInputDialog(this, "输入搜索关键词：", "搜索用户", JOptionPane.PLAIN_MESSAGE);
        if (keyword != null && !keyword.trim().isEmpty()) {
            // 使用一次性监听器处理搜索结果
            final Object[] holder = new Object[1];
            java.util.function.Consumer<JsonObject> searchListener = envelope -> {
                if (Protocol.SEARCH_RESPONSE.equals(Protocol.getType(envelope))) {
                    holder[0] = Protocol.getData(envelope);
                    synchronized (holder) { holder.notifyAll(); }
                }
            };
            client.addListener(searchListener);
            client.send(Protocol.SEARCH_USER, Map.of("keyword", keyword.trim()));

            // 由于是异步的，这里简单处理：2秒后移除监听器
            new Thread(() -> {
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                client.removeListener(searchListener);
            }).start();
        }
    }

    private void showCreateGroupDialog() {
        String name = JOptionPane.showInputDialog(this, "输入群组名称：", "创建群组", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.trim().isEmpty()) {
            client.send(Protocol.GROUP_CREATE, Map.of("groupName", name.trim(), "creator", username));
            groupListModel.addElement(name.trim());
        }
    }

    private void showJoinGroupDialog() {
        String name = JOptionPane.showInputDialog(this, "输入要加入的群组名称：", "加入群组", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.trim().isEmpty()) {
            client.send(Protocol.GROUP_JOIN, Map.of("groupName", name.trim(), "username", username));
            if (!groupListModel.contains(name.trim())) {
                groupListModel.addElement(name.trim());
            }
        }
    }

    private void showProfileDialog() {
        JPanel panel = new JPanel(new GridLayout(3, 2, 5, 5));
        JTextField nickField = new JTextField(currentUser.getNickname());
        JTextField tagsField = new JTextField(currentUser.getTechTags() != null
                ? String.join(",", currentUser.getTechTags()) : "");
        panel.add(new JLabel("昵称:"));
        panel.add(nickField);
        panel.add(new JLabel("技术标签 (逗号分隔):"));
        panel.add(tagsField);

        int result = JOptionPane.showConfirmDialog(this, panel, "修改资料",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            String nick = nickField.getText().trim();
            String[] tagArr = tagsField.getText().trim().split(",");
            List<String> tagList = new ArrayList<>();
            for (String t : tagArr) {
                String trimmed = t.trim();
                if (!trimmed.isEmpty()) tagList.add(trimmed);
            }
            client.send(Protocol.UPDATE_PROFILE, Map.of(
                    "username", username, "nickname", nick, "techTags", tagList));
            if (!nick.isEmpty()) currentUser.setNickname(nick);
            currentUser.setTechTags(tagList);
            setTitle("CodeCollab — " + currentUser.getDisplayName());
        }
    }

    // ==================== 内部类 ====================

    /**
     * 好友列表项（可变，用于在线状态更新）。
     */
    public static class FriendItem {
        public String username;
        public String nickname;
        public boolean online;
        public List<String> techTags;

        public FriendItem(String username, String nickname, boolean online, List<String> techTags) {
            this.username = username;
            this.nickname = nickname;
            this.online = online;
            this.techTags = techTags;
        }

        @Override
        public String toString() {
            return (online ? "● " : "○ ") + nickname;
        }
    }

    /**
     * 好友列表渲染器。
     */
    private static class FriendListRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                                                       int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof FriendItem fi) {
                setText((fi.online ? "🟢 " : "⚪ ") + fi.nickname);
                if (Constants.AI_USERNAME.equals(fi.username)) {
                    setText("🤖 " + fi.nickname + " (AI)");
                    setForeground(new Color(46, 204, 113));
                } else if (!fi.online) {
                    setForeground(Color.GRAY);
                }
            }
            return this;
        }
    }

    /**
     * 好友列表右键菜单。
     */
    private class FriendMouseAdapter extends MouseAdapter {
        @Override
        public void mousePressed(MouseEvent e) {
            if (SwingUtilities.isRightMouseButton(e)) {
                int idx = friendList.locationToIndex(e.getPoint());
                friendList.setSelectedIndex(idx);
                FriendItem fi = friendList.getSelectedValue();
                if (fi != null && !fi.username.equals(Constants.AI_USERNAME)) {
                    JPopupMenu popup = new JPopupMenu();
                    JMenuItem deleteItem = new JMenuItem("删除好友");
                    deleteItem.addActionListener(ae -> {
                        client.send(Protocol.FRIEND_DELETE, Map.of("from", username, "to", fi.username));
                        friendMap.remove(fi.username);
                        friendListModel.removeElement(fi);
                    });
                    popup.add(deleteItem);
                    popup.show(friendList, e.getX(), e.getY());
                }
            }
        }
    }

    // ==================== 公开方法 ====================

    /** 外部调用来追加历史消息 */
    public void onHistoryLoaded(String chatId, List<Message> messages) {
        ChatPanel cp = chatPanelMap.get(chatId);
        if (cp != null) {
            cp.loadHistory(messages);
        }
    }

    /** 推送离线消息到对应的聊天面板 */
    public void deliverOfflineMessage(Message msg) {
        if (!receivedMsgIds.add(msg.getId())) return;
        String id;
        String type = "private";
        if (msg.getGroupName() != null && !msg.getGroupName().isEmpty()) {
            id = msg.getGroupName();
            type = "group";
        } else {
            id = msg.getFrom().equals(username) ? msg.getTo() : msg.getFrom();
        }
        ChatPanel cp = openChatTab(id, type);
        cp.appendMessage(msg);
    }
}
