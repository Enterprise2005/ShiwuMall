package com.mall.interceptor;
import jakarta.servlet.http.*;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import com.mall.exception.BusinessException;
@Component
public class LoginRateInterceptor implements HandlerInterceptor {
 private record Window(long expires,int count) {}
 private final Map<String,Window> windows=new HashMap<>();
 private final Clock clock;
 public LoginRateInterceptor(){this(Clock.systemUTC());}
 public LoginRateInterceptor(Clock clock){this.clock=clock;}
 // shortcut: 单实例内存限流，多实例部署时改为共享限流存储。
 public synchronized boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler){
  if(!req.getMethod().equals("POST"))return true;
  long now=clock.millis();windows.entrySet().removeIf(e->e.getValue().expires()<=now);
  String key=req.getRemoteAddr();Window previous=windows.get(key);
  if((previous!=null&&previous.count()>=10)||(previous==null&&windows.size()>=10000)){
   res.setHeader("Retry-After","60");throw new BusinessException(429,"RATE_LIMITED","尝试过于频繁，请稍后再试");
  }
  windows.put(key,new Window(previous==null?now+60000:previous.expires(),previous==null?1:previous.count()+1));return true;
 }
}
