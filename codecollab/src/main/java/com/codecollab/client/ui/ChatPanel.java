package com.codecollab.client.ui;

import com.codecollab.client.model.Message;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 统一聊天面板 — 私聊、群聊、AI 对话通用。
 * <p>
 * 支持文本消息 + 代码块语法高亮（RSyntaxTextArea）。
 */
public class ChatPanel extends JPanel {

    private final String chatId;
    private final String chatType;
    private final String myUsername;

    private JTextPane messagePane;
    private StyledDocument doc;
    private JTextArea inputArea;
    private JButton sendButton;

    private BiConsumer<String, String> sendCallback;
    private String aiMode = "chat"; // AI 对话模式：chat / review / interview

    // 样式
    private static final Color COLOR_MY_NAME = new Color(52, 152, 219);
    private static final Color COLOR_OTHER_NAME = new Color(231, 76, 60);
    private static final Color COLOR_AI_NAME = new Color(46, 204, 113);
    private static final Color COLOR_TIMESTAMP = Color.GRAY;
    private static final Color COLOR_SYSTEM = Color.GRAY;
    private static final Color COLOR_CODE_BG = new Color(43, 43, 43);
    private static final Font FONT_NAME = new Font("SansSerif", Font.BOLD, 13);
    private static final Font FONT_TIME = new Font("SansSerif", Font.PLAIN, 10);
    private static final Font FONT_CONTENT = new Font("SansSerif", Font.PLAIN, 14);

    /** 代码块正则：```language\n code \n``` */
    private static final Pattern CODE_BLOCK = Pattern.compile(
            "```([a-zA-Z0-9_+#-]*)\\s*\\n(.*?)```", Pattern.DOTALL);

    public ChatPanel(String chatId, String chatType, String myUsername) {
        this.chatId = chatId;
        this.chatType = chatType;
        this.myUsername = myUsername;

        setLayout(new BorderLayout());
        initMessageArea();
        initInputArea();
    }

    // ==================== 消息显示区 ====================

