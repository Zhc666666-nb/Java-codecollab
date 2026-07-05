package com.codecollab.client;

import com.codecollab.common.Constants;
import com.codecollab.common.Protocol;
import com.google.gson.JsonObject;

import javafx.application.Platform;
import java.io.*;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * 聊天客户端
 * <p>
 * 管理 TCP 连接和消息收发。UI 层通过 listener 模式接收服务端消息。
 * <p>
 * 线程模型：
 * - 主线程（EDT）：UI 事件
 * - readerThread：读取服务端消息，通过 invokeLater 分发到 EDT
 */
public class ChatClient {

    private Socket socket;
    private PrintWriter writer;
    private BufferedReader reader;
    private Thread readerThread;
    private volatile boolean connected;
    private String username;

    /** 消息监听器列表（线程安全） */
    private final CopyOnWriteArrayList<Consumer<JsonObject>> listeners = new CopyOnWriteArrayList<>();

    /**
     * 连接到服务器。
     *
     * @param host 服务器地址
     * @param port 端口
     * @throws IOException 连接失败
     */
    public void connect(String host, int port) throws IOException {
        socket = new Socket(host, port);
        writer = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        connected = true;

        // 启动读线程
        readerThread = new Thread(this::readLoop, "ClientReader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    /**
     * 读循环（运行在 readerThread 中）。
     */
    private void readLoop() {
        try {
            String line;
            while (connected && (line = reader.readLine()) != null) {
                try {
                    JsonObject envelope = Protocol.parseLine(line);
                    // 切换到 JavaFX Application Thread 分发
                    Platform.runLater(() -> fireMessage(envelope));
                } catch (Exception e) {
                    System.err.println("[ChatClient] 消息解析失败: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            if (connected) {
                System.err.println("[ChatClient] 连接断开: " + e.getMessage());
                connected = false;
                Platform.runLater(() -> fireMessage(
                        errorEnvelope("与服务器断开连接")));
            }
        }
    }

    private JsonObject errorEnvelope(String msg) {
        JsonObject env = new JsonObject();
        env.addProperty("type", Protocol.ERROR);
        JsonObject data = new JsonObject();
        data.addProperty("message", msg);
        env.add("data", data);
        return env;
    }

    /**
     * 发送消息（线程安全）。
     */
    public synchronized void send(String type, Object data) {
        if (!connected || writer == null) return;
        String line = Protocol.createMessage(type, data);
        writer.println(line);
        if (writer.checkError()) {
            System.err.println("[ChatClient] 发送消息失败");
        }
    }

    /**
     * 断开连接。
     */
    public void disconnect() {
        connected = false;
        try {
            if (writer != null) writer.close();
            if (reader != null) reader.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {
        }
    }

    // ==================== 监听器 ====================

    public void addListener(Consumer<JsonObject> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<JsonObject> listener) {
        listeners.remove(listener);
    }

    private void fireMessage(JsonObject envelope) {
        for (Consumer<JsonObject> listener : listeners) {
            try {
                listener.accept(envelope);
            } catch (Exception e) {
                System.err.println("[ChatClient] 监听器异常: " + e.getMessage());
            }
        }
    }

    // ==================== 状态 ====================

    public boolean isConnected() { return connected; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

}
