package com.mall.service;
import java.util.*;
public interface CommerceService {
 Object addCart(long user,Map<String,Object>b);
 Object page(long actor,String kind,int page,int pageSize,String status,Long orderId,boolean admin);
 Object audit(long actor,long id,String action,Map<String,Object>b);
 List<Map<String,Object>> list(long user,String kind);
 Object address(long user,Map<String,Object>b); Object cart(long user,Map<String,Object>b);
 Object checkout(long user,Map<String,Object>b,boolean create); Object transition(long user,long id,String action,boolean admin);
 Object makeDefault(long user,long id);
 Object detail(long user,long id);Object editAddress(long user,long id,Map<String,Object>b);void deleteAddress(long user,long id);
 Object aftersale(long user,Map<String,Object>b);Object audit(long actor,long id,String action);Object returned(long user,long id,Map<String,Object>b);Object review(long user,Map<String,Object>b);
 List<Map<String,Object>> expired();
 Object adminList(long actor,String kind);Object productReviews(long id);void revoke(long user,long id);
Object returnAddress();void setReturnAddress(long actor,Map<String,Object>b);
Object ship(long actor,long id,Map<String,Object>b);
Object adminDetail(long actor,long id);
}
