package com.codecollab.client.ui;

import com.codecollab.client.model.Message;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 统一聊天面板（JavaFX）— 私聊、群聊、AI 对话通用。
 * <p>
 * 使用 VBox 布局：消息区自动扩展填满空间，输入区固定在底部。
 */
public class ChatView extends VBox {

    private final String chatId;
    private final String chatType;
    private final String myUsername;

    // 消息显示
    private VBox messageContainer;
    private ScrollPane scrollPane;

    // 输入区
    private TextArea inputArea;
    private Button sendButton;

    // AI 模式
    private String aiMode = "chat";
    private ToggleButton chatBtn;
    private ToggleButton reviewBtn;
    private ToggleButton interviewBtn;

    // 打字状态
    private Label typingLabel;
    private long lastTypingSent;
    private java.util.function.BiConsumer<String, Boolean> typingCallback;

    private BiConsumer<String, String> sendCallback;

    // 样式常量
    // 深海蓝配色方案
    private static final Color COLOR_MY_NAME = Color.web("#3498db");
    private static final Color COLOR_OTHER_NAME = Color.web("#e74c3c");
    private static final Color COLOR_AI_NAME = Color.web("#2ecc71");
    private static final Color COLOR_TIMESTAMP = Color.web("#8a8aaa");
    private static final Color COLOR_SYSTEM = Color.web("#6a6a8a");
    private static final Color COLOR_CODE_BG = Color.web("#0d0d1a");
    private static final Color COLOR_CARD_BG = Color.web("#252540");
    private static final Color COLOR_CARD_BORDER = Color.web("#35355a");
    private static final Color COLOR_MAIN_BG = Color.web("#1a1a2e");
    private static final Color COLOR_TEXT = Color.web("#e0e0e0");
    private static final Font FONT_NAME = Font.font("SansSerif", FontWeight.BOLD, 13);
    private static final Font FONT_TIME = Font.font("SansSerif", 10);
    private static final Font FONT_CONTENT = Font.font("SansSerif", 14);
    private static final Font FONT_CODE = Font.font("Consolas", 13);

    /** 代码块正则：```language\n code \n``` */
    private static final Pattern CODE_BLOCK = Pattern.compile(
            "```([a-zA-Z0-9_+#-]*)\\s*\\n(.*?)```", Pattern.DOTALL);

    /** @提及正则 */
    private static final Pattern MENTION_PATTERN = Pattern.compile("@(\\w+)");

    // ==================== 构造 ====================

    public ChatView(String chatId, String chatType, String myUsername) {
        this.chatId = chatId;
        this.chatType = chatType;
        this.myUsername = myUsername;

        setFillWidth(true);

        initMessageArea();
        initInputArea();

        // Ctrl+Enter 发送
        inputArea.setOnKeyPressed(e -> {
            if (new KeyCodeCombination(KeyCode.ENTER, KeyCombination.CONTROL_DOWN).match(e)) {
                sendMessage();
                e.consume();
            }
        });

        // 打字状态监听（防抖：2秒发一次）
        inputArea.setOnKeyTyped(e -> {
            long now = System.currentTimeMillis();
            if (now - lastTypingSent > 2000) {
                lastTypingSent = now;
                if (typingCallback != null) {
                    System.out.println("[打字] 发送打字状态: " + chatId + " typing=true");
                    typingCallback.accept(chatId, true);
                } else {
                    System.out.println("[打字] typingCallback 为 null, chatId=" + chatId + " type=" + chatType);
                }
            }
        });
    }

    // ==================== 消息显示区 ====================

    private void initMessageArea() {
        messageContainer = new VBox(6);
        messageContainer.setPadding(new Insets(8, 10, 8, 10));

        scrollPane = new ScrollPane(messageContainer);
        scrollPane.setFitToWidth(true);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setStyle("-fx-background-color: " + toHex(COLOR_MAIN_BG) + ";");

        // 消息区自动扩展填满剩余空间
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        getChildren().add(scrollPane);
    }

