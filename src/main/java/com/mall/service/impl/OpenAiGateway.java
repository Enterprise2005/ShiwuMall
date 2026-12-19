package com.mall.service.impl;
import com.mall.service.AiModelGateway;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
@Component
public class OpenAiGateway implements AiModelGateway {
 // 每次请求和等待响应仍分别受配置的总时限约束。复用连接池与选择器线程。
 private final HttpClient client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
 private final ObjectMapper json;private final String hosts;
 public OpenAiGateway(ObjectMapper json,@Value("${AI_ALLOWED_HOSTS:api.openai.com}")String hosts){this.json=json;this.hosts=hosts;}
 public String explain(String url,String model,String key,int timeout,List<Map<String,String>> messages)throws Exception {
  var endpoint=GuideEndpoint.validate(url,hosts);
  var req=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(timeout)).header("Authorization","Bearer "+key).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("model",model,"messages",messages,"stream",false)))).build();
  var pending=client.sendAsync(req,info -> new LimitedBody());
  HttpResponse<byte[]> response=awaitResponse(pending,timeout);
  if(response.statusCode()!=200)throw new IllegalStateException("模型HTTP错误："+response.statusCode());
  var result=json.readTree(response.body()).path("choices").path(0).path("message").path("content");
  if(!result.isTextual()||result.asText().isBlank())throw new IllegalStateException("服务商响应协议不匹配");return result.asText();
 }
 static HttpResponse<byte[]> awaitResponse(java.util.concurrent.CompletableFuture<HttpResponse<byte[]>> pending,int timeout)throws java.util.concurrent.ExecutionException,java.util.concurrent.TimeoutException,InterruptedException {
  try{return pending.get(timeout,java.util.concurrent.TimeUnit.SECONDS);}
  catch(java.util.concurrent.TimeoutException e){pending.cancel(true);throw e;}
  catch(InterruptedException e){pending.cancel(true);Thread.currentThread().interrupt();throw e;}
 }
 static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
  private final HttpResponse.BodySubscriber<byte[]> delegate=HttpResponse.BodySubscribers.ofByteArray();
  private java.util.concurrent.Flow.Subscription subscription;private long size;
  public java.util.concurrent.CompletionStage<byte[]> getBody(){return delegate.getBody();}
  public void onSubscribe(java.util.concurrent.Flow.Subscription s){subscription=s;delegate.onSubscribe(s);}
  public void onNext(List<java.nio.ByteBuffer> buffers){for(var buffer:buffers)size+=buffer.remaining();if(size>65536){subscription.cancel();delegate.onError(new IllegalStateException("模型响应过大"));}else delegate.onNext(buffers);}
  public void onError(Throwable e){delegate.onError(e);}
  public void onComplete(){delegate.onComplete();}
 }}
