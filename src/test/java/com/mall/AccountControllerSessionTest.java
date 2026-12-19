package com.mall;
import com.mall.controller.AccountController;
import com.mall.handler.ExceptionHandlerAdvice;
import com.mall.pojo.User;
import com.mall.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
class AccountControllerSessionTest {
 private MockHttpSession concurrentlyInvalidated(){return new MockHttpSession(){@Override public void invalidate(){throw new IllegalStateException("Session already invalidated by another request");}};}
 @Test void logoutIsSuccessfulWhenAnotherRequestAlreadyInvalidatedSession()throws Exception{
  var accounts=(AccountService)Proxy.newProxyInstance(AccountService.class.getClassLoader(),new Class[]{AccountService.class},(p,m,a)->{throw new AssertionError(m.getName());});
  var mvc=MockMvcBuilders.standaloneSetup(new AccountController(accounts)).setControllerAdvice(new ExceptionHandlerAdvice()).build();
  mvc.perform(post("/api/auth/logout").session(concurrentlyInvalidated())).andExpect(status().isOk());
 }
 @Test void completedPasswordChangeIsNotReportedAsFailureAfterConcurrentLogout()throws Exception{
  var calls=new AtomicInteger();var user=new User(1L,"user","hash","user","USER",true,0);
  var accounts=(AccountService)Proxy.newProxyInstance(AccountService.class.getClassLoader(),new Class[]{AccountService.class},(p,m,a)->{if(m.getName().equals("password")){calls.incrementAndGet();return user;}throw new AssertionError(m.getName());});
  var mvc=MockMvcBuilders.standaloneSetup(new AccountController(accounts)).setControllerAdvice(new ExceptionHandlerAdvice()).build();
  mvc.perform(post("/api/auth/password").session(concurrentlyInvalidated()).requestAttr("currentUser",user).contentType("application/json").content("{\"oldPassword\":\"original-password\",\"newPassword\":\"replacement-password\"}")).andExpect(status().isOk());
  assertEquals(1,calls.get());
 }
}
