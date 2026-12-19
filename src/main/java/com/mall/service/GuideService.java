package com.mall.service;
import com.mall.pojo.*;
import java.util.*;
public interface GuideService {
 Map<String,Object> ask(long userId,GuideRequests.Chat request);
 List<Map<String,Object>> history(long userId);
 void clear(long userId);
 Map<String,Object> config(User actor);
 void configure(User actor,GuideRequests.Config request);
 Map<String,Object> test(User actor);
 List<Map<String,Object>> knowledge(User actor);
 Map<String,Object> knowledgePage(User actor,int page,int size);
 void knowledgeSave(User actor,Long id,GuideRequests.Knowledge request);
 Map<String,Object> users(User actor,int page,int size);
 void userStatus(User actor,long id,boolean enabled);
 Map<String,Object> audit(User actor,int page,int size);
}
