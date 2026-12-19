package com.mall.pojo;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public final class CatalogRequests {
 public record Category(@NotBlank @Size(max=80) String name, @Positive Long parentId){}
 public record Product(@NotNull @Positive Long categoryId,@NotBlank @Size(max=160) String name,@Size(max=10000) String description,@NotNull Boolean enabled){}
 public record Sku(@NotNull @Positive Long productId,@NotBlank @Size(max=160) String name,@NotBlank @Size(max=4000) String specs,@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal price,@Min(0) int stock,@NotNull Boolean enabled){}
 public record ImageOrder(@Min(-100000) @Max(100000) int order){}
 public record Inventory(int delta,@NotBlank @Size(max=250) String reason){}
}
