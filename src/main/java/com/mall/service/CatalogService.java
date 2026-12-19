package com.mall.service;
import com.mall.pojo.CatalogRequests.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.*;
public interface CatalogService {
 record ProductPage(List<Map<String,Object>> items,boolean hasNext){}
 ProductPage products(String q,Long categoryId,int page,String sort);
 Map<String,Object> detail(long id);
 List<Map<String,Object>> categories();
 Map<String,Object> image(long id);
 Map<String,Object> adminImage(long actor,long id);
 List<Map<String,Object>> favorites(long userId);
 void favorite(long userId,long id,boolean add);
 Map<String,Object> adminProducts(long actor,int page);
 Map<String,Object> adminProduct(long actor,long id);
 void category(long actor,Long id,Category b);
 void product(long actor,Long id,Product b);
 void sku(long actor,Long id,Sku b);
 void deleteCategory(long actor,long id);
 void deleteImage(long actor,long id);
 void disable(long actor,long id);
 void imageOrder(long actor,long id,int order);
 Map<String,Object> dashboard(long actor);
 List<Map<String,Object>> audits(long actor,Long productId);
 void adjust(long id,long actor,Inventory b);
 void upload(long actor,long id,MultipartFile file) throws IOException;
}
