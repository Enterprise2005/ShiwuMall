package com.mall.service.impl;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class GatewayProtocolTest {
    @Test void handlesProviderResponsesWithoutExternalTraffic() throws Exception {
        var json = new ObjectMapper();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var code = new AtomicInteger(200);
        var reply = new AtomicReference<>("{\"choices\":[{\"message\":{\"content\":\"选项\"}}]}");
        var sent = new AtomicReference<String>();
        var calls = new AtomicInteger();
        server.createContext("/chat/completions", exchange -> {
            try (exchange) {
                calls.incrementAndGet();
                sent.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (code.get() == 302) exchange.getResponseHeaders().set("Location", "/chat/completions");
                var bytes = reply.get().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(code.get(), bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        // 仅替换测试线程内的服务地址解析，真实网关仍使用部署白名单。
        try (var endpoints = mockStatic(GuideEndpoint.class, org.mockito.Mockito.withSettings().mockMaker(org.mockito.MockMakers.INLINE))) {
            String url = "https://fixture.invalid";
            endpoints.when(() -> GuideEndpoint.validate(url, "fixture.invalid"))
                .thenReturn(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/chat/completions"));
            var gateway = new OpenAiGateway(json, "fixture.invalid");
            List<Map<String,String>> messages = List.of(Map.of("role","user","content","灯"));
            assertEquals("选项", gateway.explain(url,"fixture","unused",5,messages));
            var body = json.readTree(sent.get());
            assertEquals("fixture", body.path("model").asText());
            assertTrue(body.path("stream").isBoolean());
            assertFalse(body.path("stream").asBoolean());
            assertEquals("灯", body.path("messages").path(0).path("content").asText());
            for (int status : List.of(302,400,401,429,500,503)) {
                code.set(status);
                var failure = assertThrows(IllegalStateException.class,
                    () -> gateway.explain(url,"fixture","unused",5,messages));
                assertTrue(failure.getMessage().contains(String.valueOf(status)));
            }
            assertEquals(7, calls.get());
            code.set(200);
            for (String value : List.of("", "{}", "{", "null", "{\"choices\":[]}",
                    "{\"choices\":[{\"message\":{\"content\":true}}]}",
                    "{\"choices\":[{\"message\":{\"content\":\" \"}}]}")) {
                reply.set(value);
                assertThrows(RuntimeException.class, () -> gateway.explain(url,"fixture","unused",5,messages));
            }
            reply.set("x".repeat(65537));
            assertThrows(java.util.concurrent.ExecutionException.class,
                () -> gateway.explain(url,"fixture","unused",5,messages));
        } finally {
            server.stop(0);
        }
    }
}
