package com.mall;
import com.mall.service.CommerceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class CommerceMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("DB_NAME must be shiwu_mall_test before Spring startup");}
 @Autowired CommerceService service;@Autowired JdbcTemplate db;@Autowired DataSource source;
 @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

 @Test void paymentWaitingOnOrderLockRechecksTheDeadline() throws Exception {
  assertEquals("shiwu_mall_test",db.queryForObject("select database()",String.class));
  String key="wait"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname) values(?,'hash','test')",key);
  long user=db.queryForObject("select id from mall_user where username=?",Long.class,key);
  var executor=Executors.newSingleThreadExecutor();
  try{
   db.update("insert into commerce_order(user_id,idempotency_key,address_snapshot,total) values(?,?,'{}',1)",user,key);
   long order=db.queryForObject("select id from commerce_order where user_id=?",Long.class,user);
   try(var blocking=source.getConnection()){
    blocking.setAutoCommit(false);
    try(var statement=blocking.prepareStatement("update commerce_order set created_at=current_timestamp - interval 1796 second where id=?")){
     statement.setLong(1,order);
     assertEquals(1,statement.executeUpdate());
    }
    var payment=executor.submit(()->service.transition(user,order,"pay",false));
    assertThrows(TimeoutException.class,()->payment.get(1,TimeUnit.SECONDS));
    Thread.sleep(3600);
    blocking.commit();
    assertEquals("CLOSED",((Map<?,?>)payment.get(15,TimeUnit.SECONDS)).get("status"));
   }
   assertEquals("CLOSED",((Map<?,?>)service.transition(user,order,"pay",false)).get("status"));
   assertThrows(com.mall.exception.BusinessException.class,()->service.transition(user+1000,order,"pay",false));
   assertEquals(1,db.queryForObject("select count(*) from commerce_order_event where order_id=? and event='CLOSED'",Integer.class,order));
   assertEquals(0,db.queryForObject("select count(*) from commerce_payment where order_id=?",Integer.class,order));
  }finally{
   executor.shutdownNow();
   assertTrue(executor.awaitTermination(20,TimeUnit.SECONDS));
   db.update("delete from commerce_order_event where actor_id=?",user);
   db.update("delete from commerce_payment where order_id in (select id from commerce_order where user_id=?)",user);
   db.update("delete from commerce_order where user_id=?",user);
   db.update("delete from mall_user where id=?",user);
  }
 }

 @Test void shipmentChecksRefundCommittedAfterReadSnapshot(){
  assertEquals("shiwu_mall_test",db.queryForObject("select database()",String.class));
  String name="ship"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname,role) values(?,'hash','test','ADMIN')",name);
  long user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  try {
  db.update("insert into commerce_order(user_id,idempotency_key,address_snapshot,total,status) values(?,?,'{}',1,'PAID')",user,name);
  long order=db.queryForObject("select id from commerce_order where user_id=?",Long.class,user);
  var shipping=new org.springframework.transaction.support.TransactionTemplate(transactions);
  shipping.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
  var refund=new org.springframework.transaction.support.TransactionTemplate(transactions);
  refund.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  assertThrows(com.mall.exception.BusinessException.class,()->shipping.executeWithoutResult(tx->{
   assertEquals(0,db.queryForObject("select count(*) from commerce_aftersale where order_id=?",Integer.class,order));
   refund.executeWithoutResult(inner->service.aftersale(user,Map.of("orderId",order,"type","REFUND","reason","test")));
   service.ship(user,order,Map.of("carrier","test","tracking","123"));
  }));
  assertEquals("PAID",db.queryForObject("select status from commerce_order where id=?",String.class,order));
  assertEquals("REQUESTED",db.queryForObject("select status from commerce_aftersale where order_id=?",String.class,order));
  } finally { cleanFixture(user,name,null); }
 }
 @Test void concurrentSameKeyReservesOnceAndPaymentIsIdempotent()throws Exception{
  try(var c=source.getConnection()){assertEquals("shiwu_mall_test",c.getCatalog());}
  String name="commerce"+System.nanoTime();db.update("insert into mall_user(username,password_hash,nickname) values(?,'hash','test')",name);
  long user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  Long fixtureCategory=null;
  try {
  db.update("insert into commerce_address(user_id,recipient,phone,detail) values(?,'test','13800000000','test')",user);
  long address=db.queryForObject("select id from commerce_address where user_id=?",Long.class,user);
  db.update("insert into catalog_category(name) values(?)",name);long category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);fixtureCategory=category;db.update("insert into catalog_product(category_id,name,description) values(?,?,?)",category,name,"test");long product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,?,'{}',1,2)",product,name);long sku=db.queryForObject("select id from catalog_sku where name=?",Long.class,name);
  service.cart(user,Map.of("skuId",sku,"quantity",1));db.update("update catalog_sku set price=2 where id=?",sku);service.cart(user,Map.of("skuId",sku,"quantity",2));var changed=service.list(user,"cart").get(0);assertEquals(0,new java.math.BigDecimal("1.00").compareTo((java.math.BigDecimal)changed.get("quoted_price")));assertEquals(1,((Number)changed.get("price_changed")).intValue());db.update("update catalog_product set enabled=false where id=?",product);assertFalse((Boolean)service.list(user,"cart").get(0).get("product_enabled"));assertThrows(com.mall.exception.BusinessException.class,()->service.cart(user,Map.of("skuId",sku,"quantity",1)));assertEquals(2,((Number)service.list(user,"cart").get(0).get("quantity")).intValue());db.update("update catalog_product set enabled=true where id=?",product);
  int before=db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku);
  var body=Map.<String,Object>of("addressId",address,"idempotencyKey",name,"expectedTotal",2,"items",List.of(Map.of("skuId",sku,"quantity",1)));
  var executor=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
  try{Callable<Object> call=()->{start.await();return service.checkout(user,body,true);};var first=executor.submit(call);var second=executor.submit(call);start.countDown();first.get(15,TimeUnit.SECONDS);second.get(15,TimeUnit.SECONDS);}finally{executor.shutdownNow();}
  long order=db.queryForObject("select id from commerce_order where user_id=?",Long.class,user);
  assertEquals(before+1,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));
  assertThrows(com.mall.exception.BusinessException.class,()->service.transition(user+10000,order,"pay",false));service.transition(user,order,"pay",false);service.transition(user,order,"pay",false);
  assertEquals(1,db.queryForObject("select count(*) from commerce_payment where order_id=?",Integer.class,order));
  assertEquals(1,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=? and event='SOLD'",Integer.class,order)); service.aftersale(user,Map.of("orderId",order,"type","REFUND","reason","test"));long sale=db.queryForObject("select id from commerce_aftersale where order_id=?",Long.class,order);db.update("update mall_user set role='ADMIN' where id=?",user);service.revoke(user,sale);int stockBeforeRevoked=db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku);assertThrows(com.mall.exception.BusinessException.class,()->service.audit(user,sale,"approve"));assertEquals(stockBeforeRevoked,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku));service.aftersale(user,Map.of("orderId",order,"type","REFUND","reason","reapply"));
  var approvals=Executors.newFixedThreadPool(2);
  try {
   var barrier=new CyclicBarrier(2);
   Callable<Object> approve=()->{
    barrier.await(10,TimeUnit.SECONDS);
    return service.audit(user,sale,"approve");
   };
   var first=approvals.submit(approve);
   var second=approvals.submit(approve);
   first.get(20,TimeUnit.SECONDS);
   second.get(20,TimeUnit.SECONDS);
  } finally {
   approvals.shutdownNow();
   assertTrue(approvals.awaitTermination(20,TimeUnit.SECONDS));
  }
  service.audit(user,sale,"approve");service.audit(user,sale,"approve");assertEquals(2,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,sku));assertEquals(1,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=? and event='REFUNDED'",Integer.class,order));
  var raceBody=new HashMap<String,Object>(body);raceBody.put("idempotencyKey",name+"race");service.checkout(user,raceBody,true);long raceOrder=db.queryForObject("select id from commerce_order where user_id=? and idempotency_key=?",Long.class,user,name+"race");
  var pool=Executors.newFixedThreadPool(2);try{var pay=pool.submit(()->{try{service.transition(user,raceOrder,"pay",false);}catch(com.mall.exception.BusinessException expected){}});var close=pool.submit(()->{try{service.transition(user,raceOrder,"cancel",false);}catch(com.mall.exception.BusinessException expected){}});pay.get(15,TimeUnit.SECONDS);close.get(15,TimeUnit.SECONDS);}finally{pool.shutdownNow();}
  String state=db.queryForObject("select status from commerce_order where id=?",String.class,raceOrder);assertTrue(Set.of("PAID","CANCELLED").contains(state));assertEquals(0,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));
  var shipBody=new HashMap<String,Object>(body);shipBody.put("idempotencyKey",name+"shipping");service.checkout(user,shipBody,true);long shipOrder=db.queryForObject("select id from commerce_order where user_id=? and idempotency_key=?",Long.class,user,name+"shipping");service.transition(user,shipOrder,"pay",false);
  var shippingPool=Executors.newFixedThreadPool(2);try{var ship=shippingPool.submit(()->service.ship(user,shipOrder,Map.of("carrier","test","tracking","test123")));var cancel=shippingPool.submit(()->{assertThrows(com.mall.exception.BusinessException.class,()->service.transition(user,shipOrder,"cancel",false));});var shipped=(Map<?,?>)ship.get(15,TimeUnit.SECONDS);assertEquals("test",shipped.get("carrier"));assertEquals("test123",shipped.get("tracking"));cancel.get(15,TimeUnit.SECONDS);}finally{shippingPool.shutdownNow();}assertEquals("SHIPPED",db.queryForObject("select status from commerce_order where id=?",String.class,shipOrder));


  db.update("update catalog_sku set stock=1 where id=?",sku);
  var lastPool=Executors.newFixedThreadPool(2);try{var tasks=new ArrayList<Future<Boolean>>();for(int i=0;i<2;i++){String key=name+"last"+i;tasks.add(lastPool.submit(()->{var b=new HashMap<String,Object>(body);b.put("idempotencyKey",key);try{service.checkout(user,b,true);return true;}catch(com.mall.exception.BusinessException expected){return false;}}));}int successes=0;for(var task:tasks)if(task.get(15,TimeUnit.SECONDS))successes++;assertEquals(1,successes);}finally{lastPool.shutdownNow();}
  long unpaid=db.queryForObject("select id from commerce_order where user_id=? and status='UNPAID'",Long.class,user);db.update("update commerce_order set created_at=current_timestamp - interval 31 minute where id=?",unpaid);service.transition(user,unpaid,"pay",false);assertEquals("CLOSED",db.queryForObject("select status from commerce_order where id=?",String.class,unpaid));assertEquals(0,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));
  var timeoutBody=new HashMap<String,Object>(body);timeoutBody.put("idempotencyKey",name+"timeoutRace");service.checkout(user,timeoutBody,true);long timeoutOrder=db.queryForObject("select id from commerce_order where user_id=? and idempotency_key=?",Long.class,user,name+"timeoutRace");db.update("update commerce_order set created_at=current_timestamp - interval 31 minute where id=?",timeoutOrder);
  var timeoutPool=Executors.newFixedThreadPool(2);CountDownLatch timeoutStart=new CountDownLatch(1);try{var payTimeout=timeoutPool.submit(()->{try{timeoutStart.await();service.transition(user,timeoutOrder,"pay",false);}catch(com.mall.exception.BusinessException expected){}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}});var closeTimeout=timeoutPool.submit(()->{try{timeoutStart.await();service.transition(user,timeoutOrder,"close",false);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}});timeoutStart.countDown();payTimeout.get(15,TimeUnit.SECONDS);closeTimeout.get(15,TimeUnit.SECONDS);}finally{timeoutPool.shutdownNow();}
  assertEquals("CLOSED",db.queryForObject("select status from commerce_order where id=?",String.class,timeoutOrder));assertEquals(0,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));assertEquals(0,db.queryForObject("select count(*) from commerce_payment where order_id=?",Integer.class,timeoutOrder));
  } finally { cleanFixture(user,name,fixtureCategory); }
 }

 // 多连接测试的提交无法由外层事务回滚，只清理本次动态创建的用户和目录。
 private void cleanFixture(long user,String name,Long category){
  assertEquals("shiwu_mall_test",db.queryForObject("select database()",String.class));
  new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{
   for(String table:List.of("commerce_review","commerce_aftersale","commerce_payment",
       "commerce_stock_ledger","commerce_item","commerce_order_event")){
    db.update("delete from "+table+" where order_id in (select id from commerce_order where user_id=?)",user);
   }
   db.update("delete from management_audit where actor_id=?",user);
   db.update("delete from commerce_order where user_id=?",user);
   db.update("delete from commerce_cart where user_id=?",user);
   db.update("delete from commerce_address where user_id=?",user);
   db.update("delete from mall_user where id=? and username=?",user,name);
   if(category==null)return;
   db.update("delete from catalog_sku where name=? and product_id in (select id from catalog_product where name=? and category_id=?)",name,name,category);
   db.update("delete from catalog_product where name=? and category_id=?",name,category);
   db.update("delete from catalog_category where name=? and id=?",name,category);
  });
 }
}
