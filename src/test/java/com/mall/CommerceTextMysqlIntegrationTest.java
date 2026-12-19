package com.mall;
import com.mall.exception.BusinessException;
import com.mall.service.CommerceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
@Transactional
class CommerceTextMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired CommerceService service;
 @Autowired JdbcTemplate db;
 @Test void malformedUnicodeTextIsRejectedBeforePersistence(){
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));String name="text"+System.nanoTime();
  db.update("INSERT INTO mall_user(username,password_hash,nickname) VALUES(?,'fixture','fixture')",name);long user=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
  for(char invalid:new char[]{0xD800,0xDC00}){
   var error=assertThrows(BusinessException.class,()->service.address(user,Map.of("recipient","name"+invalid,"phone","13800000000","detail","fixture")));
   assertEquals(400,error.status());
  }
  assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM commerce_address WHERE user_id=?",Integer.class,user));
  service.address(user,Map.of("recipient","合法😀","phone","13800000000","detail","fixture"));
  assertEquals("合法😀",db.queryForObject("SELECT recipient FROM commerce_address WHERE user_id=?",String.class,user));
 }
}
