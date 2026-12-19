package com.mall.controller;
import com.mall.pojo.Result;
import com.mall.service.CommerceService;
import com.mall.utils.SessionIdentity;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api")
public class CommerceController {
 private final CommerceService service;
 public CommerceController(CommerceService service){this.service=service;}
 @GetMapping({"/addresses","/cart","/aftersales"}) public Object list(HttpServletRequest r){return Result.ok(service.list(SessionIdentity.user(r).id(),org.springframework.web.util.UrlPathHelper.defaultInstance.getPathWithinApplication(r).substring(5)));}
 @PostMapping("/addresses") public Object address(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.address(SessionIdentity.user(r).id(),b));}
 @GetMapping("/orders") public Object orders(HttpServletRequest r,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int pageSize,@RequestParam(defaultValue="") String status,@RequestParam(required=false) Long orderId){return Result.ok(service.page(SessionIdentity.user(r).id(),"orders",page,pageSize,status,orderId,false));}
 @PostMapping("/cart/add") public Object addCart(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.addCart(SessionIdentity.user(r).id(),b));}
 @PostMapping("/cart") public Object cart(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.cart(SessionIdentity.user(r).id(),b));}
 @PostMapping("/checkout") public Object checkout(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.checkout(SessionIdentity.user(r).id(),b,false));}
 @PostMapping("/orders") public Object order(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.checkout(SessionIdentity.user(r).id(),b,true));}
 @PostMapping("/orders/{id}/{action:pay|cancel|receive}") public Object action(HttpServletRequest r,@PathVariable long id,@PathVariable String action){return Result.ok(service.transition(SessionIdentity.user(r).id(),id,action,false));}
 @PostMapping("/admin/commerce/orders/{id}/ship") public Object ship(HttpServletRequest r,@PathVariable long id,@RequestBody Map<String,Object>b){return Result.ok(service.ship(SessionIdentity.user(r).id(),id,b));}
 @GetMapping("/orders/{id}") public Object detail(HttpServletRequest r,@PathVariable long id){return Result.ok(service.detail(SessionIdentity.user(r).id(),id));}
 @PutMapping("/addresses/{id}") public Object edit(HttpServletRequest r,@PathVariable long id,@RequestBody Map<String,Object>b){return Result.ok(service.editAddress(SessionIdentity.user(r).id(),id,b));}
 @PutMapping("/addresses/{id}/default") public Object makeDefault(HttpServletRequest r,@PathVariable long id){return Result.ok(service.makeDefault(SessionIdentity.user(r).id(),id));}
 @DeleteMapping("/addresses/{id}") public Object delete(HttpServletRequest r,@PathVariable long id){service.deleteAddress(SessionIdentity.user(r).id(),id);return Result.ok(null);}
 @PostMapping("/aftersales") public Object aftersale(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.aftersale(SessionIdentity.user(r).id(),b));}
 @PostMapping("/aftersales/{id}/return") public Object returned(HttpServletRequest r,@PathVariable long id,@RequestBody Map<String,Object>b){return Result.ok(service.returned(SessionIdentity.user(r).id(),id,b));}
 @PostMapping("/reviews") public Object review(HttpServletRequest r,@RequestBody Map<String,Object>b){return Result.ok(service.review(SessionIdentity.user(r).id(),b));}
 @PostMapping("/admin/commerce/aftersales/{id}/{action:approve|reject|receive}") public Object audit(HttpServletRequest r,@PathVariable long id,@PathVariable String action,@RequestBody(required=false) Map<String,Object>b){return Result.ok(service.audit(SessionIdentity.user(r).id(),id,action,b==null?Map.of():b));}
 @GetMapping("/admin/commerce/{kind:orders|aftersales}") public Object adminList(HttpServletRequest r,@PathVariable String kind,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int pageSize,@RequestParam(defaultValue="") String status,@RequestParam(required=false) Long orderId){return Result.ok(service.page(SessionIdentity.user(r).id(),kind,page,pageSize,status,orderId,true));}
 @GetMapping("/products/{id}/reviews") public Object reviews(@PathVariable long id){return Result.ok(service.productReviews(id));}
 @PostMapping("/aftersales/{id}/revoke") public Object revoke(HttpServletRequest r,@PathVariable long id){service.revoke(SessionIdentity.user(r).id(),id);return Result.ok(null);}
@GetMapping("/commerce/return-address") public Object returnAddress(){return Result.ok(service.returnAddress());}
@PutMapping("/admin/commerce/return-address") public Object returnAddress(HttpServletRequest r,@RequestBody Map<String,Object>b){service.setReturnAddress(SessionIdentity.user(r).id(),b);return Result.ok(null);}
@GetMapping("/admin/commerce/orders/{id}") public Object adminDetail(HttpServletRequest r,@PathVariable long id){return Result.ok(service.adminDetail(SessionIdentity.user(r).id(),id));}
}