    // ==================== 输入区 ====================

    private void initInputArea() {
        // 打字状态标签
        typingLabel = new Label();
        typingLabel.setFont(Font.font("SansSerif", 11));
        typingLabel.setTextFill(COLOR_AI_NAME);
        typingLabel.setPadding(new Insets(0, 6, 2, 6));
        typingLabel.setVisible(false);
        typingLabel.setManaged(false);

        inputArea = new TextArea();
        inputArea.setPrefRowCount(3);
        inputArea.setWrapText(true);
        inputArea.setFont(FONT_CONTENT);
        inputArea.setPromptText("输入消息... Ctrl+Enter 发送");
        inputArea.setMinHeight(60);

        sendButton = new Button("发送");
        sendButton.setOnAction(e -> sendMessage());
        sendButton.setPrefWidth(70);
        sendButton.setMinHeight(30);

        if ("ai".equals(chatType)) {
            HBox modeBar = new HBox(6);
            modeBar.setAlignment(Pos.CENTER_LEFT);
            modeBar.setPadding(new Insets(2, 0, 2, 0));

            ToggleGroup group = new ToggleGroup();

            chatBtn = new ToggleButton("💬 对话");
            chatBtn.setFont(Font.font("SansSerif", 11));
            chatBtn.setSelected(true);
            chatBtn.setToggleGroup(group);
            chatBtn.setOnAction(e -> aiMode = "chat");

            reviewBtn = new ToggleButton("🔍 审查");
            reviewBtn.setFont(Font.font("SansSerif", 11));
            reviewBtn.setToggleGroup(group);
            reviewBtn.setOnAction(e -> aiMode = "review");

            interviewBtn = new ToggleButton("🎯 面试");
            interviewBtn.setFont(Font.font("SansSerif", 11));
            interviewBtn.setToggleGroup(group);
            interviewBtn.setOnAction(e -> aiMode = "interview");

            modeBar.getChildren().addAll(chatBtn, reviewBtn, interviewBtn);

            HBox inputRow = new HBox(8);
            inputRow.setAlignment(Pos.CENTER_RIGHT);
            HBox.setHgrow(inputArea, Priority.ALWAYS);
            inputRow.getChildren().addAll(inputArea, sendButton);

            VBox bottomPanel = new VBox(4);
            bottomPanel.setPadding(new Insets(6, 6, 6, 6));
            bottomPanel.getChildren().addAll(typingLabel, modeBar, inputRow);

            getChildren().add(bottomPanel);
        } else {
            HBox inputRow = new HBox(8);
            inputRow.setAlignment(Pos.CENTER_RIGHT);
            inputRow.setPadding(new Insets(0, 6, 6, 6));
            HBox.setHgrow(inputArea, Priority.ALWAYS);
            inputRow.getChildren().addAll(inputArea, sendButton);
            inputRow.setMinHeight(70);

            // 打字状态 + 输入行
            VBox bottomWrap = new VBox(2);
            bottomWrap.setPadding(new Insets(2, 0, 0, 0));
            bottomWrap.getChildren().addAll(typingLabel, inputRow);

            getChildren().add(bottomWrap);
        }
    }

    // ==================== 发送 ====================

    private void sendMessage() {
        String content = inputArea.getText().trim();
        if (content.isEmpty()) return;

        if (sendCallback != null) {
            sendCallback.accept(chatId, content);
        }
        inputArea.setText("");
        inputArea.requestFocus();
    }

    public void setSendCallback(BiConsumer<String, String> callback) {
        this.sendCallback = callback;
    }

    public void setTypingCallback(java.util.function.BiConsumer<String, Boolean> callback) {
        this.typingCallback = callback;
    }

