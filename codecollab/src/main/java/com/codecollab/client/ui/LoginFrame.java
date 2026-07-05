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
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.ConnectException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 登录窗口
 */
public class LoginFrame extends JFrame {

    private final ChatClient client;
    private final Consumer<JsonObject> loginListener;

    private JTextField usernameField;
    private JPasswordField passwordField;
    private JTextField hostField;
    private JTextField portField;
    private JButton loginButton;
    private JButton registerButton;
    private JLabel statusLabel;

    public LoginFrame() {
        this.client = new ChatClient();

        setTitle("CodeCollab — 登录");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);

        // 窗口关闭时断开连接
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                client.disconnect();
            }
        });

        initUI();
        pack();
        setLocationRelativeTo(null);

        // 注册登录响应监听器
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
                statusLabel.setText("错误: " + data.get("message").getAsString());
                loginButton.setEnabled(true);
                registerButton.setEnabled(true);
            }
        };
    }

    private void initUI() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(30, 40, 30, 40));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(6, 0, 6, 0);

        // 标题
        JLabel titleLabel = new JLabel("CodeCollab", SwingConstants.CENTER);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
        titleLabel.setForeground(new Color(52, 152, 219));
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        panel.add(titleLabel, gbc);

        JLabel subtitle = new JLabel("面向程序员的轻量协作空间", SwingConstants.CENTER);
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        subtitle.setForeground(Color.GRAY);
        gbc.gridy = 1;
        panel.add(subtitle, gbc);

        gbc.gridwidth = 1;
        gbc.insets = new Insets(8, 0, 4, 5);

        // 服务器地址
        gbc.gridx = 0; gbc.gridy = 2;
        panel.add(new JLabel("服务器:"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(8, 5, 4, 0);
        hostField = new JTextField(Constants.DEFAULT_HOST, 15);
        panel.add(hostField, gbc);

        // 端口
        gbc.gridx = 0; gbc.gridy = 3; gbc.insets = new Insets(4, 0, 4, 5);
        panel.add(new JLabel("端口:"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(4, 5, 4, 0);
        portField = new JTextField(String.valueOf(Constants.SERVER_PORT), 15);
        panel.add(portField, gbc);

        // 分隔
        gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2;
        gbc.insets = new Insets(15, 0, 4, 0);
        JSeparator sep = new JSeparator();
        panel.add(sep, gbc);

        gbc.gridwidth = 1;
        gbc.insets = new Insets(8, 0, 4, 5);

        // 用户名
        gbc.gridx = 0; gbc.gridy = 5;
        panel.add(new JLabel("用户名:"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(8, 5, 4, 0);
        usernameField = new JTextField(15);
        panel.add(usernameField, gbc);

        // 密码
        gbc.gridx = 0; gbc.gridy = 6; gbc.insets = new Insets(4, 0, 4, 5);
        panel.add(new JLabel("密码:"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(4, 5, 4, 0);
        passwordField = new JPasswordField(15);
        passwordField.addActionListener(e -> doLogin());
        panel.add(passwordField, gbc);

        // 按钮
        gbc.gridx = 0; gbc.gridy = 7; gbc.gridwidth = 2;
        gbc.insets = new Insets(20, 0, 4, 0);
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        loginButton = new JButton("登录");
        loginButton.addActionListener(e -> doLogin());
        btnPanel.add(loginButton);

        registerButton = new JButton("注册");
        registerButton.addActionListener(e -> openRegister());
        btnPanel.add(registerButton);
        panel.add(btnPanel, gbc);

        // 状态
        gbc.gridy = 8;
        gbc.insets = new Insets(12, 0, 0, 0);
        statusLabel = new JLabel("", SwingConstants.CENTER);
        statusLabel.setForeground(Color.RED);
        statusLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        panel.add(statusLabel, gbc);

        add(panel);
        getRootPane().setDefaultButton(loginButton);
    }

    private void doLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (username.isEmpty() || password.isEmpty()) {
            statusLabel.setText("请输入用户名和密码");
            return;
        }

        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            statusLabel.setText("端口号无效");
            return;
        }

        loginButton.setEnabled(false);
        registerButton.setEnabled(false);
        statusLabel.setText("正在连接...");
        statusLabel.setForeground(Color.BLUE);

        new Thread(() -> {
            try {
                client.addListener(loginListener);  // 必须在 connect 之前注册！
                client.connect(host, port);
                client.send(Protocol.LOGIN, Map.of("username", username, "password", password));
            } catch (ConnectException e) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("无法连接到服务器，请确认服务器已启动");
                    statusLabel.setForeground(Color.RED);
                    loginButton.setEnabled(true);
                    registerButton.setEnabled(true);
                });
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("连接失败: " + e.getMessage());
                    statusLabel.setForeground(Color.RED);
                    loginButton.setEnabled(true);
                    registerButton.setEnabled(true);
                });
            }
        }).start();
    }

    private void onLoginSuccess(JsonObject data) {
        client.setUsername(data.getAsJsonObject("user").get("username").getAsString());

        // 解析 user（直接用 Gson，不要走 parseData）
        User user = Protocol.gson().fromJson(data.getAsJsonObject("user"), User.class);

        // 解析好友列表（含 techTags）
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

        // 处理离线消息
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

        SwingUtilities.invokeLater(() -> {
            // 移除登录监听器
            client.removeListener(loginListener);
            dispose();
            // 打开主窗口
            MainFrame mainFrame = new MainFrame(client, user, finalFriends, finalGroups);
            mainFrame.setVisible(true);
            // 推送离线消息
            for (Message m : finalPending) {
                mainFrame.deliverOfflineMessage(m);
            }
        });
    }

    private void onLoginFailed(String message) {
        statusLabel.setText(message);
        statusLabel.setForeground(Color.RED);
        loginButton.setEnabled(true);
        registerButton.setEnabled(true);
    }

    private void openRegister() {
        RegisterFrame registerFrame = new RegisterFrame(client, hostField.getText().trim(), portField.getText().trim());
        registerFrame.setVisible(true);
    }
}
