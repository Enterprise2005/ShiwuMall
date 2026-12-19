package com.mall;
import com.mall.mapper.GuideMapper;
import com.mall.mapper.UserMapper;
import com.mall.pojo.GuideRequests;
import com.mall.service.GuideService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class GuideMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("MYSQL tests require isolated test database");}
 @Autowired com.mall.service.impl.GuideChatStore store;
 @Autowired GuideService guide;
 @Autowired GuideMapper mapper;
 @Autowired UserMapper users;
 @Autowired JdbcTemplate jdbc;
 @Test @Transactional void multipleValidKnowledgeArticlesCanBeSavedInChat(){
  jdbc.update("UPDATE guide_config SET enabled=false WHERE id=1");
  String username="guide"+System.nanoTime();users.insert(username,"unused-test-hash","测试用户");long user=users.findByUsername(username).id();
  String content="配".repeat(12000);
  mapper.addKnowledge(new GuideRequests.Knowledge("配送测试一",content,"PUBLISHED"));
  mapper.addKnowledge(new GuideRequests.Knowledge("配送测试二",content,"PUBLISHED"));
  var result=guide.ask(user,new GuideRequests.Chat("配送",null,null,null));
  String answer=result.get("answer").toString();assertTrue(answer.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>65535);
  var history=mapper.chat(user);assertEquals(2,history.size());assertEquals(answer,history.get(1).get("content"));
 }
 private long chatUser(){String name="chat"+System.nanoTime();users.insert(name,"unused-test-hash","测试用户");return users.findByUsername(name).id();}
 private void deleteChatUser(long user){mapper.clear(user);jdbc.update("DELETE FROM mall_user WHERE id=?",user);}
 @Test void failedSecondMessageRollsBackFirst(){long user=chatUser();try{assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->store.save(user,0,"question",null));assertTrue(mapper.chat(user).isEmpty());}finally{deleteChatUser(user);}}
 @Test void clearRejectsAnOlderInFlightAnswer(){long user=chatUser();try{long version=mapper.chatVersion(user);store.save(user,version,"before","answer");store.clear(user);var failure=assertThrows(com.mall.exception.BusinessException.class,()->store.save(user,version,"stale","answer"));assertEquals("CHAT_CLEARED",failure.code());assertTrue(mapper.chat(user).isEmpty());store.save(user,mapper.chatVersion(user),"after","answer");assertEquals(2,mapper.chat(user).size());}finally{deleteChatUser(user);}}
 @Test void concurrentSavesKeepMessagePairsTogether() throws Exception {
  long user=chatUser();var pool=java.util.concurrent.Executors.newFixedThreadPool(2);var start=new java.util.concurrent.CountDownLatch(1);
  try{
   var first=pool.submit(()->{start.await();store.save(user,0,"q1","a1");return null;});
   var second=pool.submit(()->{start.await();store.save(user,0,"q2","a2");return null;});start.countDown();
   first.get(10,java.util.concurrent.TimeUnit.SECONDS);second.get(10,java.util.concurrent.TimeUnit.SECONDS);
   var rows=mapper.chat(user);assertEquals(4,rows.size());
   for(int n=0;n<4;n+=2){assertEquals("user",rows.get(n).get("role"));assertEquals("assistant",rows.get(n+1).get("role"));assertEquals(rows.get(n).get("content").toString().substring(1),rows.get(n+1).get("content").toString().substring(1));}
  }finally{pool.shutdownNow();assertTrue(pool.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS));deleteChatUser(user);}
 }
 @Test void historyTrimmingAndClearingAreIsolatedAcrossAccounts()throws Exception{
  long first=chatUser(),second=chatUser();
  var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
  var start=new java.util.concurrent.CountDownLatch(1);
  try{
   var writer=pool.submit(()->{
    start.await();
    for(int i=0;i<60;i++)store.save(first,0,"q"+i,"a"+i);
    return null;
   });
   var other=pool.submit(()->{
    start.await();
    for(int i=0;i<20;i++){
     store.save(second,i,"other","reply");
     store.clear(second);
    }
    return null;
   });
   start.countDown();
   writer.get(30,java.util.concurrent.TimeUnit.SECONDS);
   other.get(30,java.util.concurrent.TimeUnit.SECONDS);
   assertTrue(mapper.chat(second).isEmpty());
   assertEquals(100,jdbc.queryForObject("select count(*) from guide_chat where user_id=?",Integer.class,first));
   var rows=mapper.chat(first);
   assertEquals(30,rows.size());
   assertEquals("q45",rows.get(0).get("content"));
   assertEquals("a59",rows.get(29).get("content"));
  }finally{
   pool.shutdownNow();
   assertTrue(pool.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS));
   deleteChatUser(first);
   deleteChatUser(second);
  }
 }
 @Test @Transactional void naturalLanguageBudgetAndCategoryRestrictRealRecall(){
  jdbc.update("UPDATE guide_config SET enabled=false WHERE id=1");long user=chatUser();String name="照明"+System.nanoTime();
  jdbc.update("INSERT INTO catalog_category(name) VALUES(?)",name);long category=jdbc.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name);
  var expected=new java.util.HashSet<Long>();for(int price:java.util.List.of(100,300)){
   String productName=name+price+"台灯";jdbc.update("INSERT INTO catalog_product(category_id,name) VALUES(?,?)",category,productName);long product=jdbc.queryForObject("SELECT id FROM catalog_product WHERE name=?",Long.class,productName);
   jdbc.update("INSERT INTO catalog_sku(product_id,name,specs,price,stock) VALUES(?,'lamp','{}',?,2)",product,price);if(price==100)expected.add(product);
  }
  var result=guide.ask(user,new GuideRequests.Chat(name+"推荐200元以内的台灯",null,null,null));
  var filters=(java.util.Map<?,?>)result.get("filters");assertEquals(category,((Number)filters.get("categoryId")).longValue());assertEquals("台灯",filters.get("keyword"));
  var products=(java.util.List<?>)result.get("products");assertEquals(1,products.size());assertTrue(expected.contains(((Number)((java.util.Map<?,?>)products.get(0)).get("id")).longValue()));assertEquals(true,result.get("degraded"));
 }
 @Test @Transactional void knowledgeCanReachEarlierEntriesAndAuditTheirRealIds(){
  assertEquals("shiwu_mall_test",jdbc.queryForObject("select database()",String.class));
  long id=chatUser();
  var user=users.findById(chatUser());
  assertThrows(com.mall.exception.BusinessException.class,()->guide.knowledgePage(user,1,20));
  jdbc.update("update mall_user set role='ADMIN' where id=?",id);
  var actor=users.findById(id);
  var article=new GuideRequests.Knowledge("article"+id,"body","DRAFT");
  guide.knowledgeSave(actor,null,article);
  long saved=jdbc.queryForObject("select id from guide_knowledge where title=?",Long.class,article.title());
  assertEquals(String.valueOf(saved),jdbc.queryForObject("select target from management_audit where actor_id=?",String.class,id));
  for(int i=0;i<200;i++)mapper.addKnowledge(new GuideRequests.Knowledge("later"+i,"text","ARCHIVED"));
  assertEquals(200,guide.knowledge(actor).size());
  var result=guide.knowledgePage(actor,11,20);
  var rows=(java.util.List<?>)result.get("items");
  assertEquals(saved,((Number)((java.util.Map<?,?>)rows.get(0)).get("id")).longValue());
  assertTrue(((Number)result.get("total")).longValue()>=201);
 }
}
