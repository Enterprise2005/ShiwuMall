package com.mall.config;
import com.mall.interceptor.SessionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;
@Configuration
public class WebConfig implements WebMvcConfigurer {
 private final SessionInterceptor sessions;
 private final com.mall.interceptor.LoginRateInterceptor limits;
 public WebConfig(SessionInterceptor sessions,com.mall.interceptor.LoginRateInterceptor limits){this.sessions=sessions;this.limits=limits;}
 public void addInterceptors(InterceptorRegistry registry){registry.addInterceptor(limits).addPathPatterns("/api/auth/login","/api/auth/register");registry.addInterceptor(sessions).addPathPatterns("/api/**");}
}
