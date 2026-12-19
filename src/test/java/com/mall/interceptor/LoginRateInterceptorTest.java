package com.mall.interceptor;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import java.time.*;
import com.mall.exception.BusinessException;
import static org.junit.jupiter.api.Assertions.*;
class LoginRateInterceptorTest {
 @Test void eleventhAttemptIsRejected(){var limiter=new LoginRateInterceptor(Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));var req=new MockHttpServletRequest("POST","/api/auth/login");req.setRemoteAddr("127.0.0.1");var res=new MockHttpServletResponse();for(int i=0;i<10;i++)assertTrue(limiter.preHandle(req,res,new Object()));assertEquals(429,assertThrows(BusinessException.class,()->limiter.preHandle(req,res,new Object())).status());}
 @org.springframework.boot.test.context.TestComponent @org.springframework.web.bind.annotation.RestController static class LoginRoute {@org.springframework.web.bind.annotation.PostMapping("/api/auth/login") String login(){return "ok";}}
 @Test void decodedAndMatrixLoginPathsStillUseMappedRateLimit()throws Exception{
  for(String path:java.util.List.of("/api/auth/%6cogin","/api/auth/login;view=all")){
   var limiter=new LoginRateInterceptor(Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
   var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new LoginRoute()).addMappedInterceptors(new String[]{"/api/auth/login","/api/auth/register"},limiter).setControllerAdvice(new com.mall.handler.ExceptionHandlerAdvice()).build();
   for(int n=0;n<10;n++)mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(java.net.URI.create(path))).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
   mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(java.net.URI.create(path))).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isTooManyRequests());
  }
 }}
