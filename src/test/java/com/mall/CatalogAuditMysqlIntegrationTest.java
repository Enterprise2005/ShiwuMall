package com.mall;
import com.mall.service.CatalogService;
import com.mall.pojo.CatalogRequests;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
@Transactional
class CatalogAuditMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired CatalogService service;
 @Autowired JdbcTemplate db;
 @Test void inventoryHistoryFiltersBeforeApplyingTheGlobalLimit(){
  assertEquals("shiwu_mall_test",db.queryForObject("select database()",String.class));
  String name="auditScope"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname,role) values(?,'fixture','fixture','ADMIN')",name);
  long actor=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  db.update("insert into catalog_category(name) values(?)",name);
  long category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
  long[] products=new long[2];
  for(int i=0;i<2;i++){
   db.update("insert into catalog_product(category_id,name) values(?,?)",category,name+i);
   products[i]=db.queryForObject("select id from catalog_product where category_id=? and name=?",Long.class,category,name+i);
   db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,'sku','{}',1,1)",products[i]);
   long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,products[i]);
   for(int j=0;j<(i==0?1:201);j++)
    db.update("insert into catalog_inventory_audit(sku_id,actor_id,delta,reason) values(?,?,1,?)",sku,actor,name+i);
  }
  var history=service.audits(actor,products[0]);
  assertEquals(1,history.size());
  assertEquals(name+0,history.get(0).get("reason"));
  assertEquals(200,service.audits(actor,products[1]).size());
  assertEquals(200,service.audits(actor,null).size());
 }
 @Test void maximumLengthProductAndSkuNamesCanBeSavedWithStableAuditTargets(){
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));
  String fixture="audit"+System.nanoTime();
  db.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,'fixture','fixture','ADMIN')",fixture);
  long actor=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,fixture);
  db.update("INSERT INTO catalog_category(name) VALUES(?)",fixture);
  long category=db.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,fixture);
  assertDoesNotThrow(()->service.product(actor,null,new CatalogRequests.Product(category,"商".repeat(160),"fixture",true)));
  long product=db.queryForObject("SELECT id FROM catalog_product WHERE category_id=?",Long.class,category);
  assertEquals(Long.toString(product),db.queryForObject("SELECT target FROM management_audit WHERE actor_id=? AND action='PRODUCT_SAVE'",String.class,actor));
  assertDoesNotThrow(()->service.sku(actor,null,new CatalogRequests.Sku(product,"规".repeat(160),"{}",BigDecimal.ONE,1,true)));
  long sku=db.queryForObject("SELECT id FROM catalog_sku WHERE product_id=?",Long.class,product);
  assertEquals(Long.toString(sku),db.queryForObject("SELECT target FROM management_audit WHERE actor_id=? AND action='SKU_SAVE'",String.class,actor));
 }
}
