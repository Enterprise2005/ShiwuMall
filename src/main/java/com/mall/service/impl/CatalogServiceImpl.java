package com.mall.service.impl;
import com.mall.service.CatalogService;
import com.mall.mapper.CatalogMapper;
import com.mall.pojo.CatalogRequests.*;
import com.mall.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.*;
import java.util.*;
@Service public class CatalogServiceImpl implements CatalogService {
 private static final tools.jackson.databind.json.JsonMapper JSON=new tools.jackson.databind.json.JsonMapper();
 private final CatalogMapper db;
 public CatalogServiceImpl(CatalogMapper db){this.db=db;}
 @Transactional(readOnly=true) public Map<String,Object> detail(long id){return detail(id,false);}
 private Map<String,Object> requireProduct(long id) {
  var product=db.product(id);
  if(product==null)throw new BusinessException(404,"NOT_FOUND","商品不存在");
  return product;
 }
 private Map<String,Object> detail(long id,boolean admin){var p=requireProduct(id);if((!admin&&!Boolean.TRUE.equals(p.get("enabled"))&&!Integer.valueOf(1).equals(p.get("enabled"))))throw new BusinessException(404,"NOT_FOUND","商品不存在");var skus=db.skus(id).stream().filter(s->admin||Boolean.TRUE.equals(s.get("enabled"))||Integer.valueOf(1).equals(s.get("enabled"))).toList();if(!admin&&skus.isEmpty())throw new BusinessException(404,"NOT_FOUND","商品暂无在售规格");p.put("skus",skus);p.put("images",db.images(id));return p;}
 private void changed(int rows){if(rows!=1)throw new BusinessException(409,"CATALOG_CONFLICT","记录不存在或库存不足");}
 @Transactional public void adjust(long id,long actor,Inventory b){admin(actor);if(b.delta()==0)throw new BusinessException(400,"INVALID_INVENTORY","库存调整不能为零");db.lockActor(actor);changed(db.adjust(id,b.delta()));db.audit(id,actor,b);audit(actor,"INVENTORY_ADJUST",id);}
 @Transactional public void upload(long actor,long id,MultipartFile file) throws IOException {admin(actor);requireProduct(id);if(file.getSize()>5*1024*1024||file.isEmpty())throw new BusinessException(400,"IMAGE_INVALID","图片须小于 5MB");byte[] bytes=file.getBytes();try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){var readers=ImageIO.getImageReaders(input);if(!readers.hasNext())throw new BusinessException(400,"IMAGE_INVALID","仅支持 PNG/JPEG 图片");var reader=readers.next();try{reader.setInput(input);String format=reader.getFormatName().toLowerCase(Locale.ROOT);if(!Set.of("png","jpeg","jpg").contains(format)||reader.getWidth(0)>4096||reader.getHeight(0)>4096||(long)reader.getWidth(0)*reader.getHeight(0)>10000000)throw new BusinessException(400,"IMAGE_INVALID","图片格式或尺寸不支持");var image=reader.read(0);var out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);if(out.size()>10*1024*1024)throw new BusinessException(400,"IMAGE_INVALID","图片解码后过大");db.image(id,"image/png",out.toByteArray());audit(actor,"IMAGE_UPLOAD",id);}finally{reader.dispose();}}catch(javax.imageio.IIOException e){throw new BusinessException(400,"IMAGE_INVALID","图片损坏或内容不完整");} }
 private void admin(long actor){if(db.isAdmin(actor)!=1)throw new BusinessException(403,"FORBIDDEN","需要有效管理员权限");}
 private void audit(long actor,String action,Object target){db.managementAudit(actor,action,String.valueOf(target));}
 public ProductPage products(String q,Long categoryId,int page,String sort){
  if(page<1||page>100000||q!=null&&q.length()>160||!Set.of("default","price_asc","price_desc").contains(sort))
   throw new BusinessException(400,"INVALID_QUERY","查询参数错误");
  var rows=db.productWindow(25,q,categoryId,false,(page-1)*24,sort);
  return new ProductPage(rows.stream().limit(24).toList(),rows.size()>24&&page<100000);
 }
 public List<Map<String,Object>> categories(){return db.categories();}
 public Map<String,Object> image(long id){return requireImage(db.imageData(id));}
 public Map<String,Object> adminImage(long actor,long id){admin(actor);return requireImage(db.adminImageData(id));}
 private Map<String,Object> requireImage(Map<String,Object> image){if(image==null)throw new BusinessException(404,"NOT_FOUND","图片不存在");return image;}
 public List<Map<String,Object>> favorites(long userId){return db.favorites(userId);}
 @Transactional public void favorite(long userId,long id,boolean add){if(add){detail(id,false);db.favorite(userId,id);}else db.unfavorite(userId,id);}
 @Transactional(readOnly=true) public Map<String,Object> adminProducts(long actor,int page){admin(actor);if(page<1||page>100000)throw new BusinessException(400,"INVALID_QUERY","分页参数错误");return Map.of("items",db.products(null,null,true,(page-1)*24,"default"),"total",db.productCount(),"page",page,"pageSize",24);}
 @Transactional(readOnly=true) public Map<String,Object> adminProduct(long actor,long id){admin(actor);return detail(id,true);}
 @Transactional public void category(long actor,Long id,Category b){admin(actor);var categories=db.lockCategories();
  var parents=new HashMap<Long,Long>();for(var c:categories){Object parent=c.get("parent_id");parents.put(((Number)c.get("id")).longValue(),parent==null?null:((Number)parent).longValue());}
  if(b.parentId()!=null&&!parents.containsKey(b.parentId()))throw new BusinessException(400,"CATEGORY_INVALID","父分类不存在");
  var visited=new HashSet<Long>();for(Long parent=b.parentId();parent!=null;parent=parents.get(parent))if(parent.equals(id)||!visited.add(parent))throw new BusinessException(400,"CATEGORY_INVALID","分类不能形成循环");
  changed(db.category(id,b));audit(actor,"CATEGORY_SAVE",id==null?db.lastInsertId():id);}
 @Transactional public void product(long actor,Long id,Product b){admin(actor);if(db.lockCategory(b.categoryId())==null)throw new BusinessException(400,"CATEGORY_INVALID","分类不存在");changed(db.saveProduct(id,b));audit(actor,"PRODUCT_SAVE",id==null?db.lastInsertId():id);}
 @Transactional public void sku(long actor,Long id,Sku b){admin(actor);requireProduct(b.productId());try{if(!JSON.readTree(b.specs()).isObject())throw new IllegalArgumentException();}catch(Exception e){throw new BusinessException(400,"INVALID_SPECS","规格必须是 JSON 对象");}changed(db.saveSku(id,b));audit(actor,"SKU_SAVE",id==null?db.lastInsertId():id);}
 @Transactional public void deleteCategory(long actor,long id){admin(actor);changed(db.deleteCategory(id));audit(actor,"CATEGORY_DELETE",id);}
 @Transactional public void deleteImage(long actor,long id){admin(actor);changed(db.deleteImage(id));audit(actor,"IMAGE_DELETE",id);}
 @Transactional public void disable(long actor,long id){admin(actor);changed(db.disable(id));audit(actor,"PRODUCT_DISABLE",id);}
 @Transactional public void imageOrder(long actor,long id,int order){admin(actor);changed(db.imageOrder(id,order));audit(actor,"IMAGE_ORDER",id);}
 public Map<String,Object> dashboard(long actor){admin(actor);var d=db.dashboard();d.put("salesRanking",db.ranking());d.put("lowStockItems",db.lowStock());return d;}
 public List<Map<String,Object>> audits(long actor,Long productId){admin(actor);return db.audits(productId);}}
