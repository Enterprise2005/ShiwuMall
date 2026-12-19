package com.mall;

import com.mall.controller.CatalogController;
import com.mall.controller.GuideController;
import com.mall.handler.ExceptionHandlerAdvice;
import com.mall.pojo.User;
import com.mall.service.CatalogService;
import com.mall.service.GuideService;
import java.lang.reflect.Proxy;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.context.junit.jupiter.SpringJUnitConfig(classes=IntegerJsonBoundaryTest.JsonOnly.class,initializers=org.springframework.boot.test.context.ConfigDataApplicationContextInitializer.class)
@org.springframework.test.context.TestExecutionListeners(org.springframework.test.context.support.DependencyInjectionTestExecutionListener.class)
class IntegerJsonBoundaryTest {
 @TestConfiguration(proxyBeanMethods=false)
 @ImportAutoConfiguration(JacksonAutoConfiguration.class)
 static class JsonOnly {}
 @Autowired JsonMapper mapper;
 MockMvc mvc;
 final User actor=new User(1L,"admin","hash","admin","ADMIN",true,0);
 @SuppressWarnings("unchecked") <T>T stub(Class<T> type){return (T)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{type},(p,m,a)->m.getReturnType()==void.class?null:Map.of());}
 @BeforeEach void setup(){mvc=MockMvcBuilders.standaloneSetup(new CatalogController(stub(CatalogService.class)),new GuideController(stub(GuideService.class))).setControllerAdvice(new ExceptionHandlerAdvice()).setMessageConverters(new JacksonJsonHttpMessageConverter(mapper)).build();}
 @Test void fractionalInventoryAdjustmentIsRejected()throws Exception {
  mvc.perform(post("/api/admin/catalog/skus/1/inventory").requestAttr("currentUser",actor).contentType("application/json").content("{\"delta\":1.5,\"reason\":\"count\"}")).andExpect(status().isBadRequest());
 }
 @Test void fractionalInitialStockIsRejected()throws Exception {
  mvc.perform(post("/api/admin/catalog/skus").requestAttr("currentUser",actor).contentType("application/json").content("{\"productId\":1,\"name\":\"sku\",\"specs\":\"{}\",\"price\":1.25,\"stock\":1.5,\"enabled\":true}")).andExpect(status().isBadRequest());
 }
 @Test void fractionalModelTimeoutIsRejected()throws Exception {
  mvc.perform(put("/api/admin/ai-config").requestAttr("currentUser",actor).contentType("application/json").content("{\"enabled\":false,\"baseUrl\":\"https://example.com\",\"model\":\"test\",\"timeoutSeconds\":2.5}")).andExpect(status().isBadRequest());
 }
 @Test void integerStockAndDecimalPriceRemainAccepted()throws Exception {
  mvc.perform(post("/api/admin/catalog/skus").requestAttr("currentUser",actor).contentType("application/json").content("{\"productId\":1,\"name\":\"sku\",\"specs\":\"{}\",\"price\":1.25,\"stock\":2,\"enabled\":true}")).andExpect(status().isOk());
 }
 @Test void userStatusRequiresAnExplicitNonNullBoolean()throws Exception {
  for(String body:java.util.List.of("{}","{\"enabled\":null}"))mvc.perform(patch("/api/admin/users/7").requestAttr("currentUser",actor).contentType("application/json").content(body)).andExpect(status().isBadRequest());
  for(boolean enabled:new boolean[]{true,false})mvc.perform(patch("/api/admin/users/7").requestAttr("currentUser",actor).contentType("application/json").content("{\"enabled\":"+enabled+"}")).andExpect(status().isOk());
 }
}
