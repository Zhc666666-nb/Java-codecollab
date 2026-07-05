package com.codecollab.client.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 群组数据模型（纯 POJO）
 */
public class Group {

    private String name;
    private String creator;
    private String description;
    private Set<String> members;
    private long createdAt;

    public Group() {
        this.members = Collections.synchronizedSet(new HashSet<>());
    }

    public Group(String name, String creator) {
        this();
        this.name = name;
        this.creator = creator;
        this.createdAt = System.currentTimeMillis();
        this.members.add(creator);
    }

    // ==================== Getter/Setter ====================

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCreator() { return creator; }
    public void setCreator(String creator) { this.creator = creator; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Set<String> getMembers() { return members; }
    public void setMembers(Set<String> members) {
        this.members = Collections.synchronizedSet(new HashSet<>(members));
    }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public void addMember(String username) {
        members.add(username);
    }

    public void removeMember(String username) {
        members.remove(username);
    }

    public boolean hasMember(String username) {
        return members.contains(username);
    }

    public int getMemberCount() {
        return members.size();
    }

    @Override
    public String toString() {
        return "Group{" + "name='" + name + "', members=" + members.size() + "}";
    }
}
