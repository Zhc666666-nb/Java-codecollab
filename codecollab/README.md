# CodeCollab — 面向程序员的轻量级 IM + AI 代码审查

## 项目简介

CodeCollab 是一款基于 Java C/S 架构的局域网即时通讯软件，集成 AI 聊天助手，支持好友管理、一对一私聊、群组聊天，以及 AI 代码审查和模拟面试等智能功能。

## 环境要求

| 依赖 | 版本 |
|------|------|
| JDK | 17 或更高 |
| Maven | 3.8+（用于编译打包） |
| 操作系统 | Windows 10/11（Mac/Linux 需修改 pom.xml 中 JavaFX classifier） |

## 快速启动

### 方式一：使用预编译 JAR（推荐）

已提供 `target/codecollab-1.0.0-shaded.jar`，直接运行：

**启动服务端：**
```bash
java -cp target/codecollab-1.0.0-shaded.jar com.codecollab.server.ChatServer
```

**启动客户端：**
```bash
java -cp target/codecollab-1.0.0-shaded.jar com.codecollab.client.Launcher
```

**Windows 用户也可双击 `run.bat`** 选择启动服务端或客户端。

### 方式二：从源码编译

```bash
mvn clean package
```
编译后 JAR 位于 `target/codecollab-1.0.0-shaded.jar`，启动方式同上。

### 方式三：IDEA 打开

1. File → Open → 选择 `pom.xml` 所在目录
2. 等待 Maven 依赖下载完成
3. 先运行 `com.codecollab.server.ChatServer.main()`
4. 再运行 `com.codecollab.client.Launcher.main()`

## AI 配置

编辑 `config.properties`：

```properties
# AI 模式: mock（模拟）/ qwen（通义千问）/ openai（OpenAI 兼容）
ai.api=mock

# 使用 mock 模式无需填写以下配置
ai.api.key=YOUR_API_KEY
ai.api.url=https://api.openai.com/v1
ai.model=gpt-3.5-turbo
```

- **mock**：本地模拟回复，无需网络，适合演示和测试
- **qwen**：通义千问，需阿里云 DashScope API Key
- **openai**：OpenAI 或任何兼容接口（如阿里云百炼 MaaS 端点）

## AI 功能使用

| 功能 | 触发方式 | 说明 |
|------|----------|------|
| AI 聊天 | 在好友列表中选择 "AI小助手" 发送消息 | 三种模式切换 |
| AI 代码审查 | 发送 `@AI review` + 代码 | 返回 Bug/安全/命名/复杂度审查 |
| AI 面试官 | 发送 `/interview 技术栈` | 模拟技术面试问答 |

## 联机说明

1. 服务器电脑查看本机 IP（`ipconfig`）
2. 客户端在登录界面输入服务器 IP 和端口 `8888`
3. 默认频道：`#java`、`#python`、`#algorithm`

## 项目结构

```
codecollab/
├── src/main/java/com/codecollab/
│   ├── common/          # 公共：协议、JSON 工具、常量
│   ├── server/          # 服务端：ChatServer、ClientHandler、Manager 等
│   └── client/          # 客户端：Launcher、ChatClient、UI、model
├── data/                # 持久化数据（JSON 文件）
├── config.properties    # AI 配置
├── pom.xml              # Maven 构建文件
├── run.bat              # Windows 启动脚本
└── docs/                # 各阶段文档
```

## 技术栈

- **语言**：Java 17
- **GUI**：JavaFX 21 + RichTextFX 0.11.2（代码高亮）
- **网络**：TCP Socket + JSON 行协议
- **序列化**：Gson 2.10.1
- **AI**：OpenAI 兼容 API（支持通义千问 / OpenAI / 自定义端点）
- **构建**：Maven + maven-shade-plugin
