package com.codecollab.client.ui;

import com.codecollab.client.ChatClient;
import com.codecollab.client.model.Message;
import com.codecollab.client.model.User;
import com.codecollab.common.Constants;
import com.codecollab.common.Protocol;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.io.IOException;
import java.net.ConnectException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 登录界面（JavaFX）。
 * <p>
 * 单 Scene 内完成登录，成功后通过回调通知 App 切换到主界面。
 */
public class LoginView extends VBox {

    private final ChatClient client;
    private final LoginSuccessCallback onSuccess;
    private final Runnable onSwitchToRegister;

    private TextField hostField;
    private TextField portField;
    private TextField usernameField;
    private PasswordField passwordField;
    private Button loginButton;
    private Button registerButton;
    private Label statusLabel;

    private final Consumer<JsonObject> loginListener;

    // ==================== 回调接口 ====================

    @FunctionalInterface
    public interface LoginSuccessCallback {
        void onSuccess(User user,
                       List<Map<String, Object>> friends,
                       List<Map<String, Object>> groups,
                       List<Message> pendingMessages);
    }

    // ==================== 构造 ====================

    public LoginView(ChatClient client,
                     LoginSuccessCallback onSuccess,
                     Runnable onSwitchToRegister) {
        this.client = client;
        this.onSuccess = onSuccess;
        this.onSwitchToRegister = onSwitchToRegister;

        setAlignment(Pos.CENTER);
        setPadding(new Insets(30, 40, 30, 40));
        setSpacing(0);

        initUI();

        // 注册登录响应监听器（必须在 connect 之前！）
        loginListener = envelope -> {
            String type = Protocol.getType(envelope);
            if (Protocol.LOGIN_RESPONSE.equals(type)) {
                JsonObject data = Protocol.getData(envelope);
                boolean success = data.get("success").getAsBoolean();
                if (success) {
                    onLoginSuccess(data);
                } else {
                    onLoginFailed(data.get("message").getAsString());
                }
            } else if (Protocol.ERROR.equals(type)) {
                JsonObject data = Protocol.getData(envelope);
                Platform.runLater(() -> {
                    setStatus("错误: " + data.get("message").getAsString(), "error");
                    setButtonsDisabled(false);
                });
            }
        };
    }

    // ==================== UI 构建 ====================

    private void initUI() {
        // —— 标题 ——
        Label titleLabel = new Label("CodeCollab");
        titleLabel.setFont(Font.font("SansSerif", FontWeight.BOLD, 26));
        titleLabel.setTextFill(Color.web("#3498db"));
        titleLabel.setMaxWidth(Double.MAX_VALUE);
        titleLabel.setAlignment(Pos.CENTER);
        getChildren().add(titleLabel);

        Label subtitle = new Label("面向程序员的轻量协作空间");
        subtitle.setFont(Font.font("SansSerif", 12));
        subtitle.setTextFill(Color.GRAY);
        subtitle.setMaxWidth(Double.MAX_VALUE);
        subtitle.setAlignment(Pos.CENTER);
        VBox.setMargin(subtitle, new Insets(0, 0, 20, 0));
        getChildren().add(subtitle);

        // —— 表单 ——
        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.setAlignment(Pos.CENTER);
        form.setMaxWidth(320);

        int row = 0;

        // 服务器地址
        Label hostLabel = new Label("服务器:");
        hostLabel.setFont(Font.font("SansSerif", 13));
        form.add(hostLabel, 0, row);
        hostField = new TextField(Constants.DEFAULT_HOST);
        hostField.setPrefWidth(200);
        form.add(hostField, 1, row);
        row++;

        // 端口
        Label portLabel = new Label("端口:");
        portLabel.setFont(Font.font("SansSerif", 13));
        form.add(portLabel, 0, row);
        portField = new TextField(String.valueOf(Constants.SERVER_PORT));
        portField.setPrefWidth(200);
        form.add(portField, 1, row);
        row++;

        // 分隔线
        Separator separator = new Separator();
        form.add(separator, 0, row, 2, 1);
        GridPane.setMargin(separator, new Insets(8, 0, 8, 0));
        row++;

        // 用户名
        Label userLabel = new Label("用户名:");
        userLabel.setFont(Font.font("SansSerif", 13));
        form.add(userLabel, 0, row);
        usernameField = new TextField();
        usernameField.setPrefWidth(200);
        form.add(usernameField, 1, row);
        row++;

        // 密码
        Label pwdLabel = new Label("密码:");
        pwdLabel.setFont(Font.font("SansSerif", 13));
        form.add(pwdLabel, 0, row);
        passwordField = new PasswordField();
        passwordField.setPrefWidth(200);
        passwordField.setOnAction(e -> doLogin());
        form.add(passwordField, 1, row);
        row++;

        // 按钮
        HBox btnBox = new HBox(12);
        btnBox.setAlignment(Pos.CENTER);
        loginButton = new Button("登录");
        loginButton.setDefaultButton(true);
        loginButton.setOnAction(e -> doLogin());
        loginButton.setPrefWidth(80);

        registerButton = new Button("注册");
        registerButton.setOnAction(e -> onSwitchToRegister.run());
        registerButton.setPrefWidth(80);

        btnBox.getChildren().addAll(loginButton, registerButton);
        form.add(btnBox, 0, row, 2, 1);
        GridPane.setMargin(btnBox, new Insets(14, 0, 0, 0));
        row++;

        // 状态
        statusLabel = new Label();
        statusLabel.setFont(Font.font("SansSerif", 12));
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setAlignment(Pos.CENTER);
        form.add(statusLabel, 0, row, 2, 1);
        GridPane.setMargin(statusLabel, new Insets(10, 0, 0, 0));
        row++;

        getChildren().add(form);
    }

