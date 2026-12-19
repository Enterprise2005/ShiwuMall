package com.mall.service.impl;
import com.mall.mapper.UserMapper;
import com.mall.pojo.*;
import com.mall.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AccountServiceImplTest {
 static class Users implements UserMapper {
  User user; int inserts; int passwordUpdates;
  public void promoteDemoAdmin(){}
  public User findById(long id){return user;}
  public User findByUsername(String name){return user;}
  public void insert(String a,String b,String c){inserts++;user=new User(1L,a,b,c,"USER",true,0);}
  public void updateNickname(long id,String name){}
  public int updatePassword(long id,String old,String hash){passwordUpdates++;return 1;}
 }
 @Test void disabledOrStaleSessionsAreRejected(){var mapper=new Users();var service=new AccountServiceImpl(mapper);mapper.user=new User(1L,"user","hash","nickname","USER",true,2);assertThrows(BusinessException.class,()->service.require(1,1));assertEquals(1L,service.require(1,2).id());mapper.user=new User(1L,"user","hash","nickname","USER",false,2);assertThrows(BusinessException.class,()->service.require(1,2));}
 @Test void multibytePasswordCannotBeSilentlyTruncated(){var mapper=new Users();var service=new AccountServiceImpl(mapper);assertThrows(BusinessException.class,()->service.register(new AccountRequests.Register("user","密".repeat(30),"nickname")));assertEquals(0,mapper.inserts);}
 @Test void multibyteLoginSuffixIsRejected(){var mapper=new Users();var service=new AccountServiceImpl(mapper);String password="密".repeat(24);service.register(new AccountRequests.Register("user",password,"nickname"));assertEquals(1L,service.login(new AccountRequests.Login("user",password)).id());assertThrows(BusinessException.class,()->service.login(new AccountRequests.Login("user",password+"x")));}
 @Test void multibyteOldPasswordSuffixCannotAuthorizeChange(){var mapper=new Users();var service=new AccountServiceImpl(mapper);String password="密".repeat(24);service.register(new AccountRequests.Register("user",password,"nickname"));assertThrows(BusinessException.class,()->service.password(1,new AccountRequests.Password(password+"x","replacement123")));assertEquals(0,mapper.passwordUpdates);}
 @Test void malformedUnicodePasswordCannotBeStoredThroughJson()throws Exception{
  var mapper=new Users();var service=new AccountServiceImpl(mapper);
  var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new com.mall.controller.AccountController(service)).setControllerAdvice(new com.mall.handler.ExceptionHandlerAdvice()).build();
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/register").contentType("application/json").content("{\"username\":\"user\",\"password\":\"original\\ud800password\",\"nickname\":\"user\"}")).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
  assertEquals(0,mapper.inserts);
 } @Test void malformedUnicodeCannotAuthenticateAsReplacementCharacter(){
  var mapper=new Users();var service=new AccountServiceImpl(mapper);service.register(new AccountRequests.Register("user","original?password","user"));
  for(char invalid:new char[]{(char)0xd800,(char)0xdc00}){
   String password="original"+invalid+"password";var error=assertThrows(BusinessException.class,()->service.login(new AccountRequests.Login("user",password)));assertEquals(400,error.status());
   assertThrows(BusinessException.class,()->service.password(1,new AccountRequests.Password(password,"replacement-password")));
  }
  assertEquals(0,mapper.passwordUpdates);
 }
 @Test void validSupplementaryUnicodePasswordsRemainUsable(){var mapper=new Users();var service=new AccountServiceImpl(mapper);for(String password:java.util.List.of("😀".repeat(10)+"valid","😀".repeat(18))){service.register(new AccountRequests.Register("user",password,"user"));assertEquals(1L,service.login(new AccountRequests.Login("user",password)).id());}assertThrows(BusinessException.class,()->service.register(new AccountRequests.Register("user","😀".repeat(19),"user")));assertEquals(2,mapper.inserts);} @Test void embeddedNullDoesNotDiscardPasswordSuffix(){var mapper=new Users();var service=new AccountServiceImpl(mapper);String password="original"+(char)0+"password";service.register(new AccountRequests.Register("user",password,"user"));assertEquals(1L,service.login(new AccountRequests.Login("user",password)).id());assertThrows(BusinessException.class,()->service.login(new AccountRequests.Login("user","original")));}}
