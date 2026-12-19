package com.mall.interceptor;
import com.mall.service.AccountService;
import com.mall.exception.BusinessException;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
@Component
public class SessionInterceptor implements HandlerInterceptor {
 private final AccountService accounts;
 public SessionInterceptor(AccountService accounts){this.accounts=accounts;}
 public boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler){
  String path=org.springframework.web.util.UrlPathHelper.defaultInstance.getPathWithinApplication(req),method=req.getMethod();
  if(!java.util.Set.of("GET","HEAD","OPTIONS").contains(method)){
   HttpSession session=req.getSession(false);String supplied=req.getHeader("X-CSRF-Token");
   String expected=session==null?null:(String)attribute(session,"csrf");
   if(expected==null||supplied==null||!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8)))throw new BusinessException(403,"CSRF_INVALID","安全令牌失效，请刷新页面");
  }
  if((java.util.Set.of("GET","HEAD").contains(method)&&(path.equals("/api/products")||path.startsWith("/api/products/")||path.equals("/api/categories")||path.startsWith("/api/catalog/images/")))||path.equals("/api/auth/csrf")||path.equals("/api/auth/login")||path.equals("/api/auth/register"))return true;
  HttpSession session=req.getSession(false);
  if(session==null||!(attribute(session,"userId") instanceof Long id)||!(attribute(session,"version") instanceof Integer version))throw new BusinessException(401,"LOGIN_REQUIRED","请先登录");
  var user=accounts.require(id,version);req.setAttribute("currentUser",user);
  if(path.startsWith("/api/admin/")&&!user.role().equals("ADMIN"))throw new BusinessException(403,"FORBIDDEN","需要管理员权限");
  return true;
 }
 private Object attribute(HttpSession session,String name){
  try{return session.getAttribute(name);}catch(IllegalStateException e){throw new BusinessException(401,"LOGIN_REQUIRED","请先登录");}
 }}
