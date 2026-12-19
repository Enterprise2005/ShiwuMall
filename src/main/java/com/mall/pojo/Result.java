package com.mall.pojo;
public record Result<T>(String code, String message, T data) {
 public static <T> Result<T> ok(T data) { return new Result<>("OK","成功",data); }
}
