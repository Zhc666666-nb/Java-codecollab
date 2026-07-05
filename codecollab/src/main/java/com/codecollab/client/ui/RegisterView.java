package com.codecollab.client.ui;

import com.codecollab.client.ChatClient;
import com.codecollab.common.Constants;
import com.codecollab.common.Protocol;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.io.IOException;
import java.net.ConnectException;
import java.util.Map;

/**
 * 注册界面（JavaFX）。
 */
public class RegisterView extends VBox {

    private final ChatClient client;
    private final Runnable onBackToLogin;
    private final Runnable onRegisterSuccess;

    private TextField usernameField;
    private PasswordField passwordField;
    private PasswordField confirmField;
    private TextField nicknameField;
    private Button registerButton;
    private Label statusLabel;

    private final String host;
    private final String port;

    // ==================== 构造 ====================

    public RegisterView(ChatClient client,
                        Runnable onBackToLogin,
                        Runnable onRegisterSuccess) {
        this.client = client;
        this.onBackToLogin = onBackToLogin;
        this.onRegisterSuccess = onRegisterSuccess;
        this.host = Constants.DEFAULT_HOST;
        this.port = String.valueOf(Constants.SERVER_PORT);

        setAlignment(Pos.CENTER);
        setPadding(new Insets(25, 35, 25, 35));
        setSpacing(0);

        initUI();
    }

    // ==================== UI 构建 ====================

    private void initUI() {
        // —— 标题 ——
        Label titleLabel = new Label("创建新账号");
        titleLabel.setFont(Font.font("SansSerif", FontWeight.BOLD, 20));
        titleLabel.setMaxWidth(Double.MAX_VALUE);
        titleLabel.setAlignment(Pos.CENTER);
        VBox.setMargin(titleLabel, new Insets(0, 0, 20, 0));
        getChildren().add(titleLabel);

        // —— 表单 ——
        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.setAlignment(Pos.CENTER);
        form.setMaxWidth(360);

        int row = 0;

        // 用户名
        Label userLabel = new Label("用户名 (3-20字符):");
        userLabel.setFont(Font.font("SansSerif", 13));
        form.add(userLabel, 0, row);
        usernameField = new TextField();
        usernameField.setPrefWidth(200);
        form.add(usernameField, 1, row);
        row++;

        // 昵称
        Label nickLabel = new Label("昵称:");
        nickLabel.setFont(Font.font("SansSerif", 13));
        form.add(nickLabel, 0, row);
        nicknameField = new TextField();
        nicknameField.setPrefWidth(200);
        form.add(nicknameField, 1, row);
        row++;

        // 密码
        Label pwdLabel = new Label("密码 (至少4位):");
        pwdLabel.setFont(Font.font("SansSerif", 13));
        form.add(pwdLabel, 0, row);
        passwordField = new PasswordField();
        passwordField.setPrefWidth(200);
        form.add(passwordField, 1, row);
        row++;

        // 确认密码
        Label confirmLabel = new Label("确认密码:");
        confirmLabel.setFont(Font.font("SansSerif", 13));
        form.add(confirmLabel, 0, row);
        confirmField = new PasswordField();
        confirmField.setPrefWidth(200);
        confirmField.setOnAction(e -> doRegister());
        form.add(confirmField, 1, row);
        row++;

        // 按钮
        HBox btnBox = new HBox(12);
        btnBox.setAlignment(Pos.CENTER);
        registerButton = new Button("注册");
        registerButton.setDefaultButton(true);
        registerButton.setOnAction(e -> doRegister());
        registerButton.setPrefWidth(80);

        Button backButton = new Button("返回登录");
        backButton.setOnAction(e -> onBackToLogin.run());
        backButton.setPrefWidth(80);

        btnBox.getChildren().addAll(registerButton, backButton);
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

    // ==================== 注册逻辑 ====================

    private void doRegister() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        String confirm = confirmField.getText();
        String nickname = nicknameField.getText().trim();

        if (username.isEmpty() || password.isEmpty()) {
            setStatus("用户名和密码不能为空", "error");
            return;
        }
        if (!password.equals(confirm)) {
            setStatus("两次密码不一致", "error");
            return;
        }
        if (username.length() < 3 || username.length() > 20) {
            setStatus("用户名长度 3-20 个字符", "error");
            return;
        }
        if (password.length() < 4) {
            setStatus("密码至少 4 位", "error");
            return;
        }

        registerButton.setDisable(true);
        setStatus("正在注册...", "info");

        new Thread(() -> {
            try {
                // 注册响应监听（必须在 connect 之前注册！）
                client.addListener(envelope -> {
                    String type = Protocol.getType(envelope);
                    if (Protocol.REGISTER_RESPONSE.equals(type)) {
                        JsonObject data = Protocol.getData(envelope);
                        boolean success = data.get("success").getAsBoolean();
                        Platform.runLater(() -> {
                            if (success) {
                                Alert alert = new Alert(Alert.AlertType.INFORMATION, "注册成功！请返回登录。");
                                alert.setTitle("注册成功");
                                alert.setHeaderText(null);
                                alert.showAndWait();
                                onRegisterSuccess.run();
                            } else {
                                setStatus(data.get("message").getAsString(), "error");
                                registerButton.setDisable(false);
                            }
                        });
                    }
                });

                if (!client.isConnected()) {
                    int portNum;
                    try {
                        portNum = Integer.parseInt(port.trim());
                    } catch (NumberFormatException e) {
                        portNum = Constants.SERVER_PORT;
                    }
                    client.connect(host, portNum);
                }

                client.send(Protocol.REGISTER, Map.of(
                        "username", username,
                        "password", password,
                        "nickname", nickname.isEmpty() ? username : nickname));

            } catch (ConnectException e) {
                Platform.runLater(() -> {
                    setStatus("无法连接到服务器", "error");
                    registerButton.setDisable(false);
                });
            } catch (IOException e) {
                Platform.runLater(() -> {
                    setStatus("连接失败: " + e.getMessage(), "error");
                    registerButton.setDisable(false);
                });
            }
        }).start();
    }

    // ==================== UI 辅助 ====================

    private void setStatus(String text, String styleClass) {
        statusLabel.setText(text);
        statusLabel.getStyleClass().removeAll("status-error", "status-info");
        statusLabel.getStyleClass().add(styleClass);
    }
}
