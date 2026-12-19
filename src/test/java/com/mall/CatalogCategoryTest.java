package com.mall;
import com.mall.mapper.CatalogMapper;
import com.mall.service.impl.CatalogServiceImpl;
import com.mall.pojo.CatalogRequests.Category;
import com.mall.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CatalogCategoryTest {
 private CatalogServiceImpl service(List<Map<String,Object>> categories,List<String> calls,boolean admin){return new CatalogServiceImpl((CatalogMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{CatalogMapper.class},(p,m,a)->{calls.add(m.getName());return switch(m.getName()){case "isAdmin" -> admin?1:0;case "lockCategories" -> categories;case "category","managementAudit" -> 1;case "adminImageData" -> Map.of("data",new byte[]{1});case "imageData" -> null;default -> throw new AssertionError(m.getName());};}));}
 private Map<String,Object> category(long id,Long parent){var c=new HashMap<String,Object>();c.put("id",id);c.put("parent_id",parent);return c;}
 @Test void olderCategoryCanMoveToNewerParent(){var calls=new ArrayList<String>();service(List.of(category(1,null),category(2,null)),calls,true).category(9,1L,new Category("A",2L));assertEquals(List.of("isAdmin","lockCategories","category","managementAudit"),calls);}
 @Test void rejectsSelfAndDescendantParents(){for(long parent:List.of(1L,2L)){var calls=new ArrayList<String>();assertThrows(BusinessException.class,()->service(List.of(category(1,null),category(2,1L)),calls,true).category(9,1L,new Category("A",parent)));assertFalse(calls.contains("category"));}}
 @Test void rejectsMissingParent(){assertThrows(BusinessException.class,()->service(List.of(category(1,null)),new ArrayList<>(),true).category(9,1L,new Category("A",99L)));}
 @Test void adminCanReadDraftImageWhilePublicCannot(){var s=service(List.of(),new ArrayList<>(),true);assertArrayEquals(new byte[]{1},(byte[])s.adminImage(9,1).get("data"));assertThrows(BusinessException.class,()->s.image(1));}
 @Test void nonAdminCannotReadDraftImage(){var calls=new ArrayList<String>();assertThrows(BusinessException.class,()->service(List.of(),calls,false).adminImage(9,1));assertEquals(List.of("isAdmin"),calls);}
}
