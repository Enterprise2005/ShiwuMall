package com.mall;
import com.mall.mapper.CatalogMapper;
import com.mall.pojo.CatalogRequests;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.annotation.Transactional;
import javax.sql.DataSource;
import java.net.URI;
import java.net.http.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class CatalogMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("MYSQL tests require DB_NAME=shiwu_mall_test before context startup");}
 @Autowired CatalogMapper mapper;
 @Autowired com.mall.service.CatalogService service;
 @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @Autowired DataSource source;
 @LocalServerPort int port;
 @Test @Transactional void catalogPageLooksAheadWithoutSkippingOrDuplicatingProducts()throws Exception{
  requireTestDatabase();
  String name="fullPage"+System.nanoTime();
  jdbc.update("insert into catalog_category(name) values(?)",name);
  long category=jdbc.queryForObject("select id from catalog_category where name=?",Long.class,name);
  for(int i=1;i<=25;i++){
   jdbc.update("insert into catalog_product(name,category_id) values(?,?)",name+i,category);
   long product=mapper.lastInsertId();
   jdbc.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,'sku','{}',?,1)",product,i);
   if(i==24)assertFalse(service.products(name,category,1,"price_asc").hasNext());
  }
  var first=service.products(name,category,1,"price_asc");
  var last=service.products(name,category,2,"price_asc");
  assertEquals(24,first.items().size());
  assertTrue(first.hasNext());
  assertEquals(name+24,first.items().get(23).get("name"));
  assertFalse(last.hasNext());
  assertEquals(1,last.items().size());
  assertEquals(name+25,last.items().get(0).get("name"));
 }
 void requireTestDatabase()throws Exception{try(var c=source.getConnection()){assertEquals("shiwu_mall_test",c.getCatalog(),"integration tests require isolated test database");}}
 @Test void productCreationDuringCategoryDeletionReturnsBusinessConflict()throws Exception {
  requireTestDatabase();String name="deletedCategory"+System.nanoTime();
  jdbc.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,'test','test','ADMIN')",name);
  long actor=jdbc.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
  jdbc.update("INSERT INTO catalog_category(name) VALUES(?)",name);
  long category=jdbc.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name);
  var validated=new java.util.concurrent.CountDownLatch(1);var started=new java.util.concurrent.CountDownLatch(1);
  var observed=(CatalogMapper)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CatalogMapper.class},(p,m,args)->{
   try{Object result=m.invoke(mapper,args);if(m.getName().equals("categories"))validated.countDown();return result;}
   catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
  });
  var pool=java.util.concurrent.Executors.newSingleThreadExecutor();
  try(var deleting=source.getConnection()) {
   deleting.setAutoCommit(false);
   try(var statement=deleting.prepareStatement("DELETE FROM catalog_category WHERE id=?")){statement.setLong(1,category);assertEquals(1,statement.executeUpdate());}
   var creating=pool.submit(()->{
    started.countDown();var tx=new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(source));
    return tx.execute(status->{try{new com.mall.service.impl.CatalogServiceImpl(observed).product(actor,null,new CatalogRequests.Product(category,name,"test",true));return "SAVED";}catch(com.mall.exception.BusinessException e){return e.code();}});
   });
   assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS));validated.await(2,java.util.concurrent.TimeUnit.SECONDS);
   deleting.commit();
   assertEquals("CATEGORY_INVALID",creating.get(15,java.util.concurrent.TimeUnit.SECONDS));
  } finally {
   pool.shutdownNow();assertTrue(pool.awaitTermination(15,java.util.concurrent.TimeUnit.SECONDS));
   jdbc.update("DELETE FROM management_audit WHERE actor_id=?",actor);
   jdbc.update("DELETE FROM catalog_product WHERE name=?",name);jdbc.update("DELETE FROM catalog_category WHERE id=?",category);jdbc.update("DELETE FROM mall_user WHERE id=?",actor);
  }
 }
 @Test void concurrentOppositeParentChangesCannotCreateCycle()throws Exception {
  requireTestDatabase();String name="categoryRace"+System.nanoTime();
  jdbc.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,'test','test','ADMIN')",name);
  long actor=jdbc.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
  service.category(actor,null,new CatalogRequests.Category(name+"A",null));
  service.category(actor,null,new CatalogRequests.Category(name+"B",null));
  long a=jdbc.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name+"A");
  long b=jdbc.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name+"B");
  var start=new java.util.concurrent.CountDownLatch(1);
  var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
  try {
   var results=new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
   for(long child:new long[]{a,b})results.add(pool.submit(()->{
    start.await();try{service.category(actor,child,new CatalogRequests.Category(name+child,child==a?b:a));return true;}
    catch(com.mall.exception.BusinessException e){assertEquals("CATEGORY_INVALID",e.code());return false;}
   }));
   start.countDown();int successes=0;for(var result:results)if(result.get(15,java.util.concurrent.TimeUnit.SECONDS))successes++;
   assertEquals(1,successes);
   Long parentA=jdbc.queryForObject("SELECT parent_id FROM catalog_category WHERE id=?",Long.class,a);
   Long parentB=jdbc.queryForObject("SELECT parent_id FROM catalog_category WHERE id=?",Long.class,b);
   assertTrue(parentA==null&&Long.valueOf(a).equals(parentB)||parentB==null&&Long.valueOf(b).equals(parentA));
  } finally {
   pool.shutdownNow();
   jdbc.update("UPDATE catalog_category SET parent_id=NULL WHERE id IN (?,?)",a,b);
   jdbc.update("DELETE FROM catalog_category WHERE id IN (?,?)",a,b);
   jdbc.update("DELETE FROM management_audit WHERE actor_id=?",actor);
   jdbc.update("DELETE FROM mall_user WHERE id=?",actor);
  }
 }
 @Test @Transactional void stockCannotDropBelowReservationAndPriceSortIsStable()throws Exception {
  requireTestDatabase();mapper.category(null,new CatalogRequests.Category("integration category",null));var categories=mapper.categories();long categoryId=((Number)categories.get(categories.size()-1).get("id")).longValue();mapper.saveProduct(null,new CatalogRequests.Product(categoryId,"integration product","transactional test",true));var products=mapper.products("integration product",categoryId,true,0,"default");long fixtureId=((Number)products.get(0).get("id")).longValue();mapper.saveSku(null,new CatalogRequests.Sku(fixtureId,"test SKU","{}",new BigDecimal("1.00"),5,true));var rows=mapper.products(null,null,false,0,"price_asc");assertFalse(rows.isEmpty());BigDecimal last=BigDecimal.ZERO;for(var row:rows){var price=(BigDecimal)row.get("price");assertTrue(price.compareTo(last)>=0);last=price;}
  long product=((Number)rows.get(0).get("id")).longValue();var sku=mapper.skus(product).get(0);long id=((Number)sku.get("id")).longValue();int stock=((Number)sku.get("stock")).intValue();assertEquals(0,mapper.adjust(id,-stock-1));assertEquals(1,mapper.adjust(id,-stock));assertEquals(0,mapper.adjust(id,-1));assertEquals(0,((Number)mapper.skus(product).get(0).get("stock")).intValue());
 }
 @Test @Transactional void literalSearchAndAvailablePricesMatchTheDetailPage()throws Exception {
  requireTestDatabase();
  String name="pricing"+System.nanoTime();
  jdbc.update("insert into mall_user(username,password_hash,nickname) values(?,'test','test')",name);
  long user=jdbc.queryForObject("select id from mall_user where username=?",Long.class,name);
  mapper.category(null,new CatalogRequests.Category(name,null));
  long category=jdbc.queryForObject("select id from catalog_category where name=?",Long.class,name);
  mapper.saveProduct(null,new CatalogRequests.Product(category,name+"10%_off","test",true));
  long product=jdbc.queryForObject("select id from catalog_product where category_id=?",Long.class,category);
  mapper.saveSku(null,new CatalogRequests.Sku(product,"last unit","{}",new BigDecimal("1.00"),1,true));
  jdbc.update("update catalog_sku set reserved=1 where product_id=?",product);
  mapper.saveSku(null,new CatalogRequests.Sku(product,"available","{}",new BigDecimal("5.00"),1,true));
  mapper.favorite(user,product);
  assertEquals(new BigDecimal("5.00"),mapper.products("%_",category,false,0,"price_asc").get(0).get("price"));
  assertEquals(new BigDecimal("5.00"),mapper.favorites(user).get(0).get("price"));
  assertTrue(mapper.products("10%off",category,false,0,"default").isEmpty());
  assertTrue(mapper.products("10__off",category,false,0,"default").isEmpty());
  mapper.disable(product);
  var saved=mapper.favorites(user).get(0);
  assertNull(saved.get("price"));
  assertEquals(product,((Number)saved.get("id")).longValue());
 }
 @Test @Transactional void productsWithoutEnabledVariantsAreNotListed()throws Exception {
  requireTestDatabase();String name="unavailable"+System.nanoTime();
  mapper.category(null,new CatalogRequests.Category(name,null));var all=mapper.categories();long category=((Number)all.get(all.size()-1).get("id")).longValue();
  mapper.saveProduct(null,new CatalogRequests.Product(category,name,"test",true));
  long product=((Number)mapper.products(name,category,true,0,"default").get(0).get("id")).longValue();
  assertTrue(mapper.products(name,category,false,0,"default").isEmpty());
  mapper.saveSku(null,new CatalogRequests.Sku(product,"variant","{}",new BigDecimal("2.00"),4,true));
  assertEquals(1,mapper.products(name,category,false,0,"default").size());
  long sku=((Number)mapper.skus(product).get(0).get("id")).longValue();
  mapper.saveSku(sku,new CatalogRequests.Sku(product,"variant","{}",new BigDecimal("2.00"),4,false));
  assertTrue(mapper.products(name,category,false,0,"default").isEmpty());
  assertEquals(1,mapper.products(name,category,true,0,"default").size());
 }
 @Test void publicReadAndAdminSessionAndCsrfBoundaries()throws Exception{
  requireTestDatabase();var client=HttpClient.newHttpClient();assertEquals(200,get(client,"/api/products").statusCode());assertEquals(401,get(client,"/api/admin/catalog/products").statusCode());var response=client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/admin/catalog/products")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),HttpResponse.BodyHandlers.ofString());assertEquals(403,response.statusCode());assertTrue(response.body().contains("CSRF_INVALID"));
 }
 HttpResponse<String> get(HttpClient c,String path)throws Exception{return c.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).GET().build(),HttpResponse.BodyHandlers.ofString());}
 @Test @Transactional void laterParentIsValidAndDraftImagesRequireAdmin()throws Exception{
  requireTestDatabase();String name="catalog"+System.nanoTime();
  jdbc.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,'test','test','ADMIN')",name);
  long actor=jdbc.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
  service.category(actor,null,new CatalogRequests.Category(name+"A",null));
  service.category(actor,null,new CatalogRequests.Category(name+"B",null));
  long a=jdbc.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name+"A");
  long b=jdbc.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name+"B");
  service.category(actor,a,new CatalogRequests.Category(name+"A",b));
  assertEquals(b,jdbc.queryForObject("SELECT parent_id FROM catalog_category WHERE id=?",Long.class,a));
  assertThrows(com.mall.exception.BusinessException.class,()->service.category(actor,b,new CatalogRequests.Category(name+"B",a)));
  mapper.saveProduct(null,new CatalogRequests.Product(a,name,"draft",false));
  long product=((Number)mapper.products(name,a,true,0,"default").get(0).get("id")).longValue();
  byte[] image={1,2,3};mapper.image(product,"image/png",image);
  long imageId=((Number)mapper.images(product).get(0).get("id")).longValue();
  assertThrows(com.mall.exception.BusinessException.class,()->service.image(imageId));
  assertArrayEquals(image,(byte[])service.adminImage(actor,imageId).get("data"));
  jdbc.update("INSERT INTO mall_user(username,password_hash,nickname) VALUES(?,'test','test')",name+"user");
  long ordinary=jdbc.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name+"user");
  assertThrows(com.mall.exception.BusinessException.class,()->service.adminImage(ordinary,imageId));
 }

}
