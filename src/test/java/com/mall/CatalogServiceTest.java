package com.mall;
import com.mall.service.impl.CatalogServiceImpl;
import com.mall.mapper.CatalogMapper;
import com.mall.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.lang.reflect.Proxy;
class CatalogServiceTest {
 CatalogMapper db(boolean enabled,List<String> calls){return (CatalogMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CatalogMapper.class},(p,m,a)->{calls.add(m.getName());return switch(m.getName()){case "isAdmin" -> 1;case "product" -> new HashMap<>(Map.of("enabled",enabled));case "skus","images","lockActor" -> List.of();default -> 0;};});}
 @Test void publicProductsRequireAnEnabledSku(){assertThrows(BusinessException.class,()->new CatalogServiceImpl(db(true,new ArrayList<>())).detail(1));}
 @Test void deniedAdminDoesNotMutate(){var mapper=(CatalogMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CatalogMapper.class},(p,m,a)->{assertEquals("isAdmin",m.getName());return 0;});assertThrows(BusinessException.class,()->new CatalogServiceImpl(mapper).disable(9,1));}
 @Test void hiddenProductsAreNotPublic(){assertThrows(BusinessException.class,()->new CatalogServiceImpl(db(false,new ArrayList<>())).detail(1));}
 @Test void failedInventoryDoesNotWriteAudit(){var calls=new ArrayList<String>();var service=new CatalogServiceImpl(db(true,calls));assertThrows(BusinessException.class,()->service.adjust(1,2,new com.mall.pojo.CatalogRequests.Inventory(-10,"盘点")));assertFalse(calls.contains("audit"));}
 @Test void executableDisguisedAsImageIsRejected(){assertThrows(BusinessException.class,()->new CatalogServiceImpl(db(true,new ArrayList<>())).upload(2,1,new MockMultipartFile("file","x.png","image/png","<script>bad</script>".getBytes())));}
 @Test void truncatedPngIsRejectedWithoutDatabaseWrites() throws Exception {
  var output=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",output);
  byte[] truncated=Arrays.copyOf(output.toByteArray(),24);var calls=new ArrayList<String>();
  var error=assertThrows(BusinessException.class,()->new CatalogServiceImpl(db(true,calls)).upload(2,1,new MockMultipartFile("file","broken.png","image/png",truncated)));
  assertEquals(400,error.status());assertEquals("IMAGE_INVALID",error.code());assertFalse(calls.contains("image"));assertFalse(calls.contains("managementAudit"));
 }
 @Test void skuValidationDoesNotLoadUnrelatedProductCollections(){
  var calls=new ArrayList<String>();
  var sku=new com.mall.pojo.CatalogRequests.Sku(1L,"demo","[]",java.math.BigDecimal.ONE,2,true);
  var failure=assertThrows(BusinessException.class,()->new CatalogServiceImpl(db(true,calls)).sku(2,null,sku));
  assertEquals("INVALID_SPECS",failure.code());
  assertEquals(1,Collections.frequency(calls,"product"));
  assertFalse(calls.contains("skus"));
  assertFalse(calls.contains("images"));
 }
 @Test void validPngIsStoredOnce() throws Exception {
  var output=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",output);var calls=new ArrayList<String>();
  new CatalogServiceImpl(db(true,calls)).upload(2,1,new MockMultipartFile("file","valid.png","image/png",output.toByteArray()));
  assertFalse(calls.contains("skus"));assertFalse(calls.contains("images"));assertEquals(1,Collections.frequency(calls,"image"));assertEquals(1,Collections.frequency(calls,"managementAudit"));
 }
}
