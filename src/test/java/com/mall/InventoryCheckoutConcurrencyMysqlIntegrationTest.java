package com.mall;

import com.mall.mapper.CatalogMapper;
import com.mall.pojo.CatalogRequests.Inventory;
import com.mall.service.CommerceService;
import com.mall.service.impl.CatalogServiceImpl;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class InventoryCheckoutConcurrencyMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired JdbcTemplate db;@Autowired CatalogMapper mapper;@Autowired CommerceService commerce;@Autowired PlatformTransactionManager manager;
 @Test void administratorInventoryAdjustmentAndOwnCheckoutUseConsistentLockOrder()throws Exception {
  assertEquals("shiwu_mall_test",db.queryForObject("select database()",String.class));
  String name="inventoryRace"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname,role) values(?,'test','test','ADMIN')",name);
  long actor=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  db.update("insert into catalog_category(name) values(?)",name);long category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
  db.update("insert into catalog_product(category_id,name) values(?,?)",category,name);long product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);
  db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,'sku','{}',1,10)",product);long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,product);
  db.update("insert into commerce_address(user_id,recipient,phone,detail) values(?,'test','test','test')",actor);long address=db.queryForObject("select id from commerce_address where user_id=?",Long.class,actor);
  var updated=new CountDownLatch(1);var started=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
  var observing=(CatalogMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CatalogMapper.class},(p,m,a)->{
   try {Object result=m.invoke(mapper,a);if(m.getName().equals("adjust"))updated.countDown();return result;}
   catch(InvocationTargetException e){throw e.getCause();}
  });
  var adjustment=new CatalogServiceImpl(observing);var tx=new TransactionTemplate(manager);
  Future<?>[] pending=new Future<?>[1];Throwable primaryFailure=null;
  try {
   tx.executeWithoutResult(status->{
    db.queryForObject("select id from mall_user where id=? for update",Long.class,actor);
    pending[0]=pool.submit(()->{started.countDown();tx.executeWithoutResult(s->adjustment.adjust(sku,actor,new Inventory(1,"count")));});
    try {assertTrue(started.await(5,TimeUnit.SECONDS));updated.await(2,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}
    commerce.checkout(actor,Map.of("addressId",address,"items",List.of(Map.of("skuId",sku,"quantity",1)),"idempotencyKey",name,"expectedTotal",1),true);
   });
   pending[0].get(15,TimeUnit.SECONDS);
   assertEquals(11,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku));
   assertEquals(1,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));
  } catch(Exception|Error failure){primaryFailure=failure;throw failure;} finally {
   try {try {
    try {if(pending[0]!=null)try{pending[0].get(15,TimeUnit.SECONDS);}catch(ExecutionException ignored){}}
    finally {pool.shutdownNow();assertTrue(pool.awaitTermination(15,TimeUnit.SECONDS),"Inventory worker must stop before fixture cleanup");}
   } finally {
   db.update("delete from catalog_inventory_audit where actor_id=?",actor);db.update("delete from management_audit where actor_id=?",actor);
   db.update("delete from commerce_stock_ledger where order_id in(select id from commerce_order where user_id=?)",actor);
   db.update("delete from commerce_order_event where order_id in(select id from commerce_order where user_id=?)",actor);
   db.update("delete from commerce_item where order_id in(select id from commerce_order where user_id=?)",actor);
   db.update("delete from commerce_order where user_id=?",actor);db.update("delete from commerce_address where user_id=?",actor);
   db.update("delete from catalog_sku where id=?",sku);db.update("delete from catalog_product where id=?",product);db.update("delete from catalog_category where id=?",category);db.update("delete from mall_user where id=?",actor);
   }
   } catch(Exception|Error failure){if(primaryFailure!=null)primaryFailure.addSuppressed(failure);else throw failure;}
  }
 }
}
