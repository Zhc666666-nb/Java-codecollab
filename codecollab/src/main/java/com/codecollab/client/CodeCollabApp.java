package com.codecollab.client;

import com.codecollab.client.model.User;
import com.codecollab.client.ui.LoginView;
import com.codecollab.client.ui.MainView;
import com.codecollab.client.ui.RegisterView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.util.List;
import java.util.Map;

/**
 * CodeCollab JavaFX 应用入口。
 * <p>
 * 单 Stage 设计：登录、注册、主界面通过 Scene 切换，不弹出独立窗口。
 */
public class CodeCollabApp extends Application {

    private Stage primaryStage;
    private ChatClient client;

    private Scene loginScene;
    private Scene registerScene;
    private Scene mainScene;

    // ==================== 启动 ====================

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        this.client = new ChatClient();

        primaryStage.setTitle("CodeCollab");
        primaryStage.setOnCloseRequest(e -> {
            client.disconnect();
            Platform.exit();
        });

        showLogin();
        primaryStage.show();
    }

    // ==================== 场景导航 ====================

    /** 显示登录界面 */
    public void showLogin() {
        if (loginScene == null) {
            LoginView loginView = new LoginView(client,
                    this::onLoginSuccess,
                    this::showRegister);
            loginScene = new Scene(loginView, 440, 500);
            applyStylesheet(loginScene);
        }
        primaryStage.setTitle("CodeCollab — 登录");
        primaryStage.setScene(loginScene);
        primaryStage.setResizable(false);
        primaryStage.centerOnScreen();
    }

    /** 显示注册界面 */
    public void showRegister() {
        if (registerScene == null) {
            RegisterView registerView = new RegisterView(client,
                    this::showLogin,
                    this::onRegisterSuccess);
            registerScene = new Scene(registerView, 440, 480);
            applyStylesheet(registerScene);
        }
        primaryStage.setTitle("CodeCollab — 注册");
        primaryStage.setScene(registerScene);
        primaryStage.setResizable(false);
        primaryStage.centerOnScreen();
    }

    /** 登录成功 → 切换到主界面 */
    private void onLoginSuccess(User user,
                                List<Map<String, Object>> friends,
                                List<Map<String, Object>> groups,
                                List<com.codecollab.client.model.Message> pendingMessages) {
        MainView mainView = new MainView(client, user, friends, groups);
        mainScene = new Scene(mainView, 960, 680);
        applyStylesheet(mainScene);

        primaryStage.setTitle("CodeCollab — " + user.getDisplayName());
        primaryStage.setScene(mainScene);
        primaryStage.setResizable(true);
        primaryStage.setMinWidth(720);
        primaryStage.setMinHeight(480);
        primaryStage.centerOnScreen();

        // 推送离线消息
        Platform.runLater(() -> {
            for (com.codecollab.client.model.Message m : pendingMessages) {
                mainView.deliverOfflineMessage(m);
            }
        });
    }

    /** 注册成功 → 返回登录 */
    private void onRegisterSuccess() {
        showLogin();
    }

    // ==================== 样式 ====================

    private void applyStylesheet(Scene scene) {
        String cssPath = CodeCollabApp.class.getResource("/style.css") != null
                ? CodeCollabApp.class.getResource("/style.css").toExternalForm()
                : null;
        if (cssPath != null) {
            scene.getStylesheets().add(cssPath);
        }
    }

}
