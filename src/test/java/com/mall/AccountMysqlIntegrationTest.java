package com.mall;
import com.mall.exception.BusinessException;
import com.mall.mapper.UserMapper;
import com.mall.pojo.AccountRequests;
import com.mall.service.AccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class AccountMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired AccountService accounts;
 @Autowired UserMapper users;
 @Autowired JdbcTemplate db;
 @Test void concurrentPasswordChangesOnlyAcceptOneAndRevokeOldSessions()throws Exception{
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));
  String name="password"+System.nanoTime(),old="original-password",first="first-replacement",second="second-replacement";
  var user=accounts.register(new AccountRequests.Register(name,old,"password test"));
  var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
  try{
   var a=pool.submit(()->changeAfter(start,user.id(),old,first));var b=pool.submit(()->changeAfter(start,user.id(),old,second));start.countDown();
   boolean changedA=a.get(20,TimeUnit.SECONDS),changedB=b.get(20,TimeUnit.SECONDS);assertNotEquals(changedA,changedB);
   var current=users.findById(user.id());assertEquals(user.sessionVersion()+1,current.sessionVersion());
   assertEquals("SESSION_EXPIRED",assertThrows(BusinessException.class,()->accounts.require(user.id(),user.sessionVersion())).code());
   assertEquals(user.id(),accounts.login(new AccountRequests.Login(name,changedA?first:second)).id());
   assertThrows(BusinessException.class,()->accounts.login(new AccountRequests.Login(name,old)));
   assertThrows(BusinessException.class,()->accounts.login(new AccountRequests.Login(name,changedA?second:first)));
  }finally{pool.shutdownNow();try{assertTrue(pool.awaitTermination(20,TimeUnit.SECONDS));}finally{if(pool.isTerminated())db.update("DELETE FROM mall_user WHERE id=?",user.id());}}
 }
 private boolean changeAfter(CountDownLatch start,long id,String old,String replacement)throws InterruptedException{
  start.await();try{accounts.password(id,new AccountRequests.Password(old,replacement));return true;}
  catch(BusinessException e){assertTrue(e.code().equals("PASSWORD_INVALID")||e.code().equals("ACCOUNT_CHANGED"),e.code());return false;}
 }
 @Test void nonAsciiLoginNamesReturnAuthenticationFailureRatherThanDatabaseError(){
  for(String name:java.util.List.of("中文账户","emoji😀")){
   var error=assertThrows(BusinessException.class,()->accounts.login(new AccountRequests.Login(name,"irrelevant-password")));assertEquals("LOGIN_FAILED",error.code());assertEquals(401,error.status());
  }
 }}
