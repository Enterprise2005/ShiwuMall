package com.mall.service.impl;

import com.mall.exception.BusinessException;
import com.mall.service.CommerceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

@Component
@EnableScheduling
public class CommerceTimeout {
 private static final Logger log=LoggerFactory.getLogger(CommerceTimeout.class);
 private final CommerceService service;
 public CommerceTimeout(CommerceService service){this.service=service;}

 @Scheduled(fixedDelay=60000)
 public void expire(){
  for(var order:service.expired()){
   long orderId=((Number)order.get("id")).longValue();
   try{
    service.transition(((Number)order.get("user_id")).longValue(),orderId,"close",false);
   }catch(BusinessException e){
    // 支付或取消可能已先完成，库存异常则需要管理员处理。
    if("INVENTORY_CONFLICT".equals(e.code()))log.warn("超时订单 {} 预占库存异常",orderId);
   }catch(DataAccessException|TransactionException e){
    // 每笔订单独立提交，失败项由下轮重新查询。
    log.warn("超时订单 {} 关闭失败，异常类型 {}",orderId,e.getClass().getSimpleName());
   }
  }
 }
}
