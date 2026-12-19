package com.mall.pojo;
import jakarta.validation.constraints.*;
public final class AccountRequests {
 private AccountRequests() {}
 public record Register(@NotBlank @Pattern(regexp="[a-zA-Z0-9_]{4,32}") String username, @NotBlank @Size(min=10,max=72) String password, @NotBlank @Size(max=40) String nickname) {}
 public record Login(@NotBlank @Size(max=32) String username, @NotBlank @Size(max=72) String password) {}
 public record Profile(@NotBlank @Size(max=40) String nickname) {}
 public record Password(@NotBlank @Size(max=72) String oldPassword, @NotBlank @Size(min=10,max=72) String newPassword) {}
 public record View(Long id,String username,String nickname,String role) {
  public static View of(User u) { return new View(u.id(),u.username(),u.nickname(),u.role()); }
 }
}