    /** 显示/隐藏"对方正在输入…"，3秒自动隐藏 */
    public void showTyping(boolean show) {
        Platform.runLater(() -> {
            if (show) {
                System.out.println("[打字] " + chatId + " 对方正在输入…");
                typingLabel.setText("对方正在输入…");
                typingLabel.setVisible(true);
                typingLabel.setManaged(true);
                // 3秒后自动隐藏
                new Thread(() -> {
                    try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
                    Platform.runLater(() -> {
                        typingLabel.setVisible(false);
                        typingLabel.setManaged(false);
                    });
                }).start();
            } else {
                typingLabel.setVisible(false);
                typingLabel.setManaged(false);
            }
        });
    }

    // ==================== 消息显示 ====================

    /**
     * 追加一条消息到聊天面板。
     */
    public void appendMessage(Message msg) {
        Platform.runLater(() -> {
            boolean isFromMe = msg.getFrom().equals(myUsername);
            boolean isAI = "AI小助手".equals(msg.getFrom());

            String time = new SimpleDateFormat("HH:mm").format(new Date(msg.getTimestamp()));

            Color nameColor = isAI ? COLOR_AI_NAME : (isFromMe ? COLOR_MY_NAME : COLOR_OTHER_NAME);

            // 构建消息卡片
            VBox card = new VBox(2);
            card.setPadding(new Insets(4, 6, 4, 6));

            // @提及高亮：如果消息@了当前用户，卡片加蓝色左边框
            boolean mentioned = !isFromMe && msg.getContent() != null
                    && msg.getContent().contains("@" + myUsername);
            if (mentioned) {
                card.setStyle("-fx-background-color: " + toHex(COLOR_CARD_BG) + "; -fx-background-radius: 6;"
                        + " -fx-border-color: #3498db; -fx-border-radius: 6; -fx-border-width: 0 0 0 3;");
            } else {
                card.setStyle("-fx-background-color: " + toHex(COLOR_CARD_BG) + "; -fx-background-radius: 6;"
                        + " -fx-border-color: " + toHex(COLOR_CARD_BORDER) + "; -fx-border-radius: 6; -fx-border-width: 0 0 1 0;");
            }

            // 头部：时间 + 名字
            Text timeText = new Text(time + "  ");
            timeText.setFont(FONT_TIME);
            timeText.setFill(COLOR_TIMESTAMP);

            Text nameText = new Text(msg.getFrom());
            nameText.setFont(FONT_NAME);
            nameText.setFill(nameColor);

            TextFlow header = new TextFlow(timeText, nameText);
            card.getChildren().add(header);

            // 内容
            if ("code".equals(msg.getContentType())) {
                card.getChildren().add(buildCodeBlock(
                        msg.getLanguage() != null ? msg.getLanguage() : "java",
                        msg.getContent()));
            } else {
                renderMessageContent(card, msg.getContent());
            }

            messageContainer.getChildren().add(card);
        });
    }

    private void renderMessageContent(VBox card, String content) {
        Matcher m = CODE_BLOCK.matcher(content);
        int lastEnd = 0;

        while (m.find()) {
            if (m.start() > lastEnd) {
                String before = content.substring(lastEnd, m.start());
                card.getChildren().add(buildContentText(before));
            }

            String lang = m.group(1).trim();
            String code = m.group(2);
            card.getChildren().add(buildCodeBlock(lang.isEmpty() ? "java" : lang, code));

            lastEnd = m.end();
        }

        if (lastEnd < content.length()) {
            String after = content.substring(lastEnd);
            card.getChildren().add(buildContentText(after));
        }
    }

