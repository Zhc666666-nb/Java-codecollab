package com.codecollab.client.ui;

import com.codecollab.client.ChatClient;
import com.codecollab.client.model.Message;
import com.codecollab.client.model.User;
import com.codecollab.common.Constants;
import com.codecollab.common.Protocol;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 主窗口（JavaFX）— 登录成功后的核心界面。
 * <p>
 * 布局：BorderPane
 * Top — MenuBar
 * Left — 用户信息 + TabPane（好友/群组/频道）
 * Center — TabPane（聊天面板）
 */
public class MainView extends BorderPane {

    private final ChatClient client;
    private final String username;
    private final User currentUser;

    // 好友数据
    // 用户信息
    private Label nameLabel;
    private Label tagLabel;

    private final ObservableList<FriendItem> friendListData;
    private ListView<FriendItem> friendListView;
    private final Map<String, FriendItem> friendMap = new ConcurrentHashMap<>();

    // 群组数据
    private final ObservableList<String> groupListData;
    private ListView<String> groupListView;

    // 频道数据
    private final ObservableList<String> channelListData;
    private ListView<String> channelListView;

    // 聊天 Tab
    private TabPane chatTabPane;
    private final Map<String, ChatView> chatPanelMap = new ConcurrentHashMap<>();
    private final Map<String, Tab> chatTabMap = new ConcurrentHashMap<>();
    private final Set<String> receivedMsgIds = ConcurrentHashMap.newKeySet();

    // 未读消息计数
    private final Map<String, Integer> unreadCounts = new ConcurrentHashMap<>();
    private String activeChatId;

    // ==================== 构造 ====================

    public MainView(ChatClient client, User user,
                    List<Map<String, Object>> friends,
                    List<Map<String, Object>> groups) {
        this.client = client;
        this.username = user.getUsername();
        this.currentUser = user;

        this.friendListData = FXCollections.observableArrayList();
        this.groupListData = FXCollections.observableArrayList();
        this.channelListData = FXCollections.observableArrayList();

        setPrefSize(960, 680);

        initMenuBar();
        initLeftPanel(friends, groups);
        initCenterPanel();

        // 注册消息监听器
        registerListener();
    }

    // ==================== 菜单栏 ====================

    private void initMenuBar() {
        MenuBar menuBar = new MenuBar();

        Menu contactMenu = new Menu("联系人");
        MenuItem addFriendItem = new MenuItem("添加好友");
        addFriendItem.setOnAction(e -> showAddFriendDialog());
        contactMenu.getItems().add(addFriendItem);

        MenuItem searchItem = new MenuItem("搜索用户");
        searchItem.setOnAction(e -> showSearchDialog());
        contactMenu.getItems().add(searchItem);

        menuBar.getMenus().add(contactMenu);

        Menu groupMenu = new Menu("群组");
        MenuItem createGroupItem = new MenuItem("创建群组");
        createGroupItem.setOnAction(e -> showCreateGroupDialog());
        groupMenu.getItems().add(createGroupItem);

        MenuItem joinGroupItem = new MenuItem("加入群组");
        joinGroupItem.setOnAction(e -> showJoinGroupDialog());
        groupMenu.getItems().add(joinGroupItem);

        menuBar.getMenus().add(groupMenu);

        Menu meMenu = new Menu("我的");
        MenuItem profileItem = new MenuItem("修改资料");
        profileItem.setOnAction(e -> showProfileDialog());
        meMenu.getItems().add(profileItem);

        menuBar.getMenus().add(meMenu);

        setTop(menuBar);
    }

    // ==================== 左侧面板 ====================