    private void initMessageArea() {
        messagePane = new JTextPane();
        messagePane.setEditable(false);
        doc = messagePane.getStyledDocument();

        addStyle("myName", COLOR_MY_NAME, FONT_NAME);
        addStyle("otherName", COLOR_OTHER_NAME, FONT_NAME);
        addStyle("aiName", COLOR_AI_NAME, FONT_NAME);
        addStyle("timestamp", COLOR_TIMESTAMP, FONT_TIME);
        addStyle("system", COLOR_SYSTEM, FONT_TIME);
        addStyle("content", Color.BLACK, FONT_CONTENT);

        JScrollPane scrollPane = new JScrollPane(messagePane);
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_ALWAYS);
        scrollPane.setPreferredSize(new Dimension(500, 350));
        add(scrollPane, BorderLayout.CENTER);
    }

    private void addStyle(String name, Color color, Font font) {
        Style style = messagePane.addStyle(name, null);
        StyleConstants.setForeground(style, color);
        StyleConstants.setFontFamily(style, font.getFamily());
        StyleConstants.setFontSize(style, font.getSize());
        StyleConstants.setBold(style, font.isBold());
    }

    // ==================== 输入区 ====================

    private void initInputArea() {
        JPanel inputPanel = new JPanel(new BorderLayout(5, 0));
        inputPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        inputArea = new JTextArea(3, 40);
        inputArea.setLineWrap(true);
        inputArea.setWrapStyleWord(true);
        inputArea.setFont(FONT_CONTENT);

        // Ctrl+Enter 发送
        inputArea.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.isControlDown() && e.getKeyCode() == KeyEvent.VK_ENTER) {
                    sendMessage();
                    e.consume();
                }
            }
        });

        JScrollPane inputScroll = new JScrollPane(inputArea);

        sendButton = new JButton("发送");
        sendButton.addActionListener(e -> sendMessage());

        // AI 模式选择器（仅 AI 聊天显示）
        if ("ai".equals(chatType)) {
            JPanel modeBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
            ButtonGroup group = new ButtonGroup();

            JToggleButton chatBtn = new JToggleButton("💬 对话");
            chatBtn.setSelected(true);
            chatBtn.setFont(new Font("SansSerif", Font.PLAIN, 11));
            chatBtn.addActionListener(e -> aiMode = "chat");
            group.add(chatBtn);

            JToggleButton reviewBtn = new JToggleButton("🔍 审查");
            reviewBtn.setFont(new Font("SansSerif", Font.PLAIN, 11));
            reviewBtn.addActionListener(e -> aiMode = "review");
            group.add(reviewBtn);

            JToggleButton interviewBtn = new JToggleButton("🎯 面试");
            interviewBtn.setFont(new Font("SansSerif", Font.PLAIN, 11));
            interviewBtn.addActionListener(e -> aiMode = "interview");
            group.add(interviewBtn);

            modeBar.add(chatBtn);
            modeBar.add(reviewBtn);
            modeBar.add(interviewBtn);

            JPanel southPanel = new JPanel(new BorderLayout(5, 0));
            southPanel.add(modeBar, BorderLayout.NORTH);

            JPanel inputRow = new JPanel(new BorderLayout(5, 0));
            inputRow.add(inputScroll, BorderLayout.CENTER);
            inputRow.add(sendButton, BorderLayout.EAST);
            southPanel.add(inputRow, BorderLayout.CENTER);

            add(southPanel, BorderLayout.SOUTH);
        } else {
            inputPanel.add(inputScroll, BorderLayout.CENTER);
            inputPanel.add(sendButton, BorderLayout.EAST);
            add(inputPanel, BorderLayout.SOUTH);
        }
    }

    // ==================== 发送 ====================

    private void sendMessage() {
        String content = inputArea.getText().trim();
        if (content.isEmpty()) return;

        // 检测是否有代码块，标记为 code 类型
        String contentType = content.contains("```") ? "code" : "text";
        String language = detectLanguage(content);

        if (sendCallback != null) {
            sendCallback.accept(chatId, content);
        }
        inputArea.setText("");
        inputArea.requestFocus();
    }

    private String detectLanguage(String content) {
        Matcher m = CODE_BLOCK.matcher(content);
        if (m.find()) {
            String lang = m.group(1).trim();
            return lang.isEmpty() ? "java" : lang;
        }
        return null;
    }

    public void setSendCallback(BiConsumer<String, String> callback) {
        this.sendCallback = callback;
    }

    // ==================== 消息显示 ====================

    public void appendMessage(Message msg) {
        SwingUtilities.invokeLater(() -> {
            try {
                boolean isFromMe = msg.getFrom().equals(myUsername);
                boolean isAI = "AI小助手".equals(msg.getFrom());

                // 时间戳 + 名字
                String time = new SimpleDateFormat("HH:mm").format(new Date(msg.getTimestamp()));
                doc.insertString(doc.getLength(), time + " ", doc.getStyle("timestamp"));

                String displayName = msg.getFrom();
                String nameStyle = isAI ? "aiName" : (isFromMe ? "myName" : "otherName");
                doc.insertString(doc.getLength(), displayName + "\n", doc.getStyle(nameStyle));

                // 消息内容
                if ("code".equals(msg.getContentType())) {
                    renderCodeBlock(msg.getContent(), msg.getLanguage());
                } else {
                    renderTextWithCodeBlocks(msg.getContent());
                }

                doc.insertString(doc.getLength(), "\n", doc.getStyle("content"));
                messagePane.setCaretPosition(doc.getLength());

            } catch (BadLocationException e) {
                System.err.println("[ChatPanel] 追加消息失败: " + e.getMessage());
            }
        });
    }

    /**
     * 渲染纯文本，但检测内嵌 ```代码块``` 并高亮。
     */
    private void renderTextWithCodeBlocks(String content) throws BadLocationException {
        Matcher m = CODE_BLOCK.matcher(content);
        int lastEnd = 0;

        while (m.find()) {
            // 代码块前的文本
            if (m.start() > lastEnd) {
                String before = content.substring(lastEnd, m.start());
                doc.insertString(doc.getLength(), before, doc.getStyle("content"));
            }

            // 代码块
            String lang = m.group(1).trim();
            String code = m.group(2);
            insertCodeComponent(lang.isEmpty() ? "java" : lang, code);

            lastEnd = m.end();
        }

        // 剩余文本
        if (lastEnd < content.length()) {
            String after = content.substring(lastEnd);
            doc.insertString(doc.getLength(), after, doc.getStyle("content"));
        }
    }

    /**
     * 整段内容作为代码块渲染。
     */
    private void renderCodeBlock(String code, String language) throws BadLocationException {
        insertCodeComponent(language != null ? language : "java", code);
    }

    /**
     * 插入一个 RSyntaxTextArea 代码块组件。
     */
    private void insertCodeComponent(String language, String code) {
        RSyntaxTextArea codeArea = new RSyntaxTextArea(15, 60);
        codeArea.setSyntaxEditingStyle(mapSyntaxStyle(language));
        codeArea.setCodeFoldingEnabled(true);
        codeArea.setEditable(false);
        codeArea.setText(code.trim());
        codeArea.setBackground(COLOR_CODE_BG);
        codeArea.setForeground(new Color(220, 220, 220));
        codeArea.setCaretColor(Color.WHITE);
        codeArea.setFont(new Font("Consolas", Font.PLAIN, 13));
        codeArea.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // 行号
        codeArea.setMargin(new Insets(0, 0, 0, 0));

        // 尝试加载暗色主题
        try {
            Theme theme = Theme.load(ChatPanel.class.getResourceAsStream(
                    "/org/fife/ui/rsyntaxtextarea/themes/dark.xml"));
            if (theme != null) {
                theme.apply(codeArea);
            }
        } catch (Exception ignored) {
            // 主题加载失败则使用默认配色
        }

        // 语言标签 + 复制按钮
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBackground(COLOR_CODE_BG);

        JLabel langLabel = new JLabel(" " + language + " ");
        langLabel.setFont(new Font("SansSerif", Font.BOLD, 10));
        langLabel.setForeground(new Color(150, 150, 150));
        langLabel.setBackground(COLOR_CODE_BG);
        langLabel.setOpaque(true);
        headerPanel.add(langLabel, BorderLayout.WEST);

        JButton copyBtn = new JButton("📋 复制");
        copyBtn.setFont(new Font("SansSerif", Font.PLAIN, 10));
        copyBtn.setForeground(new Color(180, 180, 180));
        copyBtn.setBackground(COLOR_CODE_BG);
        copyBtn.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        copyBtn.setFocusPainted(false);
        copyBtn.addActionListener(e -> {
            codeArea.selectAll();
            codeArea.copy();
            codeArea.select(0, 0);
            copyBtn.setText("✓ 已复制");
            Timer timer = new Timer(1500, ev -> copyBtn.setText("📋 复制"));
            timer.setRepeats(false);
            timer.start();
        });
        headerPanel.add(copyBtn, BorderLayout.EAST);

        JPanel codePanel = new JPanel(new BorderLayout());
        codePanel.setBackground(COLOR_CODE_BG);
        codePanel.setBorder(BorderFactory.createLineBorder(new Color(80, 80, 80), 1));
        codePanel.add(headerPanel, BorderLayout.NORTH);
        codePanel.add(codeArea, BorderLayout.CENTER);

        // 设置固定宽度
        int panelWidth = messagePane.getParent() != null
                ? messagePane.getParent().getWidth() - 40 : 500;
        codePanel.setPreferredSize(new Dimension(Math.max(panelWidth, 300),
                20 + Math.min(code.trim().split("\n").length, 20) * 20));

        // 插入到 JTextPane
        Style style = messagePane.addStyle("__code__", null);
        StyleConstants.setComponent(style, codePanel);
        try {
            doc.insertString(doc.getLength(), " ", style);
            doc.insertString(doc.getLength(), "\n", doc.getStyle("content"));
        } catch (BadLocationException e) {
            System.err.println("[ChatPanel] 插入代码块失败: " + e.getMessage());
        }
    }

    /**
     * 将语言名称映射到 RSyntaxTextArea 语法常量。
     */
    private String mapSyntaxStyle(String lang) {
        if (lang == null) return SyntaxConstants.SYNTAX_STYLE_NONE;
        return switch (lang.toLowerCase()) {
            case "java"       -> SyntaxConstants.SYNTAX_STYLE_JAVA;
            case "python", "py" -> SyntaxConstants.SYNTAX_STYLE_PYTHON;
            case "javascript", "js" -> SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT;
            case "typescript", "ts" -> SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT;
            case "c"           -> SyntaxConstants.SYNTAX_STYLE_C;
            case "cpp", "c++"  -> SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS;
            case "csharp", "c#", "cs" -> SyntaxConstants.SYNTAX_STYLE_CSHARP;
            case "go", "golang" -> SyntaxConstants.SYNTAX_STYLE_GO;
            case "kotlin", "kt" -> SyntaxConstants.SYNTAX_STYLE_KOTLIN;
            case "scala"       -> SyntaxConstants.SYNTAX_STYLE_SCALA;
            case "ruby", "rb"  -> SyntaxConstants.SYNTAX_STYLE_RUBY;
            case "php"         -> SyntaxConstants.SYNTAX_STYLE_PHP;
            case "sql"         -> SyntaxConstants.SYNTAX_STYLE_SQL;
            case "html"        -> SyntaxConstants.SYNTAX_STYLE_HTML;
            case "css"         -> SyntaxConstants.SYNTAX_STYLE_CSS;
            case "xml"         -> SyntaxConstants.SYNTAX_STYLE_XML;
            case "json"        -> SyntaxConstants.SYNTAX_STYLE_JSON;
            case "yaml", "yml" -> SyntaxConstants.SYNTAX_STYLE_YAML;
            case "bash", "sh", "shell" -> SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL;
            case "properties"  -> SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE;
            default            -> SyntaxConstants.SYNTAX_STYLE_NONE;
        };
    }

    // ==================== 系统消息 ====================

    public void appendSystemMessage(String text) {
        SwingUtilities.invokeLater(() -> {
            try {
                doc.insertString(doc.getLength(), "── " + text + " ──\n\n",
                        doc.getStyle("system"));
                messagePane.setCaretPosition(doc.getLength());
            } catch (BadLocationException e) {
                System.err.println("[ChatPanel] 系统消息失败: " + e.getMessage());
            }
        });
    }

    public void loadHistory(List<Message> messages) {
        SwingUtilities.invokeLater(() -> {
            try {
                doc.remove(0, doc.getLength());
            } catch (BadLocationException ignored) {}
            for (Message m : messages) {
                appendMessage(m);
            }
        });
    }

    public String getChatId() { return chatId; }
    public String getChatType() { return chatType; }
    public String getAiMode() { return aiMode; }

    public void focusInput() {
        inputArea.requestFocus();
    }
}
