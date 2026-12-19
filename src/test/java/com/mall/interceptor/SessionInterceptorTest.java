package com.mall.interceptor;
import com.mall.service.AccountService;
import com.mall.exception.BusinessException;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;
class SessionInterceptorTest {
 private final SessionInterceptor interceptor=new SessionInterceptor((AccountService)Proxy.newProxyInstance(AccountService.class.getClassLoader(),new Class[]{AccountService.class},(p,m,a)->{throw new AssertionError("Unexpected account lookup");}));
 @Test void publicHeadHasTheSameAccessAsGet(){for(String path:List.of("/api/products","/api/products/1","/api/categories","/api/catalog/images/1"))assertTrue(interceptor.preHandle(new MockHttpServletRequest("HEAD",path),new MockHttpServletResponse(),null));}
 @Test void privateHeadStillRequiresLogin(){var error=assertThrows(BusinessException.class,()->interceptor.preHandle(new MockHttpServletRequest("HEAD","/api/orders"),new MockHttpServletResponse(),null));assertEquals(401,error.status());}
 @Test void publicReadPathDoesNotBypassCsrfOnWrite(){var error=assertThrows(BusinessException.class,()->interceptor.preHandle(new MockHttpServletRequest("POST","/api/products"),new MockHttpServletResponse(),null));assertEquals(403,error.status());}
 @Test void contextPathDoesNotHidePublicRoutes(){var req=new MockHttpServletRequest("GET","/mall/api/products");req.setContextPath("/mall");assertTrue(interceptor.preHandle(req,new MockHttpServletResponse(),null));}
 @Test void contextPathDoesNotBypassAdminGuard(){
  var signedIn=new SessionInterceptor((AccountService)Proxy.newProxyInstance(AccountService.class.getClassLoader(),new Class[]{AccountService.class},(p,m,a)->new com.mall.pojo.User(1L,"user","hash","user","USER",true,0)));
  var req=new MockHttpServletRequest("GET","/mall/api/admin/users");req.setContextPath("/mall");req.getSession().setAttribute("userId",1L);req.getSession().setAttribute("version",0);
  var error=assertThrows(BusinessException.class,()->signedIn.preHandle(req,new MockHttpServletResponse(),null));assertEquals(403,error.status());
 }
 @Test void concurrentInvalidationReturnsLoginRequiredInsteadOfServerError(){
  for(String method:List.of("GET","POST")){
   var session=new org.springframework.mock.web.MockHttpSession(){@Override public Object getAttribute(String name){throw new IllegalStateException("Session already invalidated by concurrent logout");}};
   var req=new MockHttpServletRequest(method,"/api/orders");req.setSession(session);
   var error=assertThrows(BusinessException.class,()->interceptor.preHandle(req,new MockHttpServletResponse(),null));assertEquals(401,error.status());assertEquals("LOGIN_REQUIRED",error.code());
  }
 }
 @org.springframework.web.bind.annotation.RestController static class AdminProbe {
  @org.springframework.web.bind.annotation.GetMapping("/api/admin/probe") String probe(){return "restricted";}
 }
 @Test void encodedAdminSegmentAndMatrixParametersDoNotBypassGuard()throws Exception{
  var signedIn=new SessionInterceptor((AccountService)Proxy.newProxyInstance(AccountService.class.getClassLoader(),new Class[]{AccountService.class},(p,m,a)->new com.mall.pojo.User(1L,"user","hash","user","USER",true,0)));
  var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new AdminProbe()).addInterceptors(signedIn).setControllerAdvice(new com.mall.handler.ExceptionHandlerAdvice()).build();
  var session=new org.springframework.mock.web.MockHttpSession();session.setAttribute("userId",1L);session.setAttribute("version",0);
  for(String path:List.of("/api/%61dmin/probe","/api/admin;view=all/probe"))mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(java.net.URI.create(path)).session(session)).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
 }}
