package com.mall.controller;
import com.mall.pojo.*;
import com.mall.service.AccountService;
import com.mall.utils.SessionIdentity;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api/auth")
public class AccountController {
 private final AccountService accounts;
 public AccountController(AccountService accounts){this.accounts=accounts;}
 @GetMapping("/csrf") public Result<?> csrf(HttpServletRequest req){var session=req.getSession();if(session.getAttribute("csrf")==null)session.setAttribute("csrf",UUID.randomUUID().toString());return Result.ok(Map.of("token",session.getAttribute("csrf")));}
 @PostMapping("/register") public Result<?> register(@Valid @RequestBody AccountRequests.Register body,HttpServletRequest req){var u=accounts.register(body);SessionIdentity.establish(req,u);return Result.ok(AccountRequests.View.of(u));}
 @PostMapping("/login") public Result<?> login(@Valid @RequestBody AccountRequests.Login body,HttpServletRequest req){var u=accounts.login(body);SessionIdentity.establish(req,u);return Result.ok(AccountRequests.View.of(u));}
 @GetMapping("/me") public Result<?> me(HttpServletRequest req){return Result.ok(AccountRequests.View.of(SessionIdentity.user(req)));}
 @PatchMapping("/me") public Result<?> profile(@Valid @RequestBody AccountRequests.Profile body,HttpServletRequest req){return Result.ok(AccountRequests.View.of(accounts.profile(SessionIdentity.user(req).id(),body.nickname())));}
 @PostMapping("/password") public Result<?> password(@Valid @RequestBody AccountRequests.Password body,HttpServletRequest req){accounts.password(SessionIdentity.user(req).id(),body);SessionIdentity.invalidate(req);return Result.ok(null);}
 @PostMapping("/logout") public Result<?> logout(HttpServletRequest req){SessionIdentity.invalidate(req);return Result.ok(null);}
}
