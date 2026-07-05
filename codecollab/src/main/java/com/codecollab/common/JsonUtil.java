package com.codecollab.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * JSON 文件读写工具
 * <p>
 * 原子写入：先写 .tmp 文件，成功后再覆盖目标文件，防止写入中途崩溃导致数据损坏。
 */
public final class JsonUtil {

    private static final Gson gson = new GsonBuilder()
            .setPrettyPrinting()
            .create();

    private JsonUtil() {}

    /**
     * 将对象序列化为 JSON 字符串。
     */
    public static String toJson(Object obj) {
        return gson.toJson(obj);
    }

    /**
     * 将 JSON 字符串反序列化为指定类型。
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        return gson.fromJson(json, clazz);
    }

    /**
     * 将 JSON 字符串反序列化为泛型类型。
     */
    public static <T> T fromJson(String json, Type type) {
        return gson.fromJson(json, type);
    }

    /**
     * 从文件读取 JSON 并反序列化。
     *
     * @param filePath 文件路径
     * @param type     目标类型
     * @return 反序列化对象，若文件不存在返回 null
     */
    public static <T> T readFromFile(String filePath, Type type) {
        Path path = Paths.get(filePath);
        if (!Files.exists(path)) {
            return null;
        }
        try (Reader reader = new InputStreamReader(
                new FileInputStream(path.toFile()), StandardCharsets.UTF_8)) {
            return gson.fromJson(reader, type);
        } catch (IOException e) {
            System.err.println("[JsonUtil] 读取文件失败: " + filePath + " — " + e.getMessage());
            return null;
        }
    }

    /**
     * 将对象序列化为 JSON 并原子写入文件。
     * <p>
     * 写入流程：data.json.tmp → rename data.json
     */
    public static void writeToFile(String filePath, Object obj) {
        Path target = Paths.get(filePath);
        Path tmp = Paths.get(filePath + ".tmp");
        try {
            // 确保父目录存在
            Files.createDirectories(target.getParent());

            // 先写入临时文件
            try (Writer writer = new OutputStreamWriter(
                    new FileOutputStream(tmp.toFile()), StandardCharsets.UTF_8)) {
                gson.toJson(obj, writer);
                writer.flush();
            }
            // 原子替换
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("[JsonUtil] 写入文件失败: " + filePath + " — " + e.getMessage());
            // 清理临时文件
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * 检查文件是否存在。
     */
    public static boolean fileExists(String filePath) {
        return Files.exists(Paths.get(filePath));
    }

    /**
     * 创建 TypeToken 的便捷方法。
     */
    public static Type typeOf(Type rawType, Type... typeArgs) {
        return TypeToken.getParameterized(rawType, typeArgs).getType();
    }

    /**
     * 获取无格式化版 Gson（用于网络传输，单行）。
     */
    public static Gson compactGson() {
        return new Gson();
    }
}
