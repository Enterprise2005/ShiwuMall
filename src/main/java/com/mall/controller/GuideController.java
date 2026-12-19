package com.mall.controller;
import com.mall.service.GuideService;
import com.mall.pojo.*;
import com.mall.utils.SessionIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController
public class GuideController {
 private final GuideService service;public GuideController(GuideService service){this.service=service;}
 @GetMapping("/api/chat") public Result<?> chat(HttpServletRequest req){return Result.ok(service.history(SessionIdentity.user(req).id()));}
 @PostMapping("/api/chat") public Result<?> ask(@Valid @RequestBody GuideRequests.Chat r,HttpServletRequest req){return Result.ok(service.ask(SessionIdentity.user(req).id(),r));}
 @DeleteMapping("/api/chat") public Result<?> clear(HttpServletRequest req){service.clear(SessionIdentity.user(req).id());return Result.ok(null);}
 @GetMapping("/api/admin/ai-config") public Result<?> config(HttpServletRequest req){return Result.ok(service.config(SessionIdentity.user(req)));}
 @PutMapping("/api/admin/ai-config") public Result<?> save(@Valid @RequestBody GuideRequests.Config r,HttpServletRequest req){service.configure(SessionIdentity.user(req),r);return Result.ok(null);}
 @PostMapping("/api/admin/ai-config/test") public Result<?> test(HttpServletRequest req){return Result.ok(service.test(SessionIdentity.user(req)));}
 @GetMapping("/api/admin/knowledge") public Result<?> knowledge(HttpServletRequest req,@RequestParam(required=false) Integer page,@RequestParam(defaultValue="20") int pageSize){
  var actor=SessionIdentity.user(req);
  return Result.ok(page==null?service.knowledge(actor):service.knowledgePage(actor,page,pageSize));
 }
 @PostMapping("/api/admin/knowledge") public Result<?> add(@Valid @RequestBody GuideRequests.Knowledge r,HttpServletRequest req){service.knowledgeSave(SessionIdentity.user(req),null,r);return Result.ok(null);}
 @PutMapping("/api/admin/knowledge/{id}") public Result<?> edit(@PathVariable long id,@Valid @RequestBody GuideRequests.Knowledge r,HttpServletRequest req){service.knowledgeSave(SessionIdentity.user(req),id,r);return Result.ok(null);}
 @GetMapping("/api/admin/users") public Result<?> users(@RequestParam(defaultValue="1")int page,@RequestParam(defaultValue="20")int pageSize,HttpServletRequest req){return Result.ok(service.users(SessionIdentity.user(req),page,pageSize));}
 @PatchMapping("/api/admin/users/{id}") public Result<?> status(@PathVariable long id,@Valid @RequestBody GuideRequests.UserStatus r,HttpServletRequest req){service.userStatus(SessionIdentity.user(req),id,r.enabled());return Result.ok(null);}
 @GetMapping("/api/admin/audit") public Result<?> audit(@RequestParam(defaultValue="1")int page,@RequestParam(defaultValue="20")int pageSize,HttpServletRequest req){return Result.ok(service.audit(SessionIdentity.user(req),page,pageSize));}
}
