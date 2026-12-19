package com.mall;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.ObjectMapper;
import java.net.*;
import java.net.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="MYSQL_TEST_ENABLED",matches="true")
class MultipartUploadMysqlIntegrationTest {
 static {if("true".equals(System.getenv("MYSQL_TEST_ENABLED"))&&!"shiwu_mall_test".equals(System.getenv("DB_NAME")))throw new IllegalStateException("Multipart tests require isolated shiwu_mall_test database");}
 @LocalServerPort int port;
 @Autowired JdbcTemplate db;
 @Autowired ObjectMapper json;
 private URI uri(String path){return URI.create("http://127.0.0.1:"+port+path);}
 private void captureSessions(CookieManager cookies,Set<String> sessions){for(var cookie:cookies.getCookieStore().getCookies())if(cookie.getName().equals("SHIWU_MALL_SESSION"))sessions.add(new String(Base64.getDecoder().decode(cookie.getValue()),StandardCharsets.UTF_8));}
 @Test void validImageAboveOneMegabyteCanBeUploaded() throws Exception {
  assertEquals("shiwu_mall_test",db.queryForObject("SELECT DATABASE()",String.class));
  String name="upload"+System.nanoTime(),password="upload-test-password";Long user=null,category=null,product=null;
  var cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);var sessions=new HashSet<String>();
  var client=HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).build();
  try{
   db.update("INSERT INTO mall_user(username,password_hash,nickname,role) VALUES(?,?,?,'ADMIN')",name,new BCryptPasswordEncoder(4).encode(password),name);
   user=db.queryForObject("SELECT id FROM mall_user WHERE username=?",Long.class,name);
   db.update("INSERT INTO catalog_category(name) VALUES(?)",name);category=db.queryForObject("SELECT id FROM catalog_category WHERE name=?",Long.class,name);
   db.update("INSERT INTO catalog_product(category_id,name,description) VALUES(?,?,'upload test')",category,name);product=db.queryForObject("SELECT id FROM catalog_product WHERE name=?",Long.class,name);
   var csrf=client.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());captureSessions(cookies,sessions);assertEquals(200,csrf.statusCode());
   String token=json.readTree(csrf.body()).path("data").path("token").asText();assertFalse(token.isBlank());
   var login=client.send(HttpRequest.newBuilder(uri("/api/auth/login")).header("Content-Type","application/json").header("X-CSRF-Token",token).POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("username",name,"password",password)))).build(),HttpResponse.BodyHandlers.ofString());captureSessions(cookies,sessions);assertEquals(200,login.statusCode());assertEquals("OK",json.readTree(login.body()).path("code").asText());
   var image=new java.awt.image.BufferedImage(900,900,java.awt.image.BufferedImage.TYPE_INT_RGB);var random=new Random(12345);for(int y=0;y<900;y++)for(int x=0;x<900;x++)image.setRGB(x,y,random.nextInt(1<<24));
   var png=new ByteArrayOutputStream();assertTrue(javax.imageio.ImageIO.write(image,"png",png));byte[] bytes=png.toByteArray();assertTrue(bytes.length>1024*1024);assertTrue(bytes.length<5*1024*1024);
   String boundary="mall-upload-test";var body=new ByteArrayOutputStream();body.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"noise.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.US_ASCII));body.write(bytes);body.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.US_ASCII));
   var response=client.send(HttpRequest.newBuilder(uri("/api/admin/catalog/products/"+product+"/images")).timeout(Duration.ofSeconds(20)).header("X-CSRF-Token",token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());
   assertEquals(200,response.statusCode(),response.body());assertEquals("OK",json.readTree(response.body()).path("code").asText());assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM catalog_image WHERE product_id=?",Integer.class,product));assertTrue(db.queryForObject("SELECT OCTET_LENGTH(data) FROM catalog_image WHERE product_id=?",Integer.class,product)>1024*1024);
   var oversized=new ByteArrayOutputStream();oversized.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"oversized.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.US_ASCII));oversized.write(Arrays.copyOf(bytes,5*1024*1024+1));oversized.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.US_ASCII));assertTrue(oversized.size()<6*1024*1024);
   var rejected=client.send(HttpRequest.newBuilder(uri("/api/admin/catalog/products/"+product+"/images")).timeout(Duration.ofSeconds(20)).header("X-CSRF-Token",token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(oversized.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());
   assertEquals(400,rejected.statusCode(),rejected.body());assertEquals("INVALID_REQUEST",json.readTree(rejected.body()).path("code").asText());assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM catalog_image WHERE product_id=?",Integer.class,product));
  }finally{
   for(String session:sessions)db.update("DELETE FROM SPRING_SESSION WHERE SESSION_ID=?",session);
   if(product!=null){db.update("DELETE FROM catalog_image WHERE product_id=?",product);db.update("DELETE FROM catalog_product WHERE id=?",product);}
   if(category!=null)db.update("DELETE FROM catalog_category WHERE id=?",category);
   if(user!=null){db.update("DELETE FROM management_audit WHERE actor_id=?",user);db.update("DELETE FROM mall_user WHERE id=?",user);}
  }
 }
}
