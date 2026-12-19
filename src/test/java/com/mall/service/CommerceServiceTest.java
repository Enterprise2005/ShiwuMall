package com.mall.service;
import com.mall.mapper.CommerceMapper;
import com.mall.service.impl.CommerceServiceImpl;
import com.mall.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CommerceServiceTest {
 @Test void unicodeWhitespaceDoesNotCountAsAddressText(){
  var recipients=new ArrayList<Object>();
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "lockUser","addresses" -> List.of();case "insertAddress" -> {recipients.add(((Object[])a[0])[1]);yield 1;}default -> throw new AssertionError(m.getName());
  });
  var body=new HashMap<String,Object>(Map.of("recipient","\u3000\u3000","phone","13800000000","detail","test"));var service=new CommerceServiceImpl(mapper);
  assertThrows(BusinessException.class,()->service.address(1,body));assertTrue(recipients.isEmpty());
  body.put("recipient","\u3000test\u3000");service.address(1,body);assertEquals(List.of("test"),recipients);
 }
 @Test void idempotencyKeysRejectUnpairedSurrogatesAndPreserveValidEmoji(){
  var queried=new ArrayList<Object>();
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "lockUser" -> List.of();case "findIdempotentOrder" -> {queried.add(((Object[])a[0])[1]);yield List.of(Map.of("id",1));}default -> throw new AssertionError(m.getName());
  });
  var service=new CommerceServiceImpl(mapper);
  for(char malformed:new char[]{0xD800,0xDC00})assertThrows(BusinessException.class,()->service.checkout(1,Map.of("idempotencyKey","key"+malformed),true));
  assertTrue(queried.isEmpty());String emoji="key"+new String(Character.toChars(0x1F600));
  assertNotNull(service.checkout(1,Map.of("idempotencyKey",emoji),true));assertEquals(List.of(emoji),queried);
 }
 @Test void unshippedPaidOrderCannotRequireCustomerToReturnGoods(){
  var writes=new ArrayList<String>();
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "lockOwnedOrder" -> List.of(Map.of("status","PAID"));case "insertAftersale" -> {writes.add(m.getName());yield 1;}case "aftersales","pendingAftersales" -> List.of();default -> throw new AssertionError(m.getName());
  });
  assertThrows(BusinessException.class,()->new CommerceServiceImpl(mapper).aftersale(1,Map.of("orderId",1,"type","RETURN","reason","test")));assertTrue(writes.isEmpty());
 }
 @Test void paidRefundAndShippedOrCompletedReturnsRemainSupported(){
  for(String state:List.of("PAID","SHIPPED","COMPLETED")){
   var writes=new ArrayList<String>();String type=state.equals("PAID")?"REFUND":"RETURN";
   CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
    case "lockOwnedOrder" -> List.of(Map.of("status",state));case "insertAftersale" -> {writes.add(m.getName());yield 1;}case "aftersales","pendingAftersales" -> List.of();default -> throw new AssertionError(m.getName());
   });
   new CommerceServiceImpl(mapper).aftersale(1,Map.of("orderId",1,"type",type,"reason","test"));assertEquals(List.of("insertAftersale"),writes);
  }
 }
 @Test void anonymousReviewRejectsNonBooleanFlagInsteadOfPublishingName(){
  var writes=new ArrayList<Object>();
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "lockReviewableOrder" -> 1L;case "insertReview" -> {writes.add(((Object[])a[0])[5]);yield 1;}default -> throw new AssertionError(m.getName());
  });
  var body=new HashMap<String,Object>(Map.of("orderId",1,"skuId",1,"rating",5,"content","test"));
  for(Object value:Arrays.asList("true",1,null,List.of(true))){body.put("anonymous",value);assertThrows(BusinessException.class,()->new CommerceServiceImpl(mapper).review(1,body));assertTrue(writes.isEmpty());}
  for(boolean value:new boolean[]{true,false}){body.put("anonymous",value);new CommerceServiceImpl(mapper).review(1,body);}
  body.remove("anonymous");new CommerceServiceImpl(mapper).review(1,body);assertEquals(List.of(true,false,false),writes);
 }
 @Test void addressDefaultFlagRejectsNonBooleanValues(){
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "lockUser","addresses" -> List.of();case "insertAddress" -> 1;default -> throw new AssertionError(m.getName());
  });
  var body=new HashMap<String,Object>(Map.of("recipient","test","phone","13800000000","detail","test"));
  for(Object value:Arrays.asList("true",1,null,List.of(true))){body.put("isDefault",value);assertThrows(BusinessException.class,()->new CommerceServiceImpl(mapper).address(1,body));}
 }
 @Test void addressTextFieldsRejectNonStringJsonValues(){
  for(String field:List.of("recipient","phone","detail"))for(Object value:List.of(123,true,List.of("text"),Map.of("text","value"))){
   var body=new HashMap<String,Object>(Map.of("recipient","test","phone","13800000000","detail","test"));body.put(field,value);
   var writes=new ArrayList<String>();
   CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
    case "lockUser","addresses" -> List.of();case "insertAddress" -> {writes.add(m.getName());yield 1;}default -> throw new AssertionError(m.getName());
   });
   var error=assertThrows(BusinessException.class,()->new CommerceServiceImpl(mapper).address(1,body),field+" must reject "+value.getClass().getSimpleName());
   assertEquals(400,error.status());assertTrue(writes.isEmpty());
  }
 }
 @Test void repeatedPaymentNeverDeductsStockAgain(){
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->{if(m.getName().equals("lockOrder"))return List.of(Map.of("user_id",7L,"status","PAID"));throw new AssertionError("Unexpected database mutation: "+m.getName());});
  var service=new CommerceServiceImpl(mapper);
  assertNotNull(service.transition(7,1,"pay",false));
  assertThrows(BusinessException.class,()->service.transition(8,1,"pay",false));
 }
 @Test void invalidQuantityRejectedBeforeDatabaseAccess(){
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->{throw new AssertionError("Database must not be touched");});
  assertThrows(BusinessException.class,()->new CommerceServiceImpl(mapper).cart(1,Map.of("skuId",1,"quantity",100)));
 }

 @Test void adminOrderDetailsRequireAdminBeforeReadingOtherUsersOrder(){
  CommerceMapper mapper=(CommerceMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CommerceMapper.class},(p,m,a)->switch(m.getName()){
   case "adminActor" -> ((Long)a[0])==1L?List.of(Map.of("id",1L)):List.of();
   case "order" -> List.of(new HashMap<String,Object>(Map.of("id",7L,"user_id",99L,"address_snapshot","saved address")));
   case "items","events" -> List.of();
   default -> throw new AssertionError(m.getName());
  });
  var service=new CommerceServiceImpl(mapper);assertThrows(BusinessException.class,()->service.adminDetail(2,7));
  var detail=(Map<?,?>)service.adminDetail(1,7);assertEquals(99L,detail.get("user_id"));assertTrue(detail.containsKey("items"));assertTrue(detail.containsKey("events"));assertEquals("saved address",detail.get("address_snapshot"));
 }
}
