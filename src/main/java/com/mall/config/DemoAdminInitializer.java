package com.mall.config;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import com.mall.mapper.UserMapper;
import org.springframework.transaction.annotation.Transactional;
@Component @Profile("demo")
public class DemoAdminInitializer implements ApplicationRunner {
 private final UserMapper users;private final String password;
 public DemoAdminInitializer(UserMapper users,@Value("${DEMO_ADMIN_PASSWORD:}")String password){this.users=users;this.password=password;}
 @Transactional
 public void run(ApplicationArguments args){
  var existing=users.findByUsername("admin");
  if(existing!=null){
   if(!"ADMIN".equals(existing.role()))throw new IllegalStateException("admin 用户名已被普通账户占用，请先处理账户冲突后再启动 demo");
   return;
  }
  if(password.length()<16||password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new IllegalStateException("首次demo启动必须设置16字符以上的DEMO_ADMIN_PASSWORD");
  users.insert("admin",new BCryptPasswordEncoder(12).encode(password),"商城管理员");users.promoteDemoAdmin();
 }
}
