package com.mall.mapper;
import org.apache.ibatis.annotations.*;
import java.util.*;
public interface GuideMapper {
 @Select("SELECT id,name FROM catalog_category ORDER BY id") List<Map<String,Object>> categories();
 @Select("SELECT DISTINCT p.name FROM catalog_product p WHERE p.enabled=TRUE AND EXISTS(SELECT 1 FROM catalog_sku s WHERE s.product_id=p.id AND s.enabled=TRUE AND s.stock>s.reserved) ORDER BY p.name") List<String> searchTerms();
 @Select("SELECT guide_chat_version FROM mall_user WHERE id=#{id}") Long chatVersion(long id);
 @Select("SELECT guide_chat_version FROM mall_user WHERE id=#{id} FOR UPDATE") Long lockChatVersion(long id);
 @Update("UPDATE mall_user SET guide_chat_version=guide_chat_version+1 WHERE id=#{id}") void advanceChatVersion(long id);
 @Select("SELECT COUNT(*) FROM mall_user WHERE id=#{id} AND enabled=TRUE AND role='ADMIN'") int isAdmin(long id);
 @Select("SELECT * FROM guide_config WHERE id=1") Map<String,Object> config();
 @Update("UPDATE guide_config SET enabled=#{enabled},base_url=#{baseUrl},model=#{model},timeout_seconds=#{timeoutSeconds},secret_cipher=COALESCE(#{secretCipher},secret_cipher) WHERE id=1") void configSave(Map<String,Object> config);
 @Select("SELECT id,title,content,status FROM guide_knowledge ORDER BY id DESC LIMIT 200") List<Map<String,Object>> knowledge();
 @Select("SELECT id,title,content FROM guide_knowledge WHERE status='PUBLISHED' ORDER BY id DESC LIMIT 50") List<Map<String,Object>> published();
 @Select("SELECT id,title,content,status FROM guide_knowledge ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}")
 List<Map<String,Object>> knowledgePage(@Param("limit")int limit,@Param("offset")int offset);
 @Select("SELECT COUNT(*) FROM guide_knowledge") long knowledgeCount();
 @Options(useCache=false,flushCache=Options.FlushCachePolicy.TRUE)
 @Select("SELECT LAST_INSERT_ID()") long newKnowledgeId();
 @Insert("INSERT INTO guide_knowledge(title,content,status) VALUES(#{title},#{content},#{status})") void addKnowledge(com.mall.pojo.GuideRequests.Knowledge r);
 @Update("UPDATE guide_knowledge SET title=#{r.title},content=#{r.content},status=#{r.status} WHERE id=#{id}") int editKnowledge(@Param("id")long id,@Param("r")com.mall.pojo.GuideRequests.Knowledge r);
 @Select("SELECT id,role,content,created_at AS createdAt FROM (SELECT id,role,content,created_at FROM guide_chat WHERE user_id=#{id} ORDER BY id DESC LIMIT 30) recent ORDER BY id") List<Map<String,Object>> chat(long id);
 @Insert("INSERT INTO guide_chat(user_id,role,content) VALUES(#{id},#{role},#{content})") void chatAdd(@Param("id")long id,@Param("role")String role,@Param("content")String content);
 @Delete("DELETE FROM guide_chat WHERE user_id=#{id}") void clear(long id);
 @Delete("DELETE FROM guide_chat WHERE user_id=#{id} AND id NOT IN (SELECT id FROM (SELECT id FROM guide_chat WHERE user_id=#{id} ORDER BY id DESC LIMIT 100) keep_rows)") void trim(long id);
 @Insert("INSERT INTO management_audit(actor_id,action,target) VALUES(#{actor},#{action},#{target})") void audit(@Param("actor")long actor,@Param("action")String action,@Param("target")String target);
 @Select("SELECT id,username,nickname,role,enabled,created_at AS createdAt FROM mall_user ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}") List<Map<String,Object>> users(@Param("limit")int limit,@Param("offset")int offset);
 @Select("SELECT COUNT(*) FROM mall_user") long userCount();
 @Update("UPDATE mall_user SET enabled=#{enabled},session_version=session_version+1 WHERE id=#{id} AND role='USER'") int disable(@Param("id")long id,@Param("enabled")boolean enabled);
 @Select("SELECT id,actor_id AS actorId,action,target,created_at AS createdAt FROM management_audit ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}") List<Map<String,Object>> audits(@Param("limit")int limit,@Param("offset")int offset);
 @Select("SELECT COUNT(*) FROM management_audit") long auditCount();
 @Select("SELECT id,status,total,created_at AS createdAt FROM commerce_order WHERE user_id=#{id} ORDER BY id DESC LIMIT 5") List<Map<String,Object>> ownOrders(long id);
 List<Map<String,Object>> products(@Param("categoryId")Long categoryId,@Param("budget")java.math.BigDecimal budget,@Param("keyword")String keyword);
}
