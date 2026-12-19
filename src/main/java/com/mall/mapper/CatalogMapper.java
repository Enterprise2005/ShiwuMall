package com.mall.mapper;
import org.apache.ibatis.annotations.*;
import java.util.*;
import com.mall.pojo.CatalogRequests.*;
@Mapper public interface CatalogMapper {
 List<Map<String,Object>> productWindow(@Param("limit") int limit,@Param("q") String q,@Param("categoryId") Long categoryId,@Param("admin") boolean admin,@Param("offset") int offset,@Param("sort") String sort);
 default List<Map<String,Object>> products(String q,Long categoryId,boolean admin,int offset,String sort){return productWindow(24,q,categoryId,admin,offset,sort);}
 @Options(useCache=false,flushCache=Options.FlushCachePolicy.TRUE)
 @Select("SELECT LAST_INSERT_ID()") long lastInsertId();
 Map<String,Object> product(long id);
 List<Map<String,Object>> categories();
 List<Map<String,Object>> lockCategories();
 Map<String,Object> lockCategory(long id);
 List<Map<String,Object>> skus(long id);
 List<Map<String,Object>> images(long id);
 int category(@Param("id") Long id,@Param("b") Category b);
 int saveProduct(@Param("id") Long id,@Param("b") Product b);
 int saveSku(@Param("id") Long id,@Param("b") Sku b);
 int adjust(@Param("id") long id,@Param("delta") int delta);
 List<Map<String,Object>> lockActor(long actor);
 int audit(@Param("id") long id,@Param("actor") long actor,@Param("b") Inventory b);
 List<Map<String,Object>> audits(@Param("productId") Long productId);
 List<Map<String,Object>> favorites(long userId);
 int favorite(@Param("userId") long userId,@Param("id") long id);
 int unfavorite(@Param("userId") long userId,@Param("id") long id);
 int image(@Param("id") long id,@Param("mime") String mime,@Param("data") byte[] data);
 Map<String,Object> imageData(long id);
 Map<String,Object> adminImageData(long id);
 long productCount(); int isAdmin(long actor); int managementAudit(@Param("actor") long actor,@Param("action") String action,@Param("target") String target); List<Map<String,Object>> ranking(); List<Map<String,Object>> lowStock(); int disable(long id); int imageOrder(@Param("id") long id,@Param("order") int order); int deleteCategory(long id); int deleteImage(long id); Map<String,Object> dashboard();
}
