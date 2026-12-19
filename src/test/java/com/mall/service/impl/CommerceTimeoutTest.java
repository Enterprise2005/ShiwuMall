package com.mall.service.impl;

import com.mall.service.CommerceService;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.TransactionSystemException;
import static org.junit.jupiter.api.Assertions.*;

class CommerceTimeoutTest {
 @Test void oneLockedOrderIsRetriedWithoutSkippingOtherExpiredOrders(){
  verifyRetry(new CannotAcquireLockException("locked"));
 }
 @Test void transactionFailureDoesNotSkipOtherExpiredOrders(){
  verifyRetry(new TransactionSystemException("commit failed"));
 }
 private void verifyRetry(RuntimeException failure){
  var attempts=new ArrayList<Long>();
  var pending=new ArrayList<Map<String,Object>>();
  pending.add(Map.of("id",11L,"user_id",3L));
  pending.add(Map.of("id",12L,"user_id",4L));
  var service=(CommerceService)Proxy.newProxyInstance(getClass().getClassLoader(),
   new Class[]{CommerceService.class},(proxy,method,args)->switch(method.getName()){
    case "expired" -> List.copyOf(pending);
    case "transition" -> {
     assertEquals("close",args[2]);
     assertEquals(false,args[3]);
     long order=(Long)args[1];
     attempts.add(order);
     if(attempts.size()==1)throw failure;
     pending.removeIf(row->row.get("id").equals(order));
     yield null;
    }
    default -> throw new AssertionError(method.getName());
   });
  var job=new CommerceTimeout(service);
  job.expire();
  assertEquals(List.of(11L,12L),attempts);
  job.expire();
  assertEquals(List.of(11L,12L,11L),attempts);
  assertTrue(pending.isEmpty());
 }
}