    /**
     * 创建文本内容节点，@提及高亮。
     */
    private TextFlow buildContentText(String text) {
        TextFlow flow = new TextFlow();
        Matcher mentionMatcher = MENTION_PATTERN.matcher(text);
        int lastIdx = 0;

        while (mentionMatcher.find()) {
            if (mentionMatcher.start() > lastIdx) {
                Text t = new Text(text.substring(lastIdx, mentionMatcher.start()));
                t.setFont(FONT_CONTENT);
                t.setFill(COLOR_TEXT);
                flow.getChildren().add(t);
            }
            Text mention = new Text(mentionMatcher.group());
            mention.setFont(FONT_CONTENT);
            // 如果是@自己，用黄色；否则用蓝色
            if (mentionMatcher.group(1).equals(myUsername)) {
                mention.setFill(Color.web("#f1c40f"));
                mention.setStyle("-fx-font-weight: bold;");
            } else {
                mention.setFill(Color.web("#5dade2"));
            }
            flow.getChildren().add(mention);
            lastIdx = mentionMatcher.end();
        }

        if (lastIdx < text.length()) {
            Text t = new Text(text.substring(lastIdx));
            t.setFont(FONT_CONTENT);
            t.setFill(COLOR_TEXT);
            flow.getChildren().add(t);
        }

        if (flow.getChildren().isEmpty()) {
            Text t = new Text(text);
            t.setFont(FONT_CONTENT);
            t.setFill(COLOR_TEXT);
            flow.getChildren().add(t);
        }

        flow.setLineSpacing(2);
        return flow;
    }

