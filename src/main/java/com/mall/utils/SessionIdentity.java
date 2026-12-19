package com.mall.utils;
import com.mall.pojo.User;
import jakarta.servlet.http.HttpServletRequest;
public final class SessionIdentity {
 private SessionIdentity() {}
 public static User user(HttpServletRequest request){return (User)request.getAttribute("currentUser");}
 public static void invalidate(HttpServletRequest request){
  var session=request.getSession(false);if(session!=null)try{session.invalidate();}catch(IllegalStateException ignored){/* Concurrent logout already invalidated this session. */}
 }
 public static void establish(HttpServletRequest request,User user){
  request.getSession(); request.changeSessionId();
  request.getSession().setAttribute("userId",user.id());
  request.getSession().setAttribute("version",user.sessionVersion());
 }
}
