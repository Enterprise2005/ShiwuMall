package com.mall.config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
@Configuration
public class DatabaseSafetyConfig {
 @org.springframework.context.annotation.Bean public static org.springframework.beans.factory.config.BeanFactoryPostProcessor guardBeforeDatabaseInitialization(org.springframework.core.env.Environment env){return factory -> {
  String url=env.getRequiredProperty("spring.datasource.url");new DatabaseSafetyConfig(url);
  if(env.acceptsProfiles(org.springframework.core.env.Profiles.of("demo"))&&url.matches("jdbc:mysql://[^/]+/shiwu_mall_test(?:\\?.*)?"))throw new IllegalStateException("测试库禁止启用 demo 演示数据");
 };}
 public DatabaseSafetyConfig(@Value("${spring.datasource.url}") String url){
  if(!url.matches("jdbc:mysql://[^/]+/shiwu_mall(?:_test)?(?:\\?.*)?"))throw new IllegalStateException("只允许连接独立 shiwu_mall 或 shiwu_mall_test 数据库");
 }
}
