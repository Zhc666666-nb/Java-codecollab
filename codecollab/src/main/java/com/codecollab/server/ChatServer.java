package com.codecollab.server;

import com.codecollab.common.Constants;

import java.io.IOException;
import java.net.BindException;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * 聊天服务器主入口
 * <p>
 * 启动后监听 8888 端口，为每个客户端连接创建一个 ClientHandler 线程。
 * 持有所有 Manager 实例作为共享状态。
 */
public class ChatServer {

    private final int port;
    private ServerSocket serverSocket;
    private volatile boolean running = true;

    // 共享管理器
    private final UserManager userManager;
    private final FriendManager friendManager;
    private final GroupManager groupManager;
    private final MessageStore messageStore;

    public ChatServer(int port) {
        this.port = port;
        this.userManager = new UserManager();
        this.friendManager = new FriendManager(userManager);
        this.groupManager = new GroupManager(userManager);
        this.messageStore = new MessageStore();
    }

    /**
     * 启动服务器
     */
    public void start() {
        // 加载持久化数据
        userManager.load();
        friendManager.load();
        groupManager.load();

        // 初始化默认技术频道
        initDefaultChannels();

        // 注册关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[ChatServer] 正在关闭...");
            running = false;
            cleanup();
            System.out.println("[ChatServer] 已关闭，数据已保存");
        }));

        try {
            serverSocket = new ServerSocket(port);
            System.out.println("========================================");
            System.out.println("  CodeCollab 服务器已启动");
            System.out.println("  端口: " + port);
            System.out.println("  用户数: " + userManager.getUserCount());
            System.out.println("  等待客户端连接...");
            System.out.println("========================================");

            while (running) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    if (!running) break;

                    System.out.println("[ChatServer] 新连接: " + clientSocket.getInetAddress().getHostAddress());
                    ClientHandler handler = new ClientHandler(
                            clientSocket, this, userManager, friendManager,
                            groupManager, messageStore);
                    handler.start();

                } catch (IOException e) {
                    if (running) {
                        System.err.println("[ChatServer] 接受连接失败: " + e.getMessage());
                    }
                }
            }
        } catch (BindException e) {
            System.err.println("[ChatServer] 端口 " + port + " 已被占用！请检查是否已有服务器在运行。");
        } catch (IOException e) {
            System.err.println("[ChatServer] 服务器异常: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 初始化默认技术频道（#java / #python / #algorithm）。
     * 如果已存在则不重复创建。
     */
    private void initDefaultChannels() {
        String[] channels = {"#java", "#python", "#algorithm"};
        for (String ch : channels) {
            if (groupManager.getGroup(ch) == null) {
                groupManager.createGroup(ch, "system");
                System.out.println("[ChatServer] 创建默认频道: " + ch);
            }
        }
    }

    private void cleanup() {
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("[ChatServer] 关闭 ServerSocket 失败: " + e.getMessage());
        }
        userManager.save();
        friendManager.save();
        groupManager.save();
    }

    public void shutdown() {
        running = false;
        cleanup();
    }

    // ==================== main ====================

    public static void main(String[] args) {
        int port = Constants.SERVER_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("无效的端口号: " + args[0] + "，使用默认端口 " + port);
            }
        }
        new ChatServer(port).start();
    }
}
