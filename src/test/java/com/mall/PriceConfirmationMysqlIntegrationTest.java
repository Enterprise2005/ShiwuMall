package com.mall;

import com.mall.service.CommerceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import javax.sql.DataSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class PriceConfirmationMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("DB_NAME must be shiwu_mall_test before Spring startup");}
 @Autowired CommerceService service;
 @Autowired JdbcTemplate db;
 @Autowired com.mall.mapper.CatalogMapper catalog;
 @Autowired DataSource source;

 private record Fixture(long user,long address,long product,long sku,String name){}
 private Fixture checkoutFixture()throws Exception{
  try(var connection=source.getConnection()){assertEquals("shiwu_mall_test",connection.getCatalog());}
  String name="price"+System.nanoTime();
  db.update("insert into mall_user(username,password_hash,nickname) values(?,'hash','test')",name);
  long user=db.queryForObject("select id from mall_user where username=?",Long.class,name);
  db.update("insert into commerce_address(user_id,recipient,phone,detail) values(?,'test','13800000000','test')",user);
  long address=db.queryForObject("select id from commerce_address where user_id=?",Long.class,user);
  db.update("insert into catalog_category(name) values(?)",name);
  long category=db.queryForObject("select id from catalog_category where name=?",Long.class,name);
  db.update("insert into catalog_product(category_id,name) values(?,?)",category,name);
  long product=db.queryForObject("select id from catalog_product where name=?",Long.class,name);
  db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,?,'{}',10,3)",product,name);
  long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,product);
  return new Fixture(user,address,product,sku,name);
 }

 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"pay","cancel","close"})
 @Transactional void missingReservationCannotAdvanceOrder(String action)throws Exception{
  var f=checkoutFixture();
  var body=Map.<String,Object>of("addressId",f.address(),"idempotencyKey",f.name(),"expectedTotal",10,
    "items",List.of(Map.of("skuId",f.sku(),"quantity",1)));
  var order=(Map<?,?>)service.checkout(f.user(),body,true);
  long id=((Number)order.get("id")).longValue();
  db.update("update catalog_sku set reserved=0 where id=?",f.sku());
  var error=assertThrows(com.mall.exception.BusinessException.class,()->service.transition(f.user(),id,action,false));
  assertEquals("INVENTORY_CONFLICT",error.code());
  assertEquals("UNPAID",db.queryForObject("select status from commerce_order where id=?",String.class,id));
  assertEquals(3,db.queryForObject("select stock from catalog_sku where id=?",Integer.class,f.sku()));
  assertEquals(0,db.queryForObject("select count(*) from commerce_payment where order_id=?",Integer.class,id));
  assertEquals(1,db.queryForObject("select count(*) from commerce_stock_ledger where order_id=?",Integer.class,id));
 }
 @Test @Transactional void changedPriceRequiresConfirmationWithoutMutatingCheckoutState() throws Exception {
  var fixture=checkoutFixture();
  long user=fixture.user(),address=fixture.address(),product=fixture.product(),sku=fixture.sku();
  String name=fixture.name();
  service.cart(user,Map.of("skuId",sku,"quantity",1));
  var body=new HashMap<String,Object>(Map.of("addressId",address,"idempotencyKey",name,"items",List.of(Map.of("skuId",sku,"quantity",1))));
  var quote=(Map<?,?>)service.checkout(user,body,false);
  body.put("expectedTotal",quote.get("total"));
  assertNotNull(quote.get("quoteFingerprint"));
  body.put("quoteFingerprint",quote.get("quoteFingerprint"));
  service.editAddress(user,address,Map.of("recipient","test","phone","13800000000","detail","different"));
  assertEquals("QUOTE_CHANGED",assertThrows(com.mall.exception.BusinessException.class,()->service.checkout(user,body,true)).code());
  service.editAddress(user,address,Map.of("recipient","test","phone","13800000000","detail","test"));
  catalog.saveSku(sku,new com.mall.pojo.CatalogRequests.Sku(product,name,"{\"color\":\"red\"}",new java.math.BigDecimal("10"),3,true));
  assertEquals("QUOTE_CHANGED",assertThrows(com.mall.exception.BusinessException.class,()->service.checkout(user,body,true)).code());

  catalog.saveSku(sku,new com.mall.pojo.CatalogRequests.Sku(product,name,"{}",new java.math.BigDecimal("20"),3,true));
  var changed=assertThrows(com.mall.exception.BusinessException.class,()->service.checkout(user,body,true));
  assertEquals(409,changed.status());assertEquals("PRICE_CHANGED",changed.code());
  assertEquals(0,db.queryForObject("select count(*) from commerce_order where user_id=?",Integer.class,user));
  assertEquals(0,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));
  assertEquals(0,db.queryForObject("select count(*) from commerce_stock_ledger where sku_id=?",Integer.class,sku));
  assertEquals(1,db.queryForObject("select count(*) from commerce_cart where user_id=? and sku_id=?",Integer.class,user,sku));
  body.remove("expectedTotal");
  assertEquals(400,assertThrows(com.mall.exception.BusinessException.class,()->service.checkout(user,body,true)).status());
  for(Object invalid:List.of("", "not money", "NaN", "-1", "0.001", "10000000000",Map.of("amount",20))){
   body.put("expectedTotal",invalid);
   assertEquals(400,assertThrows(com.mall.exception.BusinessException.class,()->service.checkout(user,body,true)).status());
  }
  var refreshedQuote=(Map<?,?>)service.checkout(user,body,false);
  body.put("expectedTotal",refreshedQuote.get("total"));
  body.put("quoteFingerprint",refreshedQuote.get("quoteFingerprint"));
  // 另一页面在报价后又加入两件。首次下单只消费一件，重试不能重复扣减。
  service.addCart(user,Map.of("skuId",sku,"quantity",2));
  var order=(Map<?,?>)service.checkout(user,body,true);
  String cartQty="select coalesce(sum(quantity),0) from commerce_cart where user_id=? and sku_id=?";
  assertEquals(2,db.queryForObject(cartQty,Integer.class,user,sku));
  assertEquals(0,new java.math.BigDecimal("20").compareTo((java.math.BigDecimal)order.get("total")));
  catalog.saveSku(sku,new com.mall.pojo.CatalogRequests.Sku(product,name,"{}",new java.math.BigDecimal("30"),3,true));
  body.remove("expectedTotal");
  assertEquals(order.get("id"),((Map<?,?>)service.checkout(user,body,true)).get("id"));
  assertEquals(2,db.queryForObject(cartQty,Integer.class,user,sku));
  assertEquals(1,db.queryForObject("select reserved from catalog_sku where id=?",Integer.class,sku));
  catalog.saveSku(sku,new com.mall.pojo.CatalogRequests.Sku(product,name,"{}",new java.math.BigDecimal("10"),3,true));
  body.remove("quoteFingerprint"); // 老客户端仍可按总额确认。
  body.put("idempotencyKey",name+"equal");body.put("expectedTotal","10.00");
  var equal=(Map<?,?>)service.checkout(user,body,true);
  assertEquals(0,new java.math.BigDecimal("10").compareTo((java.math.BigDecimal)equal.get("total")));
  body.put("idempotencyKey",name+"?");service.checkout(user,body,true);
  assertEquals(0,db.queryForObject(cartQty,Integer.class,user,sku));
  for(char malformed:new char[]{0xD800,0xDC00}){
   body.put("idempotencyKey",name+malformed);
   assertEquals(400,assertThrows(com.mall.exception.BusinessException.class,()->service.checkout(user,body,true)).status(),"Malformed UTF-16 must not alias the question-mark order key");
  }
  assertEquals(3,db.queryForObject("SELECT COUNT(*) FROM commerce_order WHERE user_id=?",Integer.class,user));
 }
}