    private VBox buildCodeBlock(String language, String code) {
        VBox block = new VBox(0);
        block.setStyle("-fx-background-color: " + toHex(COLOR_CODE_BG) + ";"
                + " -fx-background-radius: 4; -fx-border-color: #2a2a4a; -fx-border-radius: 4;");

        HBox headerBar = new HBox();
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setPadding(new Insets(2, 8, 2, 8));
        headerBar.setStyle("-fx-background-color: #151528; -fx-background-radius: 4 4 0 0;");

        Label langLabel = new Label(language);
        langLabel.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
        langLabel.setTextFill(Color.web("#aaaaaa"));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button copyBtn = new Button("📋 复制");
        copyBtn.setFont(Font.font("SansSerif", 10));
        copyBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #b4b4b4;"
                + " -fx-padding: 1 6 1 6; -fx-cursor: hand;");
        copyBtn.setOnAction(e -> {
            ClipboardContent clip = new ClipboardContent();
            clip.putString(code.trim());
            Clipboard.getSystemClipboard().setContent(clip);
            copyBtn.setText("✓ 已复制");
            new Thread(() -> {
                try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> copyBtn.setText("📋 复制"));
            }).start();
        });

        headerBar.getChildren().addAll(langLabel, spacer, copyBtn);

        CodeArea codeArea = new CodeArea();
        codeArea.setEditable(false);
        codeArea.setWrapText(false);
        codeArea.setStyle("-fx-background-color: " + toHex(COLOR_CODE_BG) + ";"
                + " -fx-font-family: 'Consolas'; -fx-font-size: 13px;");
        String trimmedCode = code.trim();
        codeArea.replaceText(trimmedCode);
        codeArea.setStyleSpans(0, computeHighlighting(trimmedCode, language));

        codeArea.setParagraphGraphicFactory(lineNum -> {
            javafx.scene.control.Label ln = new javafx.scene.control.Label(
                    String.format("%3d ", lineNum + 1));
            ln.setFont(FONT_CODE);
            ln.setTextFill(Color.web("#606060"));
            ln.setStyle("-fx-background-color: #0d0d1a; -fx-padding: 0 4 0 0;");
            return ln;
        });

        int lines = trimmedCode.split("\n").length;
        codeArea.setPrefHeight(Math.min(lines, 20) * 18 + 10);
        codeArea.setPrefWidth(Double.MAX_VALUE);

        block.getChildren().addAll(headerBar, codeArea);
        block.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(block, new Insets(4, 0, 4, 0));

        return block;
    }

    // ==================== 语法高亮 ====================

    private static final Map<String, Set<String>> KEYWORDS = new HashMap<>();
    static {
        KEYWORDS.put("java", Set.of(
                "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
                "class", "const", "continue", "default", "do", "double", "else", "enum",
                "extends", "final", "finally", "float", "for", "goto", "if", "implements",
                "import", "instanceof", "int", "interface", "long", "native", "new",
                "package", "private", "protected", "public", "return", "short", "static",
                "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
                "transient", "try", "void", "volatile", "while", "var", "record", "sealed",
                "String", "Integer", "Long", "Double", "Float", "Boolean", "List", "Map",
                "Set", "Override", "Exception", "RuntimeException", "null", "true", "false"));
        KEYWORDS.put("python", Set.of(
                "False", "None", "True", "and", "as", "assert", "async", "await", "break",
                "class", "continue", "def", "del", "elif", "else", "except", "finally",
                "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal",
                "not", "or", "pass", "raise", "return", "try", "while", "with", "yield",
                "print", "self", "int", "str", "float", "list", "dict", "set", "tuple"));
        KEYWORDS.put("javascript", Set.of(
                "async", "await", "break", "case", "catch", "class", "const", "continue",
                "debugger", "default", "delete", "do", "else", "export", "extends", "false",
                "finally", "for", "function", "if", "import", "in", "instanceof", "let",
                "new", "null", "of", "return", "super", "switch", "this", "throw", "true",
                "try", "typeof", "var", "void", "while", "with", "yield", "console"));
        KEYWORDS.put("typescript", KEYWORDS.get("javascript"));
        KEYWORDS.put("go", Set.of(
                "break", "case", "chan", "const", "continue", "default", "defer", "else",
                "fallthrough", "for", "func", "go", "goto", "if", "import", "interface",
                "map", "package", "range", "return", "select", "struct", "switch", "type",
                "var", "true", "false", "nil", "int", "string", "bool", "error", "fmt"));
        KEYWORDS.put("c", Set.of(
                "auto", "break", "case", "char", "const", "continue", "default", "do",
                "double", "else", "enum", "extern", "float", "for", "goto", "if", "int",
                "long", "register", "return", "short", "signed", "sizeof", "static",
                "struct", "switch", "typedef", "union", "unsigned", "void", "volatile",
                "while", "NULL", "include", "define"));
        KEYWORDS.put("cpp", Set.of(
                "alignas", "alignof", "auto", "bool", "break", "case", "catch", "char",
                "class", "const", "constexpr", "continue", "decltype", "default", "delete",
                "do", "double", "else", "enum", "explicit", "export", "extern", "false",
                "float", "for", "friend", "goto", "if", "inline", "int", "long", "mutable",
                "namespace", "new", "noexcept", "nullptr", "operator", "override", "private",
                "protected", "public", "register", "return", "short", "signed", "sizeof",
                "static", "struct", "switch", "template", "this", "throw", "true", "try",
                "typedef", "typeid", "typename", "union", "unsigned", "using", "virtual",
                "void", "volatile", "while", "include", "iostream", "vector", "string", "std"));
        KEYWORDS.put("csharp", Set.of(
                "abstract", "as", "base", "bool", "break", "byte", "case", "catch", "char",
                "checked", "class", "const", "continue", "decimal", "default", "delegate",
                "do", "double", "else", "enum", "event", "explicit", "extern", "false",
                "finally", "fixed", "float", "for", "foreach", "goto", "if", "implicit",
                "in", "int", "interface", "internal", "is", "lock", "long", "namespace",
                "new", "null", "object", "operator", "out", "override", "params", "private",
                "protected", "public", "readonly", "ref", "return", "sbyte", "sealed",
                "short", "sizeof", "stackalloc", "static", "string", "struct", "switch",
                "this", "throw", "true", "try", "typeof", "uint", "ulong", "unchecked",
                "unsafe", "ushort", "using", "var", "virtual", "void", "volatile", "while"));
        KEYWORDS.put("ruby", Set.of(
                "BEGIN", "END", "alias", "and", "begin", "break", "case", "class", "def",
                "defined?", "do", "else", "elsif", "end", "ensure", "false", "for", "if",
                "in", "module", "next", "nil", "not", "or", "redo", "rescue", "retry",
                "return", "self", "super", "then", "true", "undef", "unless", "until",
                "when", "while", "yield", "puts", "require", "include", "attr_accessor"));
        KEYWORDS.put("kotlin", Set.of(
                "as", "break", "class", "continue", "do", "else", "false", "for", "fun",
                "if", "in", "interface", "is", "null", "object", "package", "return",
                "super", "this", "throw", "true", "try", "typealias", "val", "var",
                "when", "while", "by", "constructor", "init", "override", "private",
                "protected", "public", "internal", "abstract", "final", "open", "data",
                "sealed", "inner", "enum", "companion", "suspend"));
    }

    private StyleSpans<Collection<String>> computeHighlighting(String code, String language) {
        String lang = language.toLowerCase();
        Set<String> keywords = KEYWORDS.getOrDefault(lang, Set.of());
        String keywordPattern = keywords.isEmpty() ? "(?!x)x"
                : "\\b(" + String.join("|", keywords) + ")\\b";

        Pattern pattern = Pattern.compile(
                "(?<KEYWORD>" + keywordPattern + ")"
                        + "|(?<STRING>\"(?:[^\"\\\\]|\\\\.)*\")"
                        + "|(?<STRING2>'(?:[^'\\\\]|\\\\.)*')"
                        + "|(?<COMMENT>//[^\n]*)"
                        + "|(?<COMMENT2>/\\*[^*]*\\*+(?:[^/*][^*]*\\*+)*/)"
                        + "|(?<NUMBER>\\b\\d+(\\.\\d+)?[fFlL]?\\b)"
                        + "|(?<ANNOTATION>@\\w+)",
                Pattern.CASE_INSENSITIVE
        );

        Matcher matcher = pattern.matcher(code);
        StyleSpansBuilder<Collection<String>> spansBuilder = new StyleSpansBuilder<>();
        int lastEnd = 0;

        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                spansBuilder.add(Collections.singleton("plain"), matcher.start() - lastEnd);
            }

            String styleClass;
            if (matcher.group("KEYWORD") != null) {
                styleClass = "keyword";
            } else if (matcher.group("STRING") != null || matcher.group("STRING2") != null) {
                styleClass = "string";
            } else if (matcher.group("COMMENT") != null || matcher.group("COMMENT2") != null) {
                styleClass = "comment";
            } else if (matcher.group("NUMBER") != null) {
                styleClass = "number";
            } else if (matcher.group("ANNOTATION") != null) {
                styleClass = "annotation";
            } else {
                styleClass = "plain";
            }

            spansBuilder.add(Collections.singleton(styleClass),
                    matcher.end() - matcher.start());
            lastEnd = matcher.end();
        }

        if (lastEnd < code.length()) {
            spansBuilder.add(Collections.singleton("plain"), code.length() - lastEnd);
        }

        return spansBuilder.create();
    }

    // ==================== 系统消息 ====================

    public void appendSystemMessage(String text) {
        Platform.runLater(() -> {
            Label sysLabel = new Label("── " + text + " ──");
            sysLabel.setFont(FONT_TIME);
            sysLabel.setTextFill(COLOR_SYSTEM);
            sysLabel.setMaxWidth(Double.MAX_VALUE);
            sysLabel.setAlignment(Pos.CENTER);
            sysLabel.setPadding(new Insets(4, 0, 4, 0));
            messageContainer.getChildren().add(sysLabel);
        });
    }

    // ==================== 历史消息 ====================

    public void loadHistory(List<Message> messages) {
        Platform.runLater(() -> {
            messageContainer.getChildren().clear();
            for (Message m : messages) {
                appendMessage(m);
            }
        });
    }

    // ==================== Getter ====================

    public String getChatId() { return chatId; }
    public String getChatType() { return chatType; }
    public String getAiMode() { return aiMode; }

    public void focusInput() {
        Platform.runLater(() -> inputArea.requestFocus());
    }

    private static String toHex(Color color) {
        return String.format("#%02x%02x%02x",
                (int) (color.getRed() * 255),
                (int) (color.getGreen() * 255),
                (int) (color.getBlue() * 255));
    }
}