    private void initLeftPanel(List<Map<String, Object>> friends,
                               List<Map<String, Object>> groups) {
        VBox leftPanel = new VBox(0);
        leftPanel.setPrefWidth(220);
        leftPanel.setMinWidth(180);
        leftPanel.setStyle("-fx-background-color: #151528;");

        // —— 用户信息 ——
        VBox userInfo = new VBox(4);
        userInfo.setPadding(new Insets(12, 12, 10, 12));
        userInfo.setStyle("-fx-background-color: #1e1e32; -fx-border-color: #252540; -fx-border-width: 0 0 1 0;");

        // 头像占位
        Circle avatar = new Circle(18, Color.web("#3498db"));
        Label avatarLabel = new Label(currentUser.getDisplayName().substring(0, 1).toUpperCase());
        avatarLabel.setFont(Font.font("SansSerif", FontWeight.BOLD, 14));
        avatarLabel.setTextFill(Color.WHITE);
        StackPane avatarStack = new StackPane(avatar, avatarLabel);

        nameLabel = new Label(currentUser.getDisplayName());
        nameLabel.setFont(Font.font("SansSerif", FontWeight.BOLD, 15));

        String tags = currentUser.getTechTags() != null && !currentUser.getTechTags().isEmpty()
                ? String.join(" · ", currentUser.getTechTags()) : "暂无标签";
        tagLabel = new Label(tags);
        tagLabel.setFont(Font.font("SansSerif", 11));
        tagLabel.setTextFill(Color.GRAY);
        tagLabel.setWrapText(true);

        userInfo.getChildren().addAll(avatarStack, nameLabel, tagLabel);
        leftPanel.getChildren().add(userInfo);

        // —— TabPane（好友/群组/频道） ——
        TabPane leftTabPane = new TabPane();
        leftTabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        // -- 好友 Tab --
        friendListView = new ListView<>(friendListData);
        friendListView.setCellFactory(lv -> new FriendListCell());
        friendListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                FriendItem fi = friendListView.getSelectionModel().getSelectedItem();
                if (fi != null) {
                    openChatTab(fi.username,
                            fi.username.equals(Constants.AI_USERNAME) ? "ai" : "private");
                }
            }
        });
        // 右键菜单
        friendListView.setContextMenu(createFriendContextMenu());
        friendListView.setOnContextMenuRequested(e -> {
            FriendItem fi = friendListView.getSelectionModel().getSelectedItem();
            if (fi == null || fi.username.equals(Constants.AI_USERNAME)) {
                e.consume(); // AI 助手不显示删除菜单
            }
        });

        // 添加数据
        FriendItem aiItem = new FriendItem(Constants.AI_USERNAME, Constants.AI_NICKNAME, true, List.of());
        friendListData.add(aiItem);
        friendMap.put(Constants.AI_USERNAME, aiItem);

        for (Map<String, Object> f : friends) {
            String fname = (String) f.get("username");
            String fnick = (String) f.getOrDefault("nickname", fname);
            boolean online = (boolean) f.getOrDefault("online", false);
            @SuppressWarnings("unchecked")
            List<String> ttags = (List<String>) f.getOrDefault("techTags", List.of());
            FriendItem fi = new FriendItem(fname, fnick, online, ttags);
            friendListData.add(fi);
            friendMap.put(fname, fi);
        }

        Tab friendTab = new Tab("好友", friendListView);
        friendTab.setClosable(false);
        leftTabPane.getTabs().add(friendTab);

        // -- 群组 Tab --
        groupListView = new ListView<>(groupListData);
        for (Map<String, Object> g : groups) {
            groupListData.add((String) g.get("name"));
        }
        groupListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                String gn = groupListView.getSelectionModel().getSelectedItem();
                if (gn != null) openChatTab(gn, "group");
            }
        });

        Tab groupTab = new Tab("群组", groupListView);
        groupTab.setClosable(false);
        leftTabPane.getTabs().add(groupTab);

        // -- 频道 Tab --
        channelListData.addAll("#java", "#python", "#algorithm");
        channelListView = new ListView<>(channelListData);
        channelListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                String ch = channelListView.getSelectionModel().getSelectedItem();
                if (ch != null) {
                    client.send(Protocol.GROUP_JOIN, Map.of("groupName", ch, "username", username));
                    if (!groupListData.contains(ch)) groupListData.add(ch);
                    openChatTab(ch, "group");
                }
            }
        });

        Tab channelTab = new Tab("频道", channelListView);
        channelTab.setClosable(false);
        leftTabPane.getTabs().add(channelTab);

        VBox.setVgrow(leftTabPane, Priority.ALWAYS);
        leftPanel.getChildren().add(leftTabPane);

        setLeft(leftPanel);
    }

    // ==================== 右侧聊天面板 ====================

    private void initCenterPanel() {
        chatTabPane = new TabPane();
        chatTabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
        chatTabPane.setTabDragPolicy(TabPane.TabDragPolicy.REORDER);
        setCenter(chatTabPane);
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
                case Protocol.TYPING -> handleTyping(data);
                case Protocol.ERROR -> handleError(data);
            }
        });
    }

    // ==================== 消息处理 ====================

    private void handlePrivateMsg(JsonObject data) {
        Message msg = Protocol.gson().fromJson(data, Message.class);
        if (msg.getFrom().equals(username)) return;
        if (!receivedMsgIds.add(msg.getId())) return;

        String other = msg.getFrom().equals(username) ? msg.getTo() : msg.getFrom();
        if (other == null) other = msg.getFrom();

        ChatView cp = openChatTab(other, "private", false);
        cp.appendMessage(msg);
        cp.showTyping(false); // 收到消息时隐藏打字状态

        // 未读计数
        if (!other.equals(activeChatId)) {
            int count = unreadCounts.merge(other, 1, Integer::sum);
            System.out.println("[未读] " + other + " 未读数: " + count + " (当前活跃: " + activeChatId + ")");
            updateTabBadge(other);
        }
    }

    private void handleGroupMsg(JsonObject data) {
        Message msg = Protocol.gson().fromJson(data, Message.class);
        if (msg.getFrom().equals(username)) return;
        if (!receivedMsgIds.add(msg.getId())) return;

        String gn = msg.getGroupName();
        ChatView cp = openChatTab(gn, "group", false);
        cp.appendMessage(msg);
        cp.showTyping(false);

        // 未读计数
        if (!gn.equals(activeChatId)) {
            int count = unreadCounts.merge(gn, 1, Integer::sum);
            System.out.println("[未读] " + gn + " 未读数: " + count + " (当前活跃: " + activeChatId + ")");
            updateTabBadge(gn);
        }

        // @提及通知
        if (msg.getContent() != null && msg.getContent().contains("@" + username)) {
            System.out.println("[@提及] " + msg.getFrom() + " 在 " + gn + " @ 了你!");
            Platform.runLater(() -> {
                Alert alert = new Alert(Alert.AlertType.INFORMATION,
                        msg.getFrom() + " 在 " + gn + " 中 @ 了你:\n" + msg.getContent());
                alert.setTitle("提及通知");
                alert.setHeaderText(null);
                alert.show();
            });
        }
    }

    private void handleAIResponse(JsonObject data) {
        if (data.has("typing") && data.get("typing").getAsBoolean()) {
            return;
        }
        Message msg = Protocol.gson().fromJson(data, Message.class);
        if (!receivedMsgIds.add(msg.getId())) return;

        ChatView cp = openChatTab(Constants.AI_USERNAME, "ai", false);
        cp.appendMessage(msg);
    }

    private void handleFriendOnline(JsonObject data) {
        String fname = data.get("username").getAsString();
        FriendItem fi = friendMap.get(fname);
        if (fi != null) {
            Platform.runLater(() -> {
                fi.online = true;
                friendListView.refresh();
            });
        }
    }

    private void handleFriendOffline(JsonObject data) {
        String fname = data.get("username").getAsString();
        FriendItem fi = friendMap.get(fname);
        if (fi != null) {
            Platform.runLater(() -> {
                fi.online = false;
                friendListView.refresh();
            });
        }
    }

    private void handleFriendAdded(JsonObject data) {
        String fname = data.get("username").getAsString();
        String fnick = data.has("nickname") ? data.get("nickname").getAsString() : fname;
        List<String> ttags = new ArrayList<>();
        if (data.has("techTags")) {
            JsonArray arr = data.getAsJsonArray("techTags");
            arr.forEach(t -> ttags.add(t.getAsString()));
        }
        FriendItem fi = new FriendItem(fname, fnick, false, ttags);
        Platform.runLater(() -> {
            friendMap.put(fname, fi);
            friendListData.add(fi);
            Alert alert = new Alert(Alert.AlertType.INFORMATION, fname + " 添加你为好友！");
            alert.setTitle("好友通知");
            alert.setHeaderText(null);
            alert.show();
        });
    }

    private void handleFriendListUpdate(JsonObject data) {
        Platform.runLater(() -> {
            if (data.has("added")) {
                JsonObject added = data.getAsJsonObject("added");
                String fname = added.get("username").getAsString();
                String fnick = added.has("nickname") ? added.get("nickname").getAsString() : fname;
                boolean online = added.has("online") && added.get("online").getAsBoolean();
                List<String> ttags = new ArrayList<>();
                if (added.has("techTags")) {
                    JsonArray arr = added.getAsJsonArray("techTags");
                    arr.forEach(t -> ttags.add(t.getAsString()));
                }
                FriendItem fi = new FriendItem(fname, fnick, online, ttags);
                friendMap.put(fname, fi);
                friendListData.add(fi);
            }
            if (data.has("removed")) {
                String removed = data.get("removed").getAsString();
                friendMap.remove(removed);
                friendListData.removeIf(fi -> fi.username.equals(removed));
            }
        });
    }

    private void handleGroupMemberJoin(JsonObject data) {
        String gn = data.get("groupName").getAsString();
        String member = data.get("username").getAsString();
        ChatView cp = chatPanelMap.get(gn);
        if (cp != null) {
            cp.appendSystemMessage(member + " 加入了群聊");
        }
    }

    private void handleGroupMemberLeave(JsonObject data) {
        String gn = data.get("groupName").getAsString();
        String member = data.get("username").getAsString();
        ChatView cp = chatPanelMap.get(gn);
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
            Platform.runLater(() -> friendListView.refresh());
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
        ChatView cp = chatPanelMap.get(chatId);
        if (cp != null) {
            cp.loadHistory(history);
        }
    }

    private void handleGroupCreated(JsonObject data) {
        String gn = data.get("groupName").getAsString();
        Platform.runLater(() -> {
            if (!groupListData.contains(gn)) {
                groupListData.add(gn);
            }
            Alert alert = new Alert(Alert.AlertType.INFORMATION, "群组 " + gn + " 创建成功！");
            alert.setTitle("创建成功");
            alert.setHeaderText(null);
            alert.show();
        });
    }

    private void handleTyping(JsonObject data) {
        String from = data.get("from").getAsString();
        boolean typing = data.has("typing") && data.get("typing").getAsBoolean();
        System.out.println("[打字] 收到来自 " + from + " 的打字状态: " + typing);
        ChatView cp = chatPanelMap.get(from);
        if (cp != null) {
            cp.showTyping(typing);
        } else {
            System.out.println("[打字] 警告: 找不到 " + from + " 的聊天面板, chatPanelMap keys=" + chatPanelMap.keySet());
        }
    }

    private void handleError(JsonObject data) {
        String msg = data.get("message").getAsString();
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR, msg);
            alert.setTitle("错误");
            alert.setHeaderText(null);
            alert.show();
        });
    }

    // ==================== Tab 管理 ====================

    private ChatView openChatTab(String id, String type) {
        return openChatTab(id, type, true); // 默认切换
    }

    private ChatView openChatTab(String id, String type, boolean switchTo) {
        ChatView existing = chatPanelMap.get(id);
        if (existing != null) {
            if (switchTo) {
                Tab tab = chatTabMap.get(id);
                if (tab != null) {
                    chatTabPane.getSelectionModel().select(tab);
                }
                clearUnread(id);
            }
            return existing;
        }

        ChatView cp = new ChatView(id, type, username);

        if ("ai".equals(type)) {
            cp.setSendCallback((chatId, content) -> {
                String mode = cp.getAiMode();
                if (mode == null || mode.isEmpty()) mode = "chat";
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
            // 打字状态回调
            cp.setTypingCallback((chatId, active) -> {
                if (active && "private".equals(type)) {
                    client.send(Protocol.TYPING, Map.of(
                            "from", username, "to", chatId, "typing", true));
                }
            });
        }

        chatPanelMap.put(id, cp);

        String tabTitle = switch (type) {
            case "ai" -> "🤖 AI";
            case "group" -> "# " + id;
            default -> {
                FriendItem fi = friendMap.get(id);
                yield fi != null ? fi.nickname : id;
            }
        };

        Tab tab = new Tab(tabTitle, cp);
        tab.setClosable(true);
        tab.setOnClosed(e -> {
            chatPanelMap.remove(id);
            chatTabMap.remove(id);
            unreadCounts.remove(id);
        });

        // 选中时清除未读
        tab.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
            if (isSelected) {
                clearUnread(id);
            }
        });

        chatTabMap.put(id, tab);
        chatTabPane.getTabs().add(tab);
        chatTabPane.getSelectionModel().select(tab);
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

    private void clearUnread(String id) {
        activeChatId = id;
        unreadCounts.remove(id);
        updateTabBadge(id);
    }

    /** 更新 Tab 上的未读角标 */
    private void updateTabBadge(String id) {
        Platform.runLater(() -> {
            Tab tab = chatTabMap.get(id);
            if (tab == null) {
                System.out.println("[未读] 警告: 找不到 " + id + " 的Tab, chatTabMap keys=" + chatTabMap.keySet());
                return;
            }
            Integer count = unreadCounts.getOrDefault(id, 0);
            System.out.println("[未读] updateTabBadge " + id + " count=" + count);
            if (count > 0) {
                Label badge = new Label(count > 99 ? "99+" : String.valueOf(count));
                badge.setStyle("-fx-background-color: #e74c3c; -fx-text-fill: white;"
                        + " -fx-font-size: 10px; -fx-padding: 1 5 1 5;"
                        + " -fx-background-radius: 10; -fx-font-weight: bold;");
                tab.setGraphic(badge);
            } else {
                tab.setGraphic(null);
            }
        });
    }

    private void sendChatMessage(String chatId, String content, String type) {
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
                echoLocally(chatId, echoMsg);
                client.send(Protocol.AI_CHAT, Map.of(
                        "from", username, "content", content, "mode", mode, "contentType", "text"));
            }
            case "group" -> {
                echoMsg.setGroupName(chatId);
                echoLocally(chatId, echoMsg);
                client.send(Protocol.GROUP_MSG, Map.of(
                        "groupName", chatId, "from", username, "content", content, "contentType", "text"));
            }
            default -> {
                echoMsg.setTo(chatId);
                echoLocally(chatId, echoMsg);
                client.send(Protocol.PRIVATE_MSG, Map.of(
                        "from", username, "to", chatId, "content", content, "contentType", "text"));
            }
        }
    }

    private void echoLocally(String chatId, Message msg) {
        receivedMsgIds.add(msg.getId());
        ChatView cp = chatPanelMap.get(chatId);
        if (cp != null) {
            cp.appendMessage(msg);
        }
    }

    // ==================== 对话框 ====================

    private void showAddFriendDialog() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("添加好友");
        dialog.setHeaderText(null);
        dialog.setContentText("输入要添加的好友用户名：");
        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            if (!name.trim().isEmpty() && !name.trim().equals(username)) {
                client.send(Protocol.FRIEND_ADD, Map.of("from", username, "to", name.trim()));
            }
        });
    }

    private void showSearchDialog() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("搜索用户");
        dialog.setHeaderText(null);
        dialog.setContentText("输入搜索关键词：");
        Optional<String> result = dialog.showAndWait();
        result.ifPresent(keyword -> {
            if (!keyword.trim().isEmpty()) {
                client.addListener(new java.util.function.Consumer<JsonObject>() {
                    @Override
                    public void accept(JsonObject envelope) {
                        if (Protocol.SEARCH_RESPONSE.equals(Protocol.getType(envelope))) {
                            // 简单处理
                        }
                    }
                });
                client.send(Protocol.SEARCH_USER, Map.of("keyword", keyword.trim()));
            }
        });
    }

    private void showCreateGroupDialog() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("创建群组");
        dialog.setHeaderText(null);
        dialog.setContentText("输入群组名称：");
        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            if (!name.trim().isEmpty()) {
                client.send(Protocol.GROUP_CREATE, Map.of("groupName", name.trim(), "creator", username));
                groupListData.add(name.trim());
            }
        });
    }

    private void showJoinGroupDialog() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("加入群组");
        dialog.setHeaderText(null);
        dialog.setContentText("输入要加入的群组名称：");
        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            if (!name.trim().isEmpty()) {
                client.send(Protocol.GROUP_JOIN, Map.of("groupName", name.trim(), "username", username));
                if (!groupListData.contains(name.trim())) {
                    groupListData.add(name.trim());
                }
            }
        });
    }

    private void showProfileDialog() {
        Dialog<Pair> dialog = new Dialog<>();
        dialog.setTitle("修改资料");
        dialog.setHeaderText(null);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 20, 10, 20));

        TextField nickField = new TextField(currentUser.getNickname());
        TextField tagsField = new TextField(currentUser.getTechTags() != null
                ? String.join(",", currentUser.getTechTags()) : "");

        grid.add(new Label("昵称:"), 0, 0);
        grid.add(nickField, 1, 0);
        grid.add(new Label("技术标签 (逗号分隔):"), 0, 1);
        grid.add(tagsField, 1, 1);

        dialog.getDialogPane().setContent(grid);

        ButtonType okBtn = new ButtonType("确定", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okBtn, ButtonType.CANCEL);

        dialog.setResultConverter(btn -> {
            if (btn == okBtn) {
                return new Pair(nickField.getText().trim(), tagsField.getText().trim());
            }
            return null;
        });

        Optional<Pair> result = dialog.showAndWait();
        result.ifPresent(p -> {
            String nick = p.nick;
            String[] tagArr = p.tags.split(",");
            List<String> tagList = new ArrayList<>();
            for (String t : tagArr) {
                String trimmed = t.trim();
                if (!trimmed.isEmpty()) tagList.add(trimmed);
            }
            client.send(Protocol.UPDATE_PROFILE, Map.of(
                    "username", username, "nickname", nick, "techTags", tagList));
            if (!nick.isEmpty()) currentUser.setNickname(nick);
            currentUser.setTechTags(tagList);
            // 更新 UI
            nameLabel.setText(currentUser.getDisplayName());
            tagLabel.setText(tagList.isEmpty() ? "暂无标签" : String.join(" · ", tagList));
        });
    }

    // ==================== 右键菜单 ====================

    private ContextMenu createFriendContextMenu() {
        ContextMenu menu = new ContextMenu();
        MenuItem deleteItem = new MenuItem("删除好友");
        deleteItem.setOnAction(e -> {
            FriendItem fi = friendListView.getSelectionModel().getSelectedItem();
            if (fi != null && !fi.username.equals(Constants.AI_USERNAME)) {
                client.send(Protocol.FRIEND_DELETE, Map.of("from", username, "to", fi.username));
                friendMap.remove(fi.username);
                friendListData.remove(fi);
            }
        });
        menu.getItems().add(deleteItem);
        return menu;
    }

    // ==================== 公开方法 ====================

    /** 推送离线消息到对应的聊天面板 */
    public void deliverOfflineMessage(Message msg) {
        Platform.runLater(() -> {
            if (!receivedMsgIds.add(msg.getId())) return;
            String id;
            String type = "private";
            if (msg.getGroupName() != null && !msg.getGroupName().isEmpty()) {
                id = msg.getGroupName();
                type = "group";
            } else {
                id = msg.getFrom().equals(username) ? msg.getTo() : msg.getFrom();
            }
            ChatView cp = openChatTab(id, type, false);
            cp.appendMessage(msg);
        });
    }

    // ==================== 内部类 ====================

    /** 好友列表项 */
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

    /** 好友列表渲染器 */
    private static class FriendListCell extends ListCell<FriendItem> {
        @Override
        protected void updateItem(FriendItem item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
            } else {
                if (Constants.AI_USERNAME.equals(item.username)) {
                    setText("🤖 " + item.nickname + " (AI)");
                    setTextFill(Color.web("#2ecc71"));
                } else if (item.online) {
                    setText("🟢 " + item.nickname);
                    setTextFill(Color.BLACK);
                } else {
                    setText("⚪ " + item.nickname);
                    setTextFill(Color.GRAY);
                }
                setFont(Font.font("SansSerif", 13));
            }
        }
    }

    /** 简单的键值对 */
    private record Pair(String nick, String tags) {}
}
