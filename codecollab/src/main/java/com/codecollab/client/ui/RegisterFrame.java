package com.codecollab.client.ui;

import com.codecollab.client.ChatClient;
import com.codecollab.common.Protocol;
import com.google.gson.JsonObject;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.ConnectException;
import java.util.Map;

/**
 * 注册窗口
 */
public class RegisterFrame extends JFrame {

    private final ChatClient client;
    private final String host;
    private final String port;

    private JTextField usernameField;
    private JPasswordField passwordField;
    private JPasswordField confirmField;
    private JTextField nicknameField;
    private JButton registerButton;
    private JLabel statusLabel;

    private boolean tempConnection; // 是否为注册而临时连接

    public RegisterFrame(ChatClient client, String host, String port) {
        this.client = client;
        this.host = host;
        this.port = port;

        setTitle("CodeCollab — 注册");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setResizable(false);

        initUI();
        pack();
        setLocationRelativeTo(null);
    }

    private void initUI() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(25, 35, 25, 35));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 0, 5, 0);

        // 标题
        JLabel titleLabel = new JLabel("创建新账号", SwingConstants.CENTER);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        panel.add(titleLabel, gbc);

        gbc.gridwidth = 1;
        gbc.insets = new Insets(8, 0, 4, 5);

        // 用户名
        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(new JLabel("用户名 (3-20字符):"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(8, 5, 4, 0);
        usernameField = new JTextField(18);
        panel.add(usernameField, gbc);

        // 昵称
        gbc.gridx = 0; gbc.gridy = 2; gbc.insets = new Insets(4, 0, 4, 5);
        panel.add(new JLabel("昵称:"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(4, 5, 4, 0);
        nicknameField = new JTextField(18);
        panel.add(nicknameField, gbc);

        // 密码
        gbc.gridx = 0; gbc.gridy = 3; gbc.insets = new Insets(4, 0, 4, 5);
        panel.add(new JLabel("密码 (至少4位):"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(4, 5, 4, 0);
        passwordField = new JPasswordField(18);
        panel.add(passwordField, gbc);

        // 确认密码
        gbc.gridx = 0; gbc.gridy = 4; gbc.insets = new Insets(4, 0, 4, 5);
        panel.add(new JLabel("确认密码:"), gbc);
        gbc.gridx = 1; gbc.insets = new Insets(4, 5, 4, 0);
        confirmField = new JPasswordField(18);
        confirmField.addActionListener(e -> doRegister());
        panel.add(confirmField, gbc);

        // 按钮
        gbc.gridx = 0; gbc.gridy = 5; gbc.gridwidth = 2;
        gbc.insets = new Insets(20, 0, 4, 0);
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        registerButton = new JButton("注册");
        registerButton.addActionListener(e -> doRegister());
        btnPanel.add(registerButton);

        JButton backButton = new JButton("返回登录");
        backButton.addActionListener(e -> dispose());
        btnPanel.add(backButton);
        panel.add(btnPanel, gbc);

        // 状态
        gbc.gridy = 6;
        gbc.insets = new Insets(12, 0, 0, 0);
        statusLabel = new JLabel("", SwingConstants.CENTER);
        statusLabel.setForeground(Color.RED);
        statusLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        panel.add(statusLabel, gbc);

        add(panel);
        getRootPane().setDefaultButton(registerButton);
    }

    private void doRegister() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        String confirm = new String(confirmField.getPassword());
        String nickname = nicknameField.getText().trim();

        if (username.isEmpty() || password.isEmpty()) {
            statusLabel.setText("用户名和密码不能为空");
            return;
        }
        if (!password.equals(confirm)) {
            statusLabel.setText("两次密码不一致");
            return;
        }
        if (username.length() < 3 || username.length() > 20) {
            statusLabel.setText("用户名长度 3-20 个字符");
            return;
        }
        if (password.length() < 4) {
            statusLabel.setText("密码至少 4 位");
            return;
        }

        registerButton.setEnabled(false);
        statusLabel.setText("正在注册...");
        statusLabel.setForeground(Color.BLUE);

        new Thread(() -> {
            try {
                // 如果客户端还没连接，临时连接
                // 注册响应监听（必须在 connect 之前！）
                client.addListener(envelope -> {
                    String type = Protocol.getType(envelope);
                    if (Protocol.REGISTER_RESPONSE.equals(type)) {
                        JsonObject data = Protocol.getData(envelope);
                        boolean success = data.get("success").getAsBoolean();
                        SwingUtilities.invokeLater(() -> {
                            if (success) {
                                JOptionPane.showMessageDialog(this, "注册成功！请返回登录。");
                                dispose();
                            } else {
                                statusLabel.setText(data.get("message").getAsString());
                                statusLabel.setForeground(Color.RED);
                                registerButton.setEnabled(true);
                            }
                        });
                    }
                });

                if (!client.isConnected()) {
                    int portNum;
                    try {
                        portNum = Integer.parseInt(port.trim());
                    } catch (NumberFormatException e) {
                        portNum = com.codecollab.common.Constants.SERVER_PORT;
                    }
                    client.connect(host, portNum);
                    tempConnection = true;
                }

                client.send(Protocol.REGISTER, Map.of(
                        "username", username,
                        "password", password,
                        "nickname", nickname.isEmpty() ? username : nickname));

            } catch (ConnectException e) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("无法连接到服务器");
                    statusLabel.setForeground(Color.RED);
                    registerButton.setEnabled(true);
                });
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("连接失败: " + e.getMessage());
                    statusLabel.setForeground(Color.RED);
                    registerButton.setEnabled(true);
                });
            }
        }).start();
    }
}
