package com.mall;
import com.mall.service.CommerceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
@Transactional
class IdempotencyKeyMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired CommerceService service;
 @Autowired JdbcTemplate db;
 @Test void distinctCaseAndAccentKeysNeverReturnAnUnrelatedOrder(){
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));
  String name="key"+System.nanoTime();
  db.update("INSERT INTO mall_user(username,password_hash,nickname) VALUES(?,'fixture','fixture')",name);long user=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
  db.update("INSERT INTO commerce_address(user_id,recipient,phone,detail) VALUES(?,'fixture','fixture','fixture')",user);long address=db.queryForObject("SELECT id FROM commerce_address WHERE user_id=?",Long.class,user);
  db.update("INSERT INTO catalog_category(name) VALUES(?)",name);long category=db.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name);
  db.update("INSERT INTO catalog_product(category_id,name) VALUES(?,?)",category,name);long product=db.queryForObject("SELECT id FROM catalog_product WHERE category_id=?",Long.class,category);
  db.update("INSERT INTO catalog_sku(product_id,name,specs,price,stock) VALUES(?,'fixture','{}',1,10)",product);long sku=db.queryForObject("SELECT id FROM catalog_sku WHERE product_id=?",Long.class,product);
  var ids=new HashSet<Object>();
  for(String key:List.of("case-a","case-A","accent-e","accent-é")){
   var body=Map.<String,Object>of("addressId",address,"items",List.of(Map.of("skuId",sku,"quantity",1)),"expectedTotal",1,"idempotencyKey",key);
   var first=(Map<?,?>)service.checkout(user,body,true);assertTrue(ids.add(first.get("id")),"Distinct key reused a different order: "+key);
   assertEquals(first.get("id"),((Map<?,?>)service.checkout(user,body,true)).get("id"));
  }
  assertEquals(4,db.queryForObject("SELECT reserved FROM catalog_sku WHERE id=?",Integer.class,sku));
  assertEquals(4,db.queryForObject("SELECT COUNT(*) FROM commerce_order WHERE user_id=?",Integer.class,user));
 }
}
