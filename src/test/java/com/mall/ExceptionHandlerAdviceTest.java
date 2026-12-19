package com.mall;
import com.mall.handler.ExceptionHandlerAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class ExceptionHandlerAdviceTest {
 @RestController static class Routes {
  record JsonBody(String name){}
  @PostMapping("/json") String json(@RequestBody JsonBody body){return body.name();}
  @GetMapping("/structured") java.util.Map<String,String> structured(){return java.util.Map.of("name","fixture");}
  @GetMapping("/method") String method(){return "ok";}
  @PostMapping("/upload") String upload(@RequestParam MultipartFile file){return "ok";}
  @GetMapping("/missing") String missing() throws NoResourceFoundException {throw new NoResourceFoundException(HttpMethod.GET,"missing.png","No static resource missing.png.");}
  @GetMapping("/unexpected") String unexpected(){throw new IllegalStateException("private-details");}
 }
 private final MockMvc mvc=MockMvcBuilders.standaloneSetup(new Routes()).setControllerAdvice(new ExceptionHandlerAdvice()).build();
 @Test void unsupportedContentTypeReturns415() throws Exception {mvc.perform(post("/json").contentType("text/plain").content("name=test")).andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));}
 @Test void unsupportedMethodReturns405AndAllow() throws Exception {mvc.perform(post("/method")).andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow","GET")).andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));}
 @Test void missingFileReturns400() throws Exception {mvc.perform(multipart("/upload")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));}
 @Test void missingResourceReturns404() throws Exception {mvc.perform(get("/missing")).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));}
 @Test void unsupportedResponseTypeReturns406() throws Exception {mvc.perform(get("/structured").accept("image/png")).andExpect(status().isNotAcceptable());}
 @Test void unexpectedFailureRemainsGeneric500() throws Exception {mvc.perform(get("/unexpected")).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR")).andExpect(jsonPath("$.message").value("服务暂时不可用"));}
}
