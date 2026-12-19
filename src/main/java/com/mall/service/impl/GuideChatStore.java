package com.mall.service.impl;
import com.mall.mapper.GuideMapper;
import com.mall.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
@Service
public class GuideChatStore {
 private final GuideMapper db;
 public GuideChatStore(GuideMapper db){this.db=db;}
 // 同一用户由版本行串行化。避免清理历史的范围锁阻塞其他用户插入。
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void save(long user,long version,String question,String answer){
  Long current=db.lockChatVersion(user);
  if(current==null||current!=version)throw new BusinessException(409,"CHAT_CLEARED","聊天记录已清空，请重新发送");
  db.chatAdd(user,"user",question);db.chatAdd(user,"assistant",answer);db.trim(user);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void clear(long user){db.lockChatVersion(user);db.clear(user);db.advanceChatVersion(user);}
}
