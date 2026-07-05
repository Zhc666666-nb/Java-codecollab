package com.codecollab.client.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户数据模型（纯 POJO，不含任何 UI/网络引用）
 */
public class User {

    private String username;
    private String password;
    private String nickname;
    private String avatar;
    private List<String> techTags;
    private long createdAt;

    public User() {
        this.techTags = new ArrayList<>();
    }

    public User(String username, String password, String nickname) {
        this();
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.createdAt = System.currentTimeMillis();
    }

    // ==================== Getter/Setter ====================

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public List<String> getTechTags() { return techTags; }
    public void setTechTags(List<String> techTags) { this.techTags = techTags; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    /** 返回对外展示的显示名（优先 nickname） */
    public String getDisplayName() {
        return (nickname != null && !nickname.isEmpty()) ? nickname : username;
    }

    /** 返回不含密码的安全副本 */
    public User safeCopy() {
        User u = new User(username, null, nickname);
        u.avatar = this.avatar;
        u.techTags = new ArrayList<>(this.techTags);
        u.createdAt = this.createdAt;
        return u;
    }

    @Override
    public String toString() {
        return "User{" + "username='" + username + "', nickname='" + nickname + "'}";
    }
}
