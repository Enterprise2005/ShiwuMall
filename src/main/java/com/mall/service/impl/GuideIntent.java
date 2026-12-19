package com.mall.service.impl;
import com.mall.pojo.GuideRequests;
import com.mall.exception.BusinessException;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;
final class GuideIntent {
 private static final Pattern BUDGET=Pattern.compile("(?<![-a-zA-Z_\\d.])(?<![0-9][eE])(?<![0-9][eE][+])(?<![0-9][,，])([0-9]+(?:\\.[0-9]{1,2})?)\\s*元\\s*(?:以内|以下|内)|不超过\\s*([0-9]+(?:\\.[0-9]{1,2})?)\\s*元|预算\\s*([0-9]+(?:\\.[0-9]{1,2})?)(?![0-9.a-zA-Z_百千万亿])(?![,，][0-9])(?!\\s*[百千万亿kK])(?!\\s*(?:(?:元|块钱?)\\s*)?(?:以上|起))");
 private static final Pattern HUNDRED_CAP=Pattern.compile("(?:^|[，,。！？])\\s*百元(?:以内|以下|内)");
 private static final Pattern RANGE_OR_NEGATIVE=Pattern.compile("[0-9]\\s*元?\\s*(?:到|至|[-~～—–])\\s*[0-9]|[-−－]\\s*[0-9]");
 record Filters(Long categoryId,BigDecimal budget,String keyword){Map<String,Object> view(){var result=new LinkedHashMap<String,Object>();result.put("categoryId",categoryId);result.put("budget",budget);result.put("keyword",keyword);return result;}}
 static Filters resolve(GuideRequests.Chat request,List<Map<String,Object>> categories,List<String> names){
  String query=request.message().strip();Long category=request.categoryId();BigDecimal budget=request.budget();String keyword=request.keyword()==null||request.keyword().isBlank()?null:request.keyword().strip();
  if(category!=null&&(category<=0||categories.stream().noneMatch(c->((Number)c.get("id")).longValue()==request.categoryId())))throw new BusinessException(400,"CATEGORY_INVALID","分类不存在");
  if(category==null){var matches=categories.stream().filter(c->query.contains(c.get("name").toString())).toList();if(matches.size()==1)category=((Number)matches.get(0).get("id")).longValue();}
  if(budget==null&&!RANGE_OR_NEGATIVE.matcher(query).find()){var values=new HashSet<BigDecimal>();if(HUNDRED_CAP.matcher(query).find())values.add(BigDecimal.valueOf(100).stripTrailingZeros());var matcher=BUDGET.matcher(query);while(matcher.find()){String value=matcher.group(1)!=null?matcher.group(1):matcher.group(2)!=null?matcher.group(2):matcher.group(3);values.add(new BigDecimal(value).stripTrailingZeros());}if(values.size()==1)budget=values.iterator().next();}
  if(budget!=null&&(budget.signum()<0||budget.compareTo(new BigDecimal("9999999"))>0))throw new BusinessException(400,"INVALID_BUDGET","预算超出允许范围");
  if(keyword==null){var terms=new ArrayList<String>();for(String name:names)if(!name.isBlank()&&query.contains(name))terms.add(name);
   for(String term:List.of("台灯","阅读灯","托特包","保温杯","杯子","水杯","耳机","音箱","笔记本","帆布包","收纳","花器"))if(query.contains(term)&&names.stream().anyMatch(n->n.contains(term)))terms.add(term);
   // 首页示例使用口语，只有商品名称中实际存在的词才参与检索。
   if(terms.isEmpty()){
    if((query.contains("杯子")||query.contains("水杯"))&&names.stream().anyMatch(n->n.contains("杯")))terms.add("杯");
    if(query.contains("背什么包")&&names.stream().anyMatch(n->n.contains("包")))terms.add("包");
    if(query.contains("阅读灯")&&names.stream().anyMatch(n->n.contains("阅读台灯")))terms.add("阅读台灯");
   }
   keyword=terms.stream().max(Comparator.comparingInt(String::length)).orElse(null);
  }
  return new Filters(category,budget,keyword);
 }
}
