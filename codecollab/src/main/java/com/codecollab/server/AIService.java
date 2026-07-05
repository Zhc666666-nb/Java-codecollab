package com.codecollab.server;

import com.codecollab.common.Constants;
import com.codecollab.common.JsonUtil;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AI 服务
 * <p>
 * 异步调用 AI API（通义千问 / 文心一言），不阻塞 ClientHandler 线程。
 * <p>
 * 支持三种模式：
 * - chat: 普通对话
 * - review: 代码审查（结构化输出）
 * - interview: 技术面试官
 * <p>
 * API 配置读取自 config.properties：
 * <pre>
 *   ai.api=openai        # openai / qwen / ernie / mock
 *   ai.api.key=sk-xxx
 *   ai.api.url=https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions
 *   ai.model=qwen-plus
 * </pre>
 * 若未配置或配置 mock，则返回本地模拟回复。
 */
public class AIService {

    private static final ExecutorService executor = Executors.newFixedThreadPool(4);
    private static final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(Constants.AI_CONNECT_TIMEOUT))
            .build();

    private static volatile Properties config;
    private static volatile boolean configLoaded;

    /**
     * 异步发送 AI 请求。
     *
     * @param from      发送者用户名
     * @param content   消息内容
     * @param mode      模式：chat / review / interview
     * @param callback  回调：(responseContent, contentType)
     */
    public static void sendAsync(String from, String content, String mode,
                                  java.util.function.BiConsumer<String, String> callback) {
        executor.submit(() -> {
            try {
                String response = callAI(from, content, mode);
                String contentType = (mode.equals("review")) ? "text" : "text";
                callback.accept(response, contentType);
            } catch (Exception e) {
                System.err.println("[AIService] AI 调用失败: " + e.getMessage());
                callback.accept("⚠️ AI 暂时无法回复，请稍后再试。\n错误: " + e.getMessage(), "text");
            }
        });
    }

    // ==================== AI 调用 ====================

    private static String callAI(String from, String content, String mode) {
        Properties cfg = getConfig();

        // 检查模式
        String instanceMode = mode;
        if (mode == null || mode.isEmpty() || mode.equals("ai")) {
            // 自动检测模式
            if (content.startsWith("/interview") || content.startsWith("@AI interview")) {
                instanceMode = "interview";
            } else if (content.contains("@AI review") || content.contains("review")) {
                instanceMode = "review";
            } else {
                instanceMode = "chat";
            }
        }

        String api = cfg.getProperty("ai.api", "mock").toLowerCase();
        if ("mock".equals(api)) {
            return mockResponse(from, content, instanceMode);
        }

        String systemPrompt = buildSystemPrompt(instanceMode);
        String userContent = cleanContent(content, instanceMode);

        try {
            return callOpenAICompatibleAPI(cfg, systemPrompt, userContent);
        } catch (IOException | InterruptedException e) {
            System.err.println("[AIService] API 调用异常: " + e.getMessage());
            return "⚠️ AI 服务暂时不可用: " + e.getMessage() + "\n请在 config.properties 中配置有效的 API 密钥。";
        }
    }

    // ==================== Prompt 构建 ====================

    private static String buildSystemPrompt(String mode) {
        return switch (mode) {
            case "review" -> """
                    你是一位资深代码审查专家。当用户提供代码时，请从以下维度进行结构化审查：

                    1. 🐛 Bug/逻辑错误：可能导致程序错误的问题
                    2. 🔒 安全漏洞：SQL注入、XSS、敏感信息泄露等
                    3. 💧 资源泄漏：未关闭的流、连接、文件句柄等
                    4. 📝 命名规范：不符合 Java 命名约定的变量/方法/类名
                    5. 🔧 代码复杂度：嵌套过深、方法过长、圈复杂度过高等
                    6. 💡 最佳实践：设计模式、SOLID 原则、Java 惯用法

                    请对每个问题标注严重程度（🔴严重 🟡一般 🟢建议），给出问题代码片段和修复建议。
                    如果没有发现严重问题，也要说明代码的优点。
                    使用 Markdown 格式输出。
                    """;
            case "interview" -> """
                    你是一位专业的技术面试官。根据用户指定的技术栈，模拟真实面试场景：

                    1. 首先确认技术栈，然后开始提问
                    2. 每次只问一个问题，由浅入深
                    3. 根据回答追问或给出评价（正确/部分正确/错误 + 正确答案）
                    4. 覆盖：基础概念 → 实际应用 → 底层原理 → 系统设计
                    5. 控制在 10 轮对话内，最后给出综合评价

                    面试风格：专业但不失友好，注重考察深度而非广度。
                    使用 Markdown 格式。
                    """;
            default -> """
                    你是 CodeCollab 的 AI 编程助手。你擅长：
                    - 解答编程问题（Java、Python、算法、数据结构等）
                    - 代码调试和优化建议
                    - 技术概念解释
                    - 最佳实践推荐

                    请用简洁、专业的方式回复，代码示例使用 Markdown 代码块格式。
                    如果用户没有明确指定编程语言，默认使用 Java。
                    """;
        };
    }

    private static String cleanContent(String content, String mode) {
        if (mode.equals("interview")) {
            return content.replaceFirst("^/interview\\s+", "").replaceFirst("^@AI\\s+interview\\s+", "");
        }
        return content.replaceFirst("^@AI\\s+(review\\s+)?", "").replaceFirst("^/interview\\s+.*", "");
    }

    // ==================== API 调用（OpenAI 兼容格式） ====================

    private static String callOpenAICompatibleAPI(Properties cfg, String systemPrompt, String userContent)
            throws IOException, InterruptedException {
        String apiUrl = cfg.getProperty("ai.api.url", "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions");
        // 自动补全 /chat/completions
        if (!apiUrl.endsWith("/chat/completions")) {
            apiUrl = apiUrl.replaceAll("/+$", "") + "/chat/completions";
        }
        String apiKey = cfg.getProperty("ai.api.key", "");
        String model = cfg.getProperty("ai.model", "qwen-plus");

        if (apiKey.isEmpty()) {
            return "⚠️ 未配置 API 密钥。请在 config.properties 中设置 ai.api.key，或将 ai.api 设为 mock 使用模拟模式。";
        }

        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", model);

        JsonArray messages = new JsonArray();

        JsonObject sysMsg = new JsonObject();
        sysMsg.addProperty("role", "system");
        sysMsg.addProperty("content", systemPrompt);
        messages.add(sysMsg);

        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userContent);
        messages.add(userMsg);

        requestBody.add("messages", messages);
        requestBody.addProperty("temperature", 0.7);
        requestBody.addProperty("max_tokens", 2048);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(Duration.ofMillis(Constants.AI_READ_TIMEOUT))
                .POST(HttpRequest.BodyPublishers.ofString(requestBody.toString(), StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() != 200) {
            return "⚠️ AI API 返回错误 (HTTP " + response.statusCode() + "): " +
                   (response.body().length() > 200 ? response.body().substring(0, 200) + "..." : response.body());
        }

        // 解析 OpenAI 兼容响应
        JsonObject respJson = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();
        return respJson.getAsJsonArray("choices")
                .get(0).getAsJsonObject()
                .getAsJsonObject("message")
                .get("content").getAsString();
    }

    // ==================== 模拟回复 ====================

    private static String mockResponse(String from, String content, String mode) {
        // 模拟网络延迟
        try { Thread.sleep(800); } catch (InterruptedException ignored) {}

        return switch (mode) {
            case "review" -> mockReviewResponse(content);
            case "interview" -> mockInterviewResponse(content);
            default -> mockChatResponse(content);
        };
    }

    private static String mockChatResponse(String content) {
        String lower = content.toLowerCase();

        if (lower.contains("hello") || lower.contains("你好") || lower.contains("hi")) {
            return "你好！我是 AI 小助手 🎉\n\n有什么编程问题需要帮助吗？我可以帮你：\n- 解答技术问题\n- 审查代码（发送 `@AI review` + 代码）\n- 模拟面试（发送 `/interview <技术栈>`）";
        }
        if (lower.contains("java")) {
            return "Java 方面的问题？我来帮你！\n\nJava 是一门强大的面向对象语言，无论是集合框架、多线程、Stream API 还是 Spring Boot，都可以问我。\n\n> 💡 提示：如果你有具体的代码需要审查，请用 \\`\\`\\`java ... \\`\\`\\` 格式发送，我会帮你分析。";
        }
        if (lower.contains("python")) {
            return "Python 是个好选择！🐍\n\nPython 以其简洁和强大的生态著称。无论是数据处理、Web 开发还是 AI/ML，都有丰富的库支持。\n\n有什么具体的 Python 问题吗？";
        }
        if (lower.contains("谢谢") || lower.contains("thanks")) {
            return "不客气！随时找我 😊";
        }

        return "收到你的消息！\n\n> \"" + (content.length() > 50 ? content.substring(0, 50) + "..." : content) + "\"\n\n这是一个模拟回复（未配置 AI API）。请在 `config.properties` 中配置真实的 AI API 密钥以启用智能回复。\n\n支持的配置：\n```\nai.api=qwen     # qwen / openai / ernie\nai.api.key=sk-你的密钥\nai.api.url=https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions\nai.model=qwen-plus\n```";
    }

    private static String mockReviewResponse(String content) {
        // 提取代码块
        String code = "";
        int start = content.indexOf("```");
        if (start >= 0) {
            int end = content.indexOf("```", start + 3);
            if (end >= 0) {
                code = content.substring(start + 3, end);
                // 去掉语言标识
                if (code.indexOf('\n') > 0 && code.substring(0, code.indexOf('\n')).trim().matches("[a-z]+")) {
                    code = code.substring(code.indexOf('\n') + 1);
                }
            }
        }

        if (code.isEmpty()) {
            return "请提供需要审查的代码块。格式：\n\n\\`\\`\\`java\n你的代码...\n\\`\\`\\`\n\n@AI review";
        }

        return """
                ## 📋 代码审查报告

                ### 🐛 Bug/问题
                - **🟡 一般**：建议添加输入校验（空值和边界检查）
                - **🟢 建议**：考虑使用 try-with-resources 管理资源

                ### 📝 命名规范
                - 变量命名基本符合 Java 约定
                - **🟢 建议**：方法名应使用小驼峰命名

                ### 🔧 复杂度
                - 代码结构清晰，但可考虑提取部分逻辑为独立方法
                - **🟢 建议**：单个方法不超过 30 行为宜

                ### 💡 最佳实践
                - 建议添加适当的注释和 Javadoc
                - 考虑使用 Optional 减少 null 判断
                - 使用常量代替魔法数字

                ---
                ⚠️ *这是模拟审查结果。配置 AI API 后获得更精准的分析。*""";
    }

    private static String mockInterviewResponse(String content) {
        String tech = content.replace("/interview", "").replace("@AI interview", "").trim();
        if (tech.isEmpty()) tech = "Java";

        return """
                ## 🎯 技术面试 — %s

                好的，让我们开始吧！

                ### 第一题（基础）
                请简述 **%s 的多态**是如何实现的？可以举例说明。

                > 思考完毕后发送你的回答，我会给出评价并追问下一题。
                """.formatted(tech, tech);
    }

    // ==================== 配置加载 ====================

    private static Properties getConfig() {
        if (!configLoaded) {
            synchronized (AIService.class) {
                if (!configLoaded) {
                    config = new Properties();
                    try (InputStream in = new FileInputStream(Constants.CONFIG_FILE)) {
                        config.load(in);
                        System.out.println("[AIService] 已加载配置文件: " + Constants.CONFIG_FILE);
                    } catch (IOException e) {
                        System.out.println("[AIService] 未找到配置文件，使用模拟模式。"
                                + "创建 config.properties 并配置 API 密钥即可启用真实 AI。");
                        config.setProperty("ai.api", "mock");
                    }
                    configLoaded = true;
                }
            }
        }
        return config;
    }

    /** 重新加载配置（热更新） */
    public static void reloadConfig() {
        configLoaded = false;
    }
}
