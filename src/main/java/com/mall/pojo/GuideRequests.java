package com.mall.pojo;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public final class GuideRequests {
 private GuideRequests(){}
 public record Chat(@NotBlank @Size(max=2000) String message,Long categoryId,@DecimalMin("0") @DecimalMax("9999999") BigDecimal budget,@Size(max=100) String keyword){}
 public record Knowledge(@NotBlank @Size(max=120) String title,@NotBlank @Size(max=12000) String content,@Pattern(regexp="DRAFT|PUBLISHED|ARCHIVED") @NotNull String status){}
 public record Config(@NotNull Boolean enabled,@NotBlank @Size(max=500) String baseUrl,@Size(max=100) @NotNull String model,@Min(2) @Max(30) int timeoutSeconds,@Size(max=500) String apiKey){}
 public record UserStatus(@NotNull Boolean enabled){}
}
