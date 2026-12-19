package com.mall.config;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.slf4j.MDC;
import java.io.IOException;
import java.util.UUID;
@Component
public class RequestTraceFilter extends OncePerRequestFilter {
 protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
  String trace=UUID.randomUUID().toString();MDC.put("traceId",trace);
  try {
   res.setHeader("X-Trace-Id",trace);
   res.setHeader("X-Content-Type-Options","nosniff");
   res.setHeader("Referrer-Policy","same-origin");
   res.setHeader("Cache-Control","no-store");
   chain.doFilter(req,res);
  } finally {
   MDC.remove("traceId");
  }
 }
}
