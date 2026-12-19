package com.mall;

import com.mall.service.CommerceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import javax.sql.DataSource;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class OrderSnapshotMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("DB_NAME must be shiwu_mall_test before Spring startup");}
 @Autowired com.mall.mapper.CommerceMapper mapper;
 @Autowired CommerceService service;
 @Autowired JdbcTemplate db;
 @Autowired DataSource source;

 @Test @Transactional void uploadedCoverSnapshotSurvivesDeletingOriginalImage() throws Exception {
  try(var connection=source.getConnection()){assertEquals("shiwu_mall_test",connection.getCatalog());}
  String name="snapshot"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname) values(?,'hash','test')",name);
  long user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  db.update("insert into commerce_address(user_id,recipient,phone,detail) values(?,'test','13800000000','test')",user);
  long address=db.queryForObject("select id from commerce_address where user_id=?",Long.class,user);
  db.update("insert into catalog_category(name) values(?)",name);
  long category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
  String oldPath="/images/old-cover.png";
  db.update("insert into catalog_product(category_id,name,image_path) values(?,?,?)",category,name,oldPath);
  long product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);
  db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,?,'{}',1,2)",product,name);
  long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,product);
  byte[] uploaded=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+afoQAAAAASUVORK5CYII=");
  db.update("insert into catalog_image(product_id,mime,data,sort_order) values(?,'image/png',?,0)",product,uploaded);
  var body=Map.<String,Object>of("addressId",address,"idempotencyKey",name,"expectedTotal",1,"items",List.of(Map.of("skuId",sku,"quantity",1)));
  var order=(Map<?,?>)service.checkout(user,body,true);
  long orderId=((Number)order.get("id")).longValue();
  assertEquals(1,db.update("delete from catalog_image where product_id=?",product));
  var detail=(Map<?,?>)service.detail(user,orderId);
  var item=(Map<?,?>)((List<?>)detail.get("items")).get(0);
  assertArrayEquals(uploaded,(byte[])item.get("image_snapshot"));
  var stockLine=mapper.orderItems(orderId).get(0);
  assertEquals(java.util.Set.of("sku_id","quantity"),stockLine.keySet());
  assertEquals("image/png",item.get("image_mime"));
  assertEquals(oldPath,item.get("image_path_snapshot"));
  assertEquals(0,((Number)item.get("reviewed")).intValue());
  db.update("update commerce_order set status='COMPLETED' where id=?",orderId);
  service.review(user,Map.of("orderId",orderId,"skuId",sku,"rating",5,"anonymous",true,"content","test"));
  var refreshed=(Map<?,?>)service.detail(user,orderId);
  var reviewed=(Map<?,?>)((List<?>)refreshed.get("items")).get(0);
  assertEquals(1,((Number)reviewed.get("reviewed")).intValue());
 }
}
