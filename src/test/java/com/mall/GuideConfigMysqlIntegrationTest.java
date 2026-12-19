package com.mall;
import com.mall.mapper.GuideMapper;
import com.mall.pojo.GuideRequests;
import com.mall.pojo.User;
import com.mall.service.impl.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.lang.reflect.Proxy;
import java.util.Base64;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class GuideConfigMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Isolated test database required");}
 @Autowired GuideMapper mapper;
 @Autowired JdbcTemplate db;
 @Autowired PlatformTransactionManager transactions;
 @Test void preservingKeyDuringConcurrentSaveDoesNotUndoRotation()throws Exception{
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));
  var original=db.queryForMap("SELECT * FROM guide_config WHERE id=1");
  String name="config"+System.nanoTime();db.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,'fixture','fixture','ADMIN')",name);
  long id=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);var actor=new User(id,name,"fixture","fixture","ADMIN",true,0);
  var cipher=new GuideSecretCipher(Base64.getEncoder().encodeToString(new byte[32]));
  var oldRead=new CountDownLatch(1);var resume=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
  try{
   db.update("UPDATE guide_config SET secret_cipher=? WHERE id=1",cipher.encrypt("fixture-old-key"));
   var delayed=(GuideMapper)Proxy.newProxyInstance(GuideMapper.class.getClassLoader(),new Class[]{GuideMapper.class},(p,m,a)->{
    Object result;try{result=m.invoke(mapper,a);}catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
    if(m.getName().equals("config")){oldRead.countDown();assertTrue(resume.await(20,TimeUnit.SECONDS));}return result;
   });
   var first=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(status->service(delayed,cipher).configure(actor,new GuideRequests.Config(false,"https://8.8.8.8/v1","saved-model",2,""))));
   assertTrue(oldRead.await(20,TimeUnit.SECONDS));
   new TransactionTemplate(transactions).executeWithoutResult(status->service(mapper,cipher).configure(actor,new GuideRequests.Config(false,"https://8.8.8.8/v1","rotated-model",2,"fixture-rotated-key")));
   resume.countDown();first.get(20,TimeUnit.SECONDS);
   assertEquals("fixture-rotated-key",cipher.decrypt(db.queryForObject("SELECT secret_cipher FROM guide_config WHERE id=1",String.class)));
  }finally{
   resume.countDown();pool.shutdownNow();try{assertTrue(pool.awaitTermination(20,TimeUnit.SECONDS));}finally{if(pool.isTerminated()){
    db.update("UPDATE guide_config SET enabled=?,base_url=?,model=?,timeout_seconds=?,secret_cipher=? WHERE id=1",original.get("enabled"),original.get("base_url"),original.get("model"),original.get("timeout_seconds"),original.get("secret_cipher"));
    db.update("DELETE FROM management_audit WHERE actor_id=?",id);db.update("DELETE FROM mall_user WHERE id=?",id);
   }}
  }
 }
 private GuideServiceImpl service(GuideMapper selected,GuideSecretCipher cipher){return new GuideServiceImpl(selected,new GuideChatStore(selected),(a,b,c,d,e)->{throw new AssertionError("No network model call expected");},cipher,"8.8.8.8");}
}
