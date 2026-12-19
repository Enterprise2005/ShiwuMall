package com.mall;
import com.mall.service.CommerceService;
import com.mall.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class CommerceFeaturesMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Test database required");}
 @Autowired CommerceService service; @Autowired JdbcTemplate db; @Autowired DataSource source;
 @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
 void returnCanBeRevokedReappliedAndRefundedOnceAfterShipping(boolean received)throws Exception {
  try(var connection=source.getConnection()){assertEquals("shiwu_mall_test",connection.getCatalog());}
  String name="returnState"+System.nanoTime();long actor=0,category=0,product=0;
  try {
   db.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,'test','test','ADMIN')",name);
   actor=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
   db.update("INSERT INTO catalog_category(name) VALUES(?)",name);category=db.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name);
   db.update("INSERT INTO catalog_product(category_id,name) VALUES(?,?)",category,name);product=db.queryForObject("SELECT id FROM catalog_product WHERE name=?",Long.class,name);
   db.update("INSERT INTO catalog_sku(product_id,name,specs,price,stock) VALUES(?,'sku','{}',1,3)",product);long sku=db.queryForObject("SELECT id FROM catalog_sku WHERE product_id=?",Long.class,product);
   db.update("INSERT INTO commerce_address(user_id,recipient,phone,detail) VALUES(?,'test','test','test')",actor);long address=db.queryForObject("SELECT id FROM commerce_address WHERE user_id=?",Long.class,actor);
   long order=((Number)((Map<?,?>)service.checkout(actor,Map.of("addressId",address,"items",List.of(Map.of("skuId",sku,"quantity",1)),"idempotencyKey",name,"expectedTotal",1),true)).get("id")).longValue();
   service.transition(actor,order,"pay",false);final long owner=actor;
   assertThrows(BusinessException.class,()->service.aftersale(owner,Map.of("orderId",order,"type","RETURN","reason","not shipped")));
   assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM commerce_aftersale WHERE order_id=?",Integer.class,order));
   service.ship(actor,order,Map.of("carrier","test","tracking","outbound"));
   if(received)service.transition(actor,order,"receive",false);
   service.aftersale(actor,Map.of("orderId",order,"type","RETURN","reason","return"));
   long sale=db.queryForObject("SELECT id FROM commerce_aftersale WHERE order_id=?",Long.class,order);
   service.aftersale(owner,Map.of("orderId",order,"type","RETURN","reason","return"));
   assertThrows(BusinessException.class,()->service.aftersale(owner,Map.of("orderId",order,"type","RETURN","reason","different")));
   assertThrows(BusinessException.class,()->service.revoke(owner+100000,sale));
   service.revoke(actor,sale);
   service.revoke(actor,sale);assertEquals("REVOKED",db.queryForObject("SELECT status FROM commerce_aftersale WHERE id=?",String.class,sale));
   service.aftersale(actor,Map.of("orderId",order,"type","RETURN","reason","retry"));
   assertEquals("REQUESTED",db.queryForObject("SELECT status FROM commerce_aftersale WHERE id=?",String.class,sale));
   service.audit(actor,sale,"approve");
   service.audit(actor,sale,"approve");
   assertThrows(BusinessException.class,()->service.revoke(owner,sale));
   assertThrows(BusinessException.class,()->service.aftersale(owner,Map.of("orderId",order,"type","RETURN","reason","retry")));
   service.returned(actor,sale,Map.of("tracking","inbound"));
   service.returned(actor,sale,Map.of("tracking"," inbound "));
   assertThrows(BusinessException.class,()->service.returned(owner+100000,sale,Map.of("tracking","inbound")));
   assertEquals("AFTERSALE_CHANGED",assertThrows(BusinessException.class,()->service.returned(owner,sale,Map.of("tracking","other"))).code());
   assertEquals("inbound",db.queryForObject("select tracking from commerce_aftersale where id=?",String.class,sale));
   if(received){
    var review=new org.springframework.transaction.support.TransactionTemplate(transactions);
    review.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
    var refund=new org.springframework.transaction.support.TransactionTemplate(transactions);
    refund.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    assertThrows(BusinessException.class,()->review.executeWithoutResult(tx->{
     assertEquals("COMPLETED",db.queryForObject("select status from commerce_order where id=?",String.class,order));
     refund.executeWithoutResult(inner->service.audit(owner,sale,"receive"));
     service.review(owner,Map.of("orderId",order,"skuId",sku,"rating",5,"content","too late"));
    }));
    assertEquals(0,db.queryForObject("select count(*) from commerce_review where order_id=?",Integer.class,order));
   }else service.audit(actor,sale,"receive");
   service.returned(actor,sale,Map.of("tracking","inbound"));
   service.audit(actor,sale,"receive");
   assertThrows(BusinessException.class,()->service.audit(owner,sale,"reject",Map.of("reason","too late")));
   assertEquals("REFUNDED",db.queryForObject("SELECT status FROM commerce_order WHERE id=?",String.class,order));
   assertEquals("REFUNDED",db.queryForObject("SELECT status FROM commerce_aftersale WHERE id=?",String.class,sale));
   assertEquals("REFUNDED",db.queryForObject("SELECT status FROM commerce_payment WHERE order_id=?",String.class,order));
   assertEquals(3,db.queryForObject("SELECT stock FROM catalog_sku WHERE id=?",Integer.class,sku));
   assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM commerce_stock_ledger WHERE order_id=? AND event='REFUNDED'",Integer.class,order));
  } finally {
   if(actor!=0){
    db.update("DELETE FROM commerce_review WHERE user_id=?",actor);
    db.update("DELETE FROM management_audit WHERE actor_id=?",actor);
    db.update("DELETE FROM commerce_stock_ledger WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",actor);
    db.update("DELETE FROM commerce_order_event WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",actor);
    db.update("DELETE FROM commerce_aftersale WHERE user_id=?",actor);db.update("DELETE FROM commerce_payment WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",actor);
    db.update("DELETE FROM commerce_item WHERE order_id IN(SELECT id FROM commerce_order WHERE user_id=?)",actor);db.update("DELETE FROM commerce_order WHERE user_id=?",actor);db.update("DELETE FROM commerce_address WHERE user_id=?",actor);
   }
   if(product!=0){db.update("DELETE FROM catalog_sku WHERE product_id=?",product);db.update("DELETE FROM catalog_product WHERE id=?",product);}
   if(category!=0)db.update("DELETE FROM catalog_category WHERE id=?",category);if(actor!=0)db.update("DELETE FROM mall_user WHERE id=?",actor);
  }
 }
 @Test void cartPagingAndRejectionContracts() throws Exception {
  try(var c=source.getConnection()){assertEquals("shiwu_mall_test",c.getCatalog());}
  String name="features"+System.nanoTime();long user=0,category=0,product=0;
  try {
   db.update("insert into mall_user(username,password_hash,nickname,role) values(?,'hash','test','ADMIN')",name);
   user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
   db.update("insert into catalog_category(name) values(?)",name);category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
   db.update("insert into catalog_product(category_id,name) values(?,?)",category,name);product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);
   db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,'sku','{}',1,100)",product);
   long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,product);final long actor=user;
   // 加购读过购物车后，另一事务已完成下架。旧快照不能据此新增商品。
   var shopping=new org.springframework.transaction.support.TransactionTemplate(transactions);
   shopping.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
   var withdraw=new org.springframework.transaction.support.TransactionTemplate(transactions);
   withdraw.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
   long productId=product;
   assertThrows(BusinessException.class,()->shopping.executeWithoutResult(tx->{
    assertEquals(1,db.queryForObject("select count(*) from catalog_product where id=? and enabled=true",Integer.class,productId));
    withdraw.executeWithoutResult(inner->db.update("update catalog_product set enabled=false where id=?",productId));
    service.addCart(actor,Map.of("skuId",sku,"quantity",1));
   }));
   assertEquals(0,db.queryForObject("select count(*) from commerce_cart where user_id=?",Integer.class,user));
   db.update("update catalog_product set enabled=true where id=?",product);
   service.cart(user,Map.of("skuId",sku,"quantity",5));service.addCart(user,Map.of("skuId",sku,"quantity",3));
   var cartRow=service.list(user,"cart").get(0);assertEquals(name,cartRow.get("product_name"));assertEquals("sku",cartRow.get("sku_name"));
   assertEquals(8,db.queryForObject("select quantity from commerce_cart where user_id=?",Integer.class,user));
   var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
   try {Callable<Object> add=()->{start.await();return service.addCart(actor,Map.of("skuId",sku,"quantity",1));};var a=pool.submit(add);var b=pool.submit(add);start.countDown();a.get(15,TimeUnit.SECONDS);b.get(15,TimeUnit.SECONDS);}finally{pool.shutdownNow();}
   assertEquals(10,db.queryForObject("select quantity from commerce_cart where user_id=?",Integer.class,user));
   service.cart(user,Map.of("skuId",sku,"quantity",99));
   var limit=assertThrows(BusinessException.class,()->service.addCart(actor,Map.of("skuId",sku,"quantity",1)));assertEquals("CART_LIMIT",limit.code());
   assertEquals(99,db.queryForObject("select quantity from commerce_cart where user_id=?",Integer.class,user));
   db.update("update catalog_sku set enabled=false where id=?",sku);
   assertThrows(BusinessException.class,()->service.cart(actor,Map.of("skuId",sku,"quantity",2)));
   assertEquals(99,db.queryForObject("select quantity from commerce_cart where user_id=?",Integer.class,user));
   service.cart(actor,Map.of("skuId",sku,"quantity",0));
   assertTrue(service.list(actor,"cart").isEmpty());
   for(int i=0;i<501;i++)db.update("insert into commerce_order(user_id,idempotency_key,address_snapshot,total,status) values(?,?,'{}',1,?)",user,name+i,i==0?"PAID":"COMPLETED");
   long oldest=db.queryForObject("select min(id) from commerce_order where user_id=?",Long.class,user);
   var all=(Map<?,?>)service.page(user,"orders",1,100,"",null,false);assertEquals(501L,all.get("total"));assertEquals(100,((List<?>)all.get("items")).size());
   assertEquals(1,((List<?>)((Map<?,?>)service.page(user,"orders",6,100,"",null,false)).get("items")).size());
   assertEquals(1L,((Map<?,?>)service.page(user,"orders",1,20,"PAID",oldest,true)).get("total"));
   var selected=(Map<?,?>)service.page(user,"orders",1,20,"PAID",oldest,false);assertEquals(1L,selected.get("total"));
   assertEquals(0L,((Map<?,?>)service.page(user+1000000,"orders",1,10,"",oldest,false)).get("total"));
   service.aftersale(user,Map.of("orderId",oldest,"type","REFUND","reason","customer reason"));
   long sale=db.queryForObject("select id from commerce_aftersale where order_id=?",Long.class,oldest);
   assertThrows(BusinessException.class,()->service.audit(actor,sale,"reject"));
   service.audit(user,sale,"reject",Map.of("reason","  manager reason  "));
   service.audit(actor,sale,"reject",Map.of("reason","manager reason"));
   assertThrows(BusinessException.class,()->service.audit(actor,sale,"reject",Map.of("reason","changed")));
   assertThrows(BusinessException.class,()->service.audit(actor,sale,"approve"));
   assertEquals("manager reason",db.queryForObject("select audit_reason from commerce_aftersale where id=?",String.class,sale));
   assertEquals("customer reason",db.queryForObject("select reason from commerce_aftersale where id=?",String.class,sale));
   assertEquals(1L,((Map<?,?>)service.page(user,"aftersales",1,20,"REJECTED",oldest,true)).get("total"));
   service.aftersale(user,Map.of("orderId",oldest,"type","REFUND","reason","retry"));
   assertNull(db.queryForObject("select audit_reason from commerce_aftersale where id=?",String.class,sale));
   assertEquals("REQUESTED",db.queryForObject("select status from commerce_aftersale where id=?",String.class,sale));
  } finally {
   if(user!=0){db.update("delete from management_audit where actor_id=?",user);db.update("delete from commerce_aftersale where user_id=?",user);db.update("delete from commerce_order where user_id=?",user);db.update("delete from commerce_cart where user_id=?",user);}
   if(product!=0){db.update("delete from catalog_sku where product_id=?",product);db.update("delete from catalog_product where id=?",product);}
   if(category!=0)db.update("delete from catalog_category where id=?",category);
   if(user!=0)db.update("delete from mall_user where id=?",user);
  }
 }
}
