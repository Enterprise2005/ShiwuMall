package com.mall.controller;
import com.mall.service.CatalogService;
import com.mall.pojo.*;
import com.mall.pojo.CatalogRequests.*;
import com.mall.utils.SessionIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import java.io.IOException;
@RestController @RequestMapping("/api") public class CatalogController {
 private final CatalogService s;
 public CatalogController(CatalogService s){this.s=s;}
 private long actor(HttpServletRequest r){return SessionIdentity.user(r).id();}
 @GetMapping("/products") public Result<?> products(@RequestParam(required=false) String q,@RequestParam(required=false) Long categoryId,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="default") String sort,@RequestParam(defaultValue="false") boolean includeHasNext){var data=s.products(q,categoryId,page,sort);return Result.ok(includeHasNext?data:data.items());}
 @GetMapping("/products/{id}") public Result<?> product(@PathVariable long id){return Result.ok(s.detail(id));}
 @GetMapping("/categories") public Result<?> categories(){return Result.ok(s.categories());}
 @GetMapping("/catalog/images/{id}") public ResponseEntity<byte[]> image(@PathVariable long id){var image=s.image(id);return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header("X-Content-Type-Options","nosniff").body((byte[])image.get("data"));}
 @GetMapping("/admin/catalog/images/{id}") public ResponseEntity<byte[]> adminImage(@PathVariable long id,HttpServletRequest r){var image=s.adminImage(actor(r),id);return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header("X-Content-Type-Options","nosniff").body((byte[])image.get("data"));}
 @GetMapping("/favorites") public Result<?> favorites(HttpServletRequest r){return Result.ok(s.favorites(actor(r)));}
 @PostMapping("/favorites/{id}") public Result<?> favorite(@PathVariable long id,HttpServletRequest r){s.favorite(actor(r),id,true);return Result.ok(null);}
 @DeleteMapping("/favorites/{id}") public Result<?> unfavorite(@PathVariable long id,HttpServletRequest r){s.favorite(actor(r),id,false);return Result.ok(null);}
 @DeleteMapping("/admin/catalog/categories/{id}") public Result<?> deleteCategory(@PathVariable long id,HttpServletRequest r){s.deleteCategory(actor(r),id);return Result.ok(null);}
 @PutMapping("/admin/catalog/images/{id}/order") public Result<?> imageOrder(@PathVariable long id,@Valid @RequestBody ImageOrder b,HttpServletRequest r){s.imageOrder(actor(r),id,b.order());return Result.ok(null);}
 @DeleteMapping("/admin/catalog/images/{id}") public Result<?> deleteImage(@PathVariable long id,HttpServletRequest r){s.deleteImage(actor(r),id);return Result.ok(null);}
 @GetMapping("/admin/catalog/dashboard") public Result<?> dashboard(HttpServletRequest r){return Result.ok(s.dashboard(actor(r)));}
 @GetMapping("/admin/catalog/products") public Result<?> adminProducts(HttpServletRequest r,@RequestParam(defaultValue="1") int page){return Result.ok(s.adminProducts(actor(r),page));}
 @GetMapping("/admin/catalog/products/{id}") public Result<?> adminProduct(@PathVariable long id,HttpServletRequest r){return Result.ok(s.adminProduct(actor(r),id));}
 @PostMapping("/admin/catalog/categories") public Result<?> category(@Valid @RequestBody Category b,HttpServletRequest r){s.category(actor(r),null,b);return categories();}
 @PutMapping("/admin/catalog/categories/{id}") public Result<?> category(@PathVariable long id,@Valid @RequestBody Category b,HttpServletRequest r){s.category(actor(r),id,b);return categories();}
 @PostMapping("/admin/catalog/products") public Result<?> create(@Valid @RequestBody Product b,HttpServletRequest r){s.product(actor(r),null,b);return Result.ok(null);}
 @PutMapping("/admin/catalog/products/{id}") public Result<?> update(@PathVariable long id,@Valid @RequestBody Product b,HttpServletRequest r){s.product(actor(r),id,b);return adminProduct(id,r);}
 @DeleteMapping("/admin/catalog/products/{id}") public Result<?> disable(@PathVariable long id,HttpServletRequest r){s.disable(actor(r),id);return Result.ok(null);}
 @PostMapping("/admin/catalog/skus") public Result<?> sku(@Valid @RequestBody Sku b,HttpServletRequest r){s.sku(actor(r),null,b);return adminProduct(b.productId(),r);}
 @PutMapping("/admin/catalog/skus/{id}") public Result<?> sku(@PathVariable long id,@Valid @RequestBody Sku b,HttpServletRequest r){s.sku(actor(r),id,b);return adminProduct(b.productId(),r);}
 @PostMapping("/admin/catalog/skus/{id}/inventory") public Result<?> inventory(@PathVariable long id,@Valid @RequestBody Inventory b,HttpServletRequest r){s.adjust(id,actor(r),b);return Result.ok(null);}
 @GetMapping("/admin/catalog/inventory-audit") public Result<?> audits(HttpServletRequest r,@RequestParam(required=false) Long productId){return Result.ok(s.audits(actor(r),productId));}
 @PostMapping("/admin/catalog/products/{id}/images") public Result<?> upload(@PathVariable long id,@RequestParam MultipartFile file,HttpServletRequest r)throws IOException{s.upload(actor(r),id,file);return Result.ok(s.adminProduct(actor(r),id).get("images"));}
}
