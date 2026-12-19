package com.mall;

import com.mall.controller.CommerceController;
import com.mall.pojo.User;
import com.mall.service.CommerceService;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;

class CommerceControllerTest {
 @Test void listDispatchUsesApplicationPathWithOrWithoutContextPath() {
  for(String context:List.of("","/mall"))for(String kind:List.of("addresses","cart","aftersales")) {
   var service=(CommerceService)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceService.class},(p,m,a)->{
    assertEquals("list",m.getName());assertEquals(7L,a[0]);assertEquals(kind,a[1]);return List.of();
   });
   var request=new MockHttpServletRequest("GET",context+"/api/"+kind);
   request.setContextPath(context);request.setAttribute("currentUser",new User(7L,"test","hash","test","USER",true,0));
   assertNotNull(new CommerceController(service).list(request));
  }
 }
 @Test void listDispatchMatchesDecodedAndMatrixPaths() {
  for(String path:List.of("/api/%63art","/api/cart;v=1")) {
   var service=(CommerceService)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceService.class},(p,m,a)->{
    assertEquals("list",m.getName());assertEquals("cart",a[1]);return List.of();
   });
   var request=new MockHttpServletRequest("GET",path);
   request.setAttribute("currentUser",new User(7L,"test","hash","test","USER",true,0));
   assertNotNull(new CommerceController(service).list(request));
  }
 }
 @Test void malformedUnicodeAddressJsonReturns400WithoutWriting()throws Exception {
  var writes=new java.util.concurrent.atomic.AtomicInteger();
  var mapper=(com.mall.mapper.CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{com.mall.mapper.CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "lockUser","addresses"->List.of();case "insertAddress"->{writes.incrementAndGet();yield 1;}default->throw new AssertionError(m.getName());
  });
  var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new CommerceController(new com.mall.service.impl.CommerceServiceImpl(mapper))).setControllerAdvice(new com.mall.handler.ExceptionHandlerAdvice()).build();
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/addresses").requestAttr("currentUser",new User(7L,"test","hash","test","USER",true,0)).contentType("application/json").content("{\"recipient\":\"name\\ud800\",\"phone\":\"13800000000\",\"detail\":\"fixture\"}")).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
  assertEquals(0,writes.get());
 }}
