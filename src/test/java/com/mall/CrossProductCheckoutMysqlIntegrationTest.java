package com.mall;
import com.mall.mapper.CommerceMapper;
import com.mall.service.impl.CommerceServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class CrossProductCheckoutMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired JdbcTemplate db;
 @Autowired CommerceMapper mapper;
 @Autowired PlatformTransactionManager manager;
 @Test void separateVariantsAcrossTwoProductsDoNotDeadlock()throws Exception{
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));
  String name="cross"+System.nanoTime();long[] users=new long[2],addresses=new long[2],products=new long[2],skus=new long[4];
  for(int i=0;i<2;i++){db.update("INSERT INTO mall_user(username,password_hash,nickname) VALUES(?,'fixture','fixture')",name+i);users[i]=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name+i);db.update("INSERT INTO commerce_address(user_id,recipient,phone,detail) VALUES(?,'fixture','fixture','fixture')",users[i]);addresses[i]=db.queryForObject("SELECT id FROM commerce_address WHERE user_id=?",Long.class,users[i]);}
  db.update("INSERT INTO catalog_category(name) VALUES(?)",name);long category=db.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name);
  for(int i=0;i<2;i++){db.update("INSERT INTO catalog_product(category_id,name) VALUES(?,?)",category,name+i);products[i]=db.queryForObject("SELECT id FROM catalog_product WHERE name=?",Long.class,name+i);}
  for(int i=0;i<4;i++){db.update("INSERT INTO catalog_sku(product_id,name,specs,price,stock) VALUES(?,?,'{}',1,10)",products[i==0||i==3?0:1],name+i);skus[i]=db.queryForObject("SELECT id FROM catalog_sku WHERE name=?",Long.class,name+i);}
  var firstLocked=new CountDownLatch(1);var secondLocked=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);var tx=new TransactionTemplate(manager);var futures=new ArrayList<Future<?>>();
  try{
   for(int i=0;i<2;i++){
    final int index=i;long first=skus[i],second=skus[2+i];
    var observed=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->{
     try{Object result=m.invoke(mapper,a);if(m.getName().equals("lockSku")&&((Number)((Object[])a[0])[0]).longValue()==first){if(index==0){firstLocked.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));}else secondLocked.countDown();}return result;}catch(InvocationTargetException e){throw e.getCause();}
    });
    var service=new CommerceServiceImpl(observed);var body=Map.<String,Object>of("addressId",addresses[i],"items",List.of(Map.of("skuId",first,"quantity",1),Map.of("skuId",second,"quantity",1)),"idempotencyKey",name,"expectedTotal",2);
    futures.add(pool.submit(()->tx.execute(status->service.checkout(users[index],body,true))));
    if(i==0)assertTrue(firstLocked.await(10,TimeUnit.SECONDS));
   }
   secondLocked.await(2,TimeUnit.SECONDS);release.countDown();for(var future:futures)future.get(15,TimeUnit.SECONDS);
   for(long sku:skus)assertEquals(1,db.queryForObject("SELECT reserved FROM catalog_sku WHERE id=?",Integer.class,sku));
  }finally{
   release.countDown();try{for(var future:futures)try{future.get(15,TimeUnit.SECONDS);}catch(ExecutionException ignored){}}finally{pool.shutdownNow();assertTrue(pool.awaitTermination(15,TimeUnit.SECONDS));
   for(long user:users){db.update("DELETE FROM commerce_stock_ledger WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",user);db.update("DELETE FROM commerce_order_event WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",user);db.update("DELETE FROM commerce_item WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",user);db.update("DELETE FROM commerce_order WHERE user_id=?",user);db.update("DELETE FROM commerce_address WHERE user_id=?",user);db.update("DELETE FROM mall_user WHERE id=?",user);}
   for(long product:products){db.update("DELETE FROM catalog_sku WHERE product_id=?",product);db.update("DELETE FROM catalog_product WHERE id=?",product);}db.update("DELETE FROM catalog_category WHERE id=?",category);}
  }
 }
}
