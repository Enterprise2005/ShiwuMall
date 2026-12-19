package com.mall.pojo;
public record User(Long id, String username, String passwordHash, String nickname, String role, boolean enabled, int sessionVersion) {}
