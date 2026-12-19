package com.mall.service.impl;
import org.junit.jupiter.api.Test;
import com.mall.pojo.GuideRequests.Chat;
import com.mall.exception.BusinessException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class GuideIntentTest {
 private final List<Map<String,Object>> categories=List.of(Map.of("id",2L,"name","照明"),Map.of("id",3L,"name","饮具"));
 private final List<String> names=List.of("护眼台灯","陶瓷杯子");
 @Test void naturalLanguageFindsRealTermsAndBudget(){for(String text:List.of("推荐200元以内的台灯","台灯不超过200元","预算200买台灯","预算200，推荐台灯","买台灯，200元以内","预算200,推荐台灯","买台灯,200元以内")){var f=GuideIntent.resolve(new Chat(text,null,null,null),categories,names);assertEquals(0,new BigDecimal("200").compareTo(f.budget()));assertEquals("台灯",f.keyword());}assertEquals(2L,GuideIntent.resolve(new Chat("看看照明",null,null,null),categories,names).categoryId());}
 @Test void explicitFieldsTakePriority(){var f=GuideIntent.resolve(new Chat("照明200元以内台灯",3L,new BigDecimal("50"),"杯子"),categories,names);assertEquals(3L,f.categoryId());assertEquals(new BigDecimal("50"),f.budget());assertEquals("杯子",f.keyword());}
 @Test void ambiguousBudgetAndUnknownTermsAreNotInvented(){var f=GuideIntent.resolve(new Chat("预算200或者预算300买火星鞋",null,null,null),categories,names);assertNull(f.budget());assertNull(GuideIntent.resolve(new Chat("预算200到300买台灯",null,null,null),categories,names).budget());assertNull(f.keyword());assertNull(f.categoryId());assertTrue(f.view().containsKey("budget"));}
 @Test void separatedUnitsAndAlternativeRangesDoNotCreateFalseCaps(){
  for(String text:List.of("预算2 万元","预算2 K元","预算200—300元以内","预算200元 至 300元以内","预算200块以上","预算200 元 起步"))
   assertNull(GuideIntent.resolve(new Chat(text,null,null,null),categories,names).budget(),text);
 }
 @Test void storefrontPromptsApplyTheirFiltersAgainstDemoNames(){
  var demo=List.of("桌面阅读灯","暖釉日常陶瓷杯","随行帆布托特包","无线耳机");
  var lamp=GuideIntent.resolve(new Chat("200 元内的阅读灯",null,null,null),categories,demo);
  assertEquals("阅读灯",lamp.keyword());
  assertEquals(0,new BigDecimal("200").compareTo(lamp.budget()));
  var cups=GuideIntent.resolve(new Chat("百元内的杯子",null,null,null),categories,demo);
  assertEquals("杯",cups.keyword());
  assertEquals(0,new BigDecimal("100").compareTo(cups.budget()));
  assertEquals("包",GuideIntent.resolve(new Chat("通勤背什么包？",null,null,null),categories,demo).keyword());
  assertNull(GuideIntent.resolve(new Chat("两百元内的杯子",null,null,null),categories,demo).budget());
  assertNull(GuideIntent.resolve(new Chat("预算2 百元内",null,null,null),categories,demo).budget());
  assertNull(GuideIntent.resolve(new Chat("查物流包裹",null,null,null),categories,demo).keyword());
 }
 @Test void invalidExplicitCategoryIsRejected(){for(long id:List.of(-1L,99L))assertThrows(BusinessException.class,()->GuideIntent.resolve(new Chat("商品",id,null,null),categories,names));}
 @Test void malformedOrRangeBudgetsNeverBecomePositiveSuffixes(){for(String text:List.of("预算-200","预算-200元以内","预算- 200元以内","预算200到300","预算200元到300元以内","100.123元以内","预算100.123","不超过100.123元")){assertNull(GuideIntent.resolve(new Chat(text,null,null,null),categories,names).budget(),text);}}
 @Test void unsupportedBudgetUnitsAreNotSilentlyTruncated(){for(String text:List.of("预算2万元","预算2千元","预算2百元","预算1,000元","预算1e3元","预算1e3元以内","预算1E3元以内","预算1e+3元以内")){assertNull(GuideIntent.resolve(new Chat(text,null,null,null),categories,names).budget(),text);}}
 @Test void lowerBoundBudgetsAreNotMisreadAsUpperBounds(){for(String text:List.of("预算200元以上", "预算200以上", "预算200元起", "预算200起步")){assertNull(GuideIntent.resolve(new Chat(text,null,null,null),categories,names).budget(),text);}} @Test void unsupportedLetterUnitsAndRadixNumbersAreNotTruncatedIntoBudgets(){
  for(String text:List.of("预算2k买台灯","预算2K元","预算0xFF元以内","0x10元以内","预算0b101元"))assertNull(GuideIntent.resolve(new Chat(text,null,null,null),categories,names).budget(),text);
 }}
