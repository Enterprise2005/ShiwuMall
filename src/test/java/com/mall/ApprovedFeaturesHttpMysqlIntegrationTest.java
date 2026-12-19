package com.mall;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class ApprovedFeaturesHttpMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @LocalServerPort int port; @Autowired JdbcTemplate db; @Autowired ObjectMapper json;
 final Set<String> sessions=new HashSet<>();
 class Browser {
  final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
  final HttpClient client=HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).build();
  String token;
  JsonNode call(String method,String path,Object body,int status) throws Exception {
   var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api"+path)).timeout(Duration.ofSeconds(30));
   if(token!=null)request.header("X-CSRF-Token",token);
   if(body!=null)request.header("Content-Type","application/json");
   request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
   var response=client.send(request.build(),HttpResponse.BodyHandlers.ofString());
   for(var cookie:cookies.getCookieStore().getCookies())if(cookie.getName().equals("SHIWU_MALL_SESSION"))sessions.add(new String(Base64.getDecoder().decode(cookie.getValue()),StandardCharsets.UTF_8));
   assertEquals(status,response.statusCode(),path+": "+response.body());
   return json.readTree(response.body()).path("data");
  }
  void csrf() throws Exception {token=call("GET","/auth/csrf",null,200).path("token").asText();assertFalse(token.isBlank());}
  void login(String name,String password) throws Exception {csrf();call("POST","/auth/login",Map.of("username",name,"password",password),200);csrf();}
  void register(String name,String password) throws Exception {csrf();call("POST","/auth/register",Map.of("username",name,"password",password,"nickname",name),200);csrf();}
 }
 @Test void rejectsOversizedJsonWithAndWithoutContentLength() throws Exception {
  var browser=new Browser();
  try {
   browser.csrf();
   for(int extra : new int[]{0,1}) {
    byte[] bytes=("{}"+" ".repeat(1048574+extra)).getBytes(StandardCharsets.UTF_8);
    for(boolean chunked : new boolean[]{false,true}) {
     var body=chunked?HttpRequest.BodyPublishers.ofInputStream(()->new java.io.ByteArrayInputStream(bytes))
                     :HttpRequest.BodyPublishers.ofByteArray(bytes);
     var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/auth/register"))
       .timeout(Duration.ofSeconds(15)).header("Content-Type","application/json")
       .header("X-CSRF-Token",browser.token).POST(body).build();
     var response=browser.client.send(req,HttpResponse.BodyHandlers.ofString());
     assertEquals(extra==0?400:413,response.statusCode(),response.body());
     if(extra==1)assertEquals("REQUEST_TOO_LARGE",json.readTree(response.body()).path("code").asText());
    }
   }
  } finally {
   for(String session:sessions)db.update("delete from SPRING_SESSION where SESSION_ID=?",session);
  }
 }
 @Test void approvedFeaturesWorkThroughRealHttpSessions() throws Exception {
  assertEquals("shiwu_mall_test",db.queryForObject("select database()",String.class));
  String prefix="http"+System.nanoTime(),adminName=prefix+"a",userName=prefix+"u",otherName=prefix+"o",password="http-test-password";
  long parent=0,child=0,empty=0,product=0;Boolean guideEnabled=null;
  try {
   db.update("insert into mall_user(username,password_hash,nickname,role) values(?,?,?,'ADMIN')",adminName,new BCryptPasswordEncoder(4).encode(password),adminName);
   var admin=new Browser();admin.login(adminName,password);
   var user=new Browser();user.register(userName,password);
   var other=new Browser();other.register(otherName,password);
   long target=db.queryForObject("select id from mall_user where username=?",Long.class,userName);
   admin.call("PATCH","/admin/users/"+target,Map.of(),400);
   admin.call("PATCH","/admin/users/"+target,Collections.singletonMap("enabled",null),400);
   assertEquals(1,db.queryForObject("select enabled from mall_user where id=?",Integer.class,target));
   user.call("GET","/auth/me",null,200);
   db.update("insert into catalog_category(name) values(?)",prefix+"parent");parent=db.queryForObject("select id from catalog_category where name=?",Long.class,prefix+"parent");
   db.update("insert into catalog_category(name,parent_id) values(?,?)",prefix+"child",parent);child=db.queryForObject("select id from catalog_category where name=?",Long.class,prefix+"child");
   db.update("insert into catalog_category(name) values(?)",prefix+"empty");empty=db.queryForObject("select id from catalog_category where name=?",Long.class,prefix+"empty");
   admin.call("PUT","/admin/catalog/categories/"+child,Map.of("name",prefix+"renamed","parentId",parent),200);
   assertEquals(parent,db.queryForObject("select parent_id from catalog_category where id=?",Long.class,child));
   admin.call("DELETE","/admin/catalog/categories/"+parent,null,409);
   admin.call("DELETE","/admin/catalog/categories/"+empty,null,200);
   db.update("insert into catalog_product(category_id,name,description) values(?,?,'台灯 HTTP fixture')",child,prefix+"台灯");product=db.queryForObject("select id from catalog_product where category_id=?",Long.class,child);
   db.update("insert into catalog_sku(product_id,name,specs,price,stock) values(?,'台灯','{}',100,20)",product);long sku=db.queryForObject("select id from catalog_sku where product_id=?",Long.class,product);
   user.call("POST","/cart",Map.of("skuId",sku,"quantity",5),200);
   var cart=user.call("POST","/cart/add",Map.of("skuId",sku,"quantity",3),200);assertEquals(8,cart.get(0).path("quantity").asInt());
   user.call("POST","/addresses",Map.of("recipient",Map.of("name","test"),"phone","13800000000","detail","HTTP fixture"),400);
   user.call("POST","/addresses",Map.of("recipient","test","phone","13800000000","detail","HTTP fixture","isDefault","true"),400);
   assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM commerce_address a JOIN mall_user u ON u.id=a.user_id WHERE u.username=?",Integer.class,userName));
   var addresses=user.call("POST","/addresses",Map.of("recipient","test","phone","13800000000","detail","HTTP fixture","isDefault",true),200);long address=addresses.get(0).path("id").asLong();
   user.call("POST","/addresses",Map.of("recipient","other","phone","13800000001","detail","other","isDefault",true),200);
   db.update("update commerce_address set recipient='new recipient' where id=?",address);
   admin.call("PUT","/addresses/"+address+"/default",null,400);
   user.call("PUT","/addresses/"+address+"/default",null,200);
   user.call("PUT","/addresses/"+address+"/default",null,200);
   user.call("PUT","/addresses/0/default",null,400);
   assertEquals("new recipient",db.queryForObject("select recipient from commerce_address where id=? and is_default",String.class,address));
   assertEquals(1,db.queryForObject("select count(*) from commerce_address where user_id=(select user_id from commerce_address where id=?) and is_default",Integer.class,address));
   var body=new HashMap<String,Object>(Map.of("addressId",address,"items",List.of(Map.of("skuId",sku,"quantity",1))));
   assertEquals(100,user.call("POST","/checkout",body,200).path("total").asInt());
   body.put("idempotencyKey",prefix);body.put("expectedTotal",100);
   long order=user.call("POST","/orders",body,200).path("id").asLong();
   user.call("POST","/orders/"+order+"/pay",null,200);
   var page=user.call("GET","/orders",null,200);assertEquals(1,page.path("page").asInt());assertEquals(10,page.path("pageSize").asInt());assertTrue(page.path("items").isArray());
   var adminPage=admin.call("GET","/admin/commerce/orders?status=PAID&orderId="+order,null,200);
   assertEquals(1,adminPage.path("total").asInt());
   var summary=adminPage.path("items").get(0);
   assertEquals(order,summary.path("id").asLong());
   assertFalse(summary.has("address_snapshot"));
   assertFalse(summary.has("idempotency_key"));
   var adminDetail=admin.call("GET","/admin/commerce/orders/"+order,null,200);
   assertTrue(adminDetail.path("address_snapshot").asText().contains("HTTP fixture"));
   assertEquals(0,other.call("GET","/orders?orderId="+order,null,200).path("total").asInt());
   user.call("GET","/admin/commerce/orders",null,403);
   var original=user.call("GET","/products?categoryId="+child,null,200);
   var window=user.call("GET","/products?categoryId="+child+"&includeHasNext=true",null,200);
   assertTrue(original.isArray());
   assertEquals(1,original.size());
   assertEquals(original,window.path("items"));
   assertTrue(window.path("hasNext").isBoolean());
   assertFalse(window.path("hasNext").asBoolean());
   user.call("GET","/admin/catalog/inventory-audit?productId="+product,null,403);
   assertTrue(admin.call("GET","/admin/catalog/inventory-audit?productId="+product,null,200).isEmpty());
   user.call("GET","/admin/knowledge?page=1",null,403);
   assertTrue(admin.call("GET","/admin/knowledge",null,200).isArray());
   var knowledge=admin.call("GET","/admin/knowledge?page=1&pageSize=20",null,200);
   assertTrue(knowledge.path("items").isArray());
   assertEquals(20,knowledge.path("pageSize").asInt());
   admin.call("GET","/admin/knowledge?page=0",null,400);
   long sale=user.call("POST","/aftersales",Map.of("orderId",order,"type","REFUND","reason","customer request"),200).get(0).path("id").asLong();
   assertEquals(1,admin.call("GET","/admin/commerce/aftersales?status=REQUESTED&orderId="+order,null,200).path("total").asInt());
   admin.call("POST","/admin/commerce/aftersales/"+sale+"/reject",Map.of(),400);
   admin.call("POST","/admin/commerce/aftersales/"+sale+"/reject",Map.of("reason","  manager explanation  "),200);
   var sales=user.call("GET","/aftersales",null,200);assertEquals("manager explanation",sales.get(0).path("audit_reason").asText());assertEquals("customer request",sales.get(0).path("reason").asText());
   sales=user.call("POST","/aftersales",Map.of("orderId",order,"type","REFUND","reason","retry request"),200);assertTrue(sales.get(0).path("audit_reason").isMissingNode()||sales.get(0).path("audit_reason").isNull());
   guideEnabled=db.queryForObject("select enabled from guide_config where id=1",Boolean.class);db.update("update guide_config set enabled=false where id=1");
   var chat=user.call("POST","/chat",Map.of("message","推荐200元以内的台灯","categoryId",child),200);
   var mine=user.call("POST","/chat",Map.of("message","查一下我的订单","budget",200),200);
   assertTrue(mine.path("products").isArray()&&mine.path("products").isEmpty());
   assertEquals(order,mine.path("orders").get(0).path("id").asLong());
   assertTrue(chat.path("degraded").asBoolean());assertEquals(200,chat.path("filters").path("budget").asInt());assertEquals(child,chat.path("filters").path("categoryId").asLong());
   assertTrue(chat.path("products").isArray());assertFalse(chat.path("products").isEmpty());
   boolean found=false;for(var candidate:chat.path("products"))if(candidate.path("id").asLong()==product){found=true;assertEquals(100,candidate.path("price").asInt());}assertTrue(found);
  } finally {
   if(guideEnabled!=null)db.update("update guide_config set enabled=? where id=1",guideEnabled);
   for(String session:sessions)db.update("delete from SPRING_SESSION where SESSION_ID=?",session);
   for(String name:List.of(adminName,userName,otherName)){
    var ids=db.queryForList("select id from mall_user where username=?",Long.class,name);
    for(long id:ids){
     db.update("delete from guide_chat where user_id=?",id);
     db.update("delete from management_audit where actor_id=?",id);
     db.update("delete from commerce_stock_ledger where order_id in (select id from commerce_order where user_id=?)",id);
     db.update("delete from commerce_order_event where order_id in (select id from commerce_order where user_id=?)",id);
     db.update("delete from commerce_aftersale where user_id=?",id);
     db.update("delete from commerce_payment where order_id in (select id from commerce_order where user_id=?)",id);
     db.update("delete from commerce_item where order_id in (select id from commerce_order where user_id=?)",id);
     db.update("delete from commerce_order where user_id=?",id);
     db.update("delete from commerce_cart where user_id=?",id);
     db.update("delete from commerce_address where user_id=?",id);
     db.update("delete from mall_user where id=?",id);
    }
   }
   if(product!=0){db.update("delete from catalog_image where product_id=?",product);db.update("delete from catalog_sku where product_id=?",product);db.update("delete from catalog_product where id=?",product);}
   if(child!=0)db.update("delete from catalog_category where id=?",child);
   if(empty!=0)db.update("delete from catalog_category where id=?",empty);
   if(parent!=0)db.update("delete from catalog_category where id=?",parent);
  }
 }
}
