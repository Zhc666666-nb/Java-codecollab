package com.codecollab.client;

import javafx.application.Application;

/**
 * JavaFX 独立启动器。
 * <p>
 * 必须与 Application 子类分离，否则 IDE 直接运行时
 * 会触发 "缺少 JavaFX 运行时组件" 错误。
 * <p>
 * 原理：Application.launch() 在被非 Application 子类调用时，
 * 会正确初始化 JavaFX 运行时环境，绕过模块系统检查。
 */
public class Launcher {

    private Launcher() {}

    public static void main(String[] args) {
        Application.launch(CodeCollabApp.class, args);
    }
}