    // ==================== 登录逻辑 ====================

    private void doLogin() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();

        if (username.isEmpty() || password.isEmpty()) {
            setStatus("请输入用户名和密码", "error");
            return;
        }

        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            setStatus("端口号无效", "error");
            return;
        }

        setButtonsDisabled(true);
        setStatus("正在连接...", "info");

        new Thread(() -> {
            try {
                client.addListener(loginListener);  // 必须在 connect 之前注册！
                client.connect(host, port);
                client.send(Protocol.LOGIN, Map.of("username", username, "password", password));
            } catch (ConnectException e) {
                Platform.runLater(() -> {
                    setStatus("无法连接到服务器，请确认服务器已启动", "error");
                    setButtonsDisabled(false);
                });
            } catch (IOException e) {
                Platform.runLater(() -> {
                    setStatus("连接失败: " + e.getMessage(), "error");
                    setButtonsDisabled(false);
                });
            }
        }).start();
    }

    // ==================== 响应处理 ====================

    private void onLoginSuccess(JsonObject data) {
        client.setUsername(data.getAsJsonObject("user").get("username").getAsString());

        // 解析 User
        User user = Protocol.gson().fromJson(data.getAsJsonObject("user"), User.class);

        // 解析好友列表
        List<Map<String, Object>> friends = new ArrayList<>();
        if (data.has("friends")) {
            JsonArray arr = data.getAsJsonArray("friends");
            for (int i = 0; i < arr.size(); i++) {
                JsonObject f = arr.get(i).getAsJsonObject();
                List<String> tags = new ArrayList<>();
                if (f.has("techTags")) {
                    f.getAsJsonArray("techTags").forEach(t -> tags.add(t.getAsString()));
                }
                friends.add(Map.of(
                        "username", f.get("username").getAsString(),
                        "nickname", f.has("nickname") ? f.get("nickname").getAsString() : "",
                        "online", f.has("online") ? f.get("online").getAsBoolean() : false,
                        "techTags", tags
                ));
            }
        }

        // 解析群组
        List<Map<String, Object>> groups = new ArrayList<>();
        if (data.has("groups")) {
            JsonArray arr = data.getAsJsonArray("groups");
            for (int i = 0; i < arr.size(); i++) {
                JsonObject g = arr.get(i).getAsJsonObject();
                groups.add(Map.of(
                        "name", g.get("name").getAsString(),
                        "creator", g.has("creator") ? g.get("creator").getAsString() : "",
                        "members", g.has("members") ? new ArrayList<>() : new ArrayList<>()
                ));
            }
        }

        // 解析离线消息
        List<Message> pendingMessages = new ArrayList<>();
        if (data.has("pendingMessages")) {
            JsonArray arr = data.getAsJsonArray("pendingMessages");
            for (int i = 0; i < arr.size(); i++) {
                Message m = Protocol.gson().fromJson(arr.get(i), Message.class);
                pendingMessages.add(m);
            }
        }

        final List<Map<String, Object>> finalFriends = friends;
        final List<Map<String, Object>> finalGroups = groups;
        final List<Message> finalPending = pendingMessages;

        Platform.runLater(() -> {
            client.removeListener(loginListener);
            onSuccess.onSuccess(user, finalFriends, finalGroups, finalPending);
        });
    }

    private void onLoginFailed(String message) {
        Platform.runLater(() -> {
            setStatus(message, "error");
            setButtonsDisabled(false);
        });
    }

    // ==================== UI 辅助 ====================

    private void setStatus(String text, String styleClass) {
        statusLabel.setText(text);
        statusLabel.getStyleClass().removeAll("status-error", "status-info");
        statusLabel.getStyleClass().add(styleClass);
    }

    private void setButtonsDisabled(boolean disabled) {
        loginButton.setDisable(disabled);
        registerButton.setDisable(disabled);
    }
}
