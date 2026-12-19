package com.mall.service;
import java.util.List;
import java.util.Map;
public interface AiModelGateway {
 String explain(String baseUrl,String model,String key,int timeout,List<Map<String,String>> messages) throws Exception;
}
