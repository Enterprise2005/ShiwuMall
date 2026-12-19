package com.mall;

import com.mall.service.CommerceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class InventoryRefundMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("DB_NAME must be shiwu_mall_test before Spring startup");}
 @Autowired CommerceService service;
 @Autowired com.mall.service.CatalogService catalog;
 @Autowired JdbcTemplate db;
 @Autowired DataSource source;

 @Test @Transactional void refundCapacityConflictPreservesStateAndCanBeRetried() throws Exception {
  try(var connection=source.getConnection()){assertEquals("shiwu_mall_test",connection.getCatalog());}
  String name="capacity"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname,role) values(?,'hash','test','ADMIN')",name);
  long user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  db.update("insert into commerce_address(user_id,recipient,phone,detail) values(?,'test','13800000000','test')",user);
  long address=db.queryForObject("select id from commerce_address where user_id=?",Long.class,user);
  db.update("insert into catalog_category(name) values(?)",name);
  long category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
  db.update("insert into catalog_product(category_id,name) values(?,?)",category,name);
  long product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);
  db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,?,'{}',1,1)",product,name);
  long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,product);
  var body=Map.<String,Object>of("addressId",address,"idempotencyKey",name,"expectedTotal",1,"items",List.of(Map.of("skuId",sku,"quantity",1)));
  long order=((Number)((Map<?,?>)service.checkout(user,body,true)).get("id")).longValue();
  service.transition(user,order,"pay",false);
  assertEquals(0,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku));
  catalog.adjust(sku,user,new com.mall.pojo.CatalogRequests.Inventory(Integer.MAX_VALUE,"capacity test"));
  service.aftersale(user,Map.of("orderId",order,"type","REFUND","reason","capacity test"));
  long sale=db.queryForObject("select id from commerce_aftersale where order_id=?",Long.class,order);
  int ledgerBefore=db.queryForObject("select count(*) from commerce_stock_ledger where order_id=?",Integer.class,order);
  int eventsBefore=db.queryForObject("select count(*) from commerce_order_event where order_id=?",Integer.class,order);
  var conflict=assertThrows(com.mall.exception.BusinessException.class,()->service.audit(user,sale,"approve"));
  assertEquals(409,conflict.status());assertEquals("INVENTORY_CAPACITY",conflict.code());
  assertEquals(Integer.MAX_VALUE,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku));
  assertEquals("PAID",db.queryForObject("select status from commerce_payment where order_id=?",String.class,order));
  assertEquals("PAID",db.queryForObject("select status from commerce_order where id=?",String.class,order));
  assertEquals("REQUESTED",db.queryForObject("select status from commerce_aftersale where id=?",String.class,sale));
  assertEquals(ledgerBefore,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=?",Integer.class,order));
  assertEquals(eventsBefore,db.queryForObject("select count(*) from commerce_order_event where order_id=?",Integer.class,order));
  catalog.adjust(sku,user,new com.mall.pojo.CatalogRequests.Inventory(-1,"make room for return"));
  service.audit(user,sale,"approve");
  assertEquals(Integer.MAX_VALUE,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku));
  assertEquals("REFUNDED",db.queryForObject("select status from commerce_payment where order_id=?",String.class,order));
  assertEquals("REFUNDED",db.queryForObject("select status from commerce_order where id=?",String.class,order));
  assertEquals("REFUNDED",db.queryForObject("select status from commerce_aftersale where id=?",String.class,sale));
  assertEquals(1,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=? and event='REFUNDED'",Integer.class,order));
 }
 @Test void secondSkuCapacityFailureRollsBackFirstSkuRestockAcrossRealTransactions() throws Exception {
  try(var connection=source.getConnection()){assertEquals("shiwu_mall_test",connection.getCatalog());}
  String name="multiRefund"+System.nanoTime();
  long user=0,category=0,product=0;
  try {
   db.update("insert into mall_user(username,password_hash,nickname,role) values(?,'hash','test','ADMIN')",name);
   user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
   db.update("insert into commerce_address(user_id,recipient,phone,detail) values(?,'test','13800000000','test')",user);
   long address=db.queryForObject("select id from commerce_address where user_id=?",Long.class,user);
   db.update("insert into catalog_category(name) values(?)",name);
   category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
   db.update("insert into catalog_product(category_id,name) values(?,?)",category,name);
   product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);
   db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,'first','{}',1,1),(?,'second','{}',1,1)",product,product);
   var skus=db.queryForList("select id from catalog_sku where product_id=? order by id",Long.class,product);
   long first=skus.get(0),second=skus.get(1);
   var body=Map.<String,Object>of("addressId",address,"idempotencyKey",name,"expectedTotal",2,"items",List.of(Map.of("skuId",first,"quantity",1),Map.of("skuId",second,"quantity",1)));
   long order=((Number)((Map<?,?>)service.checkout(user,body,true)).get("id")).longValue();
   service.transition(user,order,"pay",false);
   catalog.adjust(second,user,new com.mall.pojo.CatalogRequests.Inventory(Integer.MAX_VALUE,"capacity test"));
   service.aftersale(user,Map.of("orderId",order,"type","REFUND","reason","rollback test"));
   long sale=db.queryForObject("select id from commerce_aftersale where order_id=?",Long.class,order);
   final long actor=user;
   var failure=assertThrows(com.mall.exception.BusinessException.class,()->service.audit(actor,sale,"approve"));
   assertEquals(409,failure.status());assertEquals("INVENTORY_CAPACITY",failure.code());
   assertEquals(0,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,first));
   assertEquals(Integer.MAX_VALUE,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,second));
   assertEquals(0,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=? and event='REFUNDED'",Integer.class,order));
   assertEquals("PAID",db.queryForObject("select status from commerce_payment where order_id=?",String.class,order));
   assertEquals("PAID",db.queryForObject("select status from commerce_order where id=?",String.class,order));
   assertEquals("REQUESTED",db.queryForObject("select status from commerce_aftersale where id=?",String.class,sale));
   assertEquals(0,db.queryForObject("select count(*) from commerce_order_event where order_id=? and event='REFUNDED'",Integer.class,order));
   catalog.adjust(second,user,new com.mall.pojo.CatalogRequests.Inventory(-1,"make room"));
   for(String invalid:List.of("amount=amount+1","status='REFUNDED'","missing")){
    if(invalid.equals("missing"))db.update("delete from commerce_payment where order_id=?",order);
    else db.update("update commerce_payment set "+invalid+" where order_id=?",order);
    var mismatch=assertThrows(com.mall.exception.BusinessException.class,()->service.audit(actor,sale,"approve"));
    assertEquals("PAYMENT_CONFLICT",mismatch.code());
    assertEquals(409,mismatch.status());
    assertEquals(0,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,first));
    assertEquals(0,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=? and event='REFUNDED'",Integer.class,order));
    assertEquals("PAID",db.queryForObject("select status from commerce_order where id=?",String.class,order));
    assertEquals("REQUESTED",db.queryForObject("select status from commerce_aftersale where id=?",String.class,sale));
    db.update("delete from commerce_payment where order_id=?",order);
    db.update("insert into commerce_payment(order_id,amount,status) select id,total,'PAID' from commerce_order where id=?",order);
   }
   service.audit(user,sale,"approve");
   service.audit(user,sale,"approve");
   assertEquals(1,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,first));
   assertEquals(Integer.MAX_VALUE,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,second));
   assertEquals(2,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=? and event='REFUNDED' and quantity=1",Integer.class,order));
   assertEquals(1,db.queryForObject("select count(*) from commerce_order_event where order_id=? and event='REFUNDED'",Integer.class,order));
   assertEquals("REFUNDED",db.queryForObject("select status from commerce_payment where order_id=?",String.class,order));
   assertEquals("REFUNDED",db.queryForObject("select status from commerce_order where id=?",String.class,order));
   assertEquals("REFUNDED",db.queryForObject("select status from commerce_aftersale where id=?",String.class,sale));
  } finally {
   if(user!=0){
    db.update("delete from management_audit where actor_id=?",user);
    db.update("delete from catalog_inventory_audit where actor_id=?",user);
    db.update("delete from commerce_stock_ledger where order_id in (select id from commerce_order where user_id=?)",user);
    db.update("delete from commerce_order_event where order_id in (select id from commerce_order where user_id=?)",user);
    db.update("delete from commerce_aftersale where user_id=?",user);
    db.update("delete from commerce_payment where order_id in (select id from commerce_order where user_id=?)",user);
    db.update("delete from commerce_item where order_id in (select id from commerce_order where user_id=?)",user);
    db.update("delete from commerce_order where user_id=?",user);
    db.update("delete from commerce_cart where user_id=?",user);
    db.update("delete from commerce_address where user_id=?",user);
   }
   if(product!=0){db.update("delete from catalog_sku where product_id=?",product);db.update("delete from catalog_product where id=?",product);}
   if(category!=0)db.update("delete from catalog_category where id=?",category);
   if(user!=0)db.update("delete from mall_user where id=?",user);
  }
 }

}
