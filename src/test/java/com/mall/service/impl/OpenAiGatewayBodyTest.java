package com.mall.service.impl;
import org.junit.jupiter.api.Test;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import static org.junit.jupiter.api.Assertions.*;
class OpenAiGatewayBodyTest {
 @Test void oversizedResponsesCancelBeforeAccumulatingBody(){var body=new OpenAiGateway.LimitedBody();boolean[] cancelled={false};body.onSubscribe(new Flow.Subscription(){public void request(long n){}public void cancel(){cancelled[0]=true;}});body.onNext(List.of(ByteBuffer.allocate(65537)));assertTrue(cancelled[0]);assertThrows(CompletionException.class,()->body.getBody().toCompletableFuture().join());}
 @Test void validSmallBodyCompletes(){var body=new OpenAiGateway.LimitedBody();body.onSubscribe(new Flow.Subscription(){public void request(long n){}public void cancel(){}});body.onNext(List.of(ByteBuffer.wrap("ok".getBytes())));body.onComplete();assertArrayEquals("ok".getBytes(),body.getBody().toCompletableFuture().join());}
 @Test void interruptedWaitCancelsRequestAndPreservesInterrupt(){var pending=new CompletableFuture<java.net.http.HttpResponse<byte[]>>();try{Thread.currentThread().interrupt();assertThrows(InterruptedException.class,()->OpenAiGateway.awaitResponse(pending,30));assertTrue(pending.isCancelled());assertTrue(Thread.currentThread().isInterrupted());}finally{Thread.interrupted();}}
 @Test void timedOutWaitCancelsRequest(){var pending=new CompletableFuture<java.net.http.HttpResponse<byte[]>>();assertThrows(TimeoutException.class,()->OpenAiGateway.awaitResponse(pending,0));assertTrue(pending.isCancelled());}
}
