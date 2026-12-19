package com.mall.service.impl;
import java.net.*;
import java.util.*;
public final class GuideEndpoint {
 private GuideEndpoint(){}
 public static URI validate(String raw,String hosts)throws Exception {
  URI uri=URI.create(raw);
  if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||(uri.getPort()!=-1&&uri.getPort()!=443))throw new IllegalArgumentException("模型地址必须为HTTPS公网地址，且不能包含账户、查询参数或自定义端口");
  var allowed=Arrays.stream(hosts.split(",")).map(s->s.trim().toLowerCase(Locale.ROOT)).filter(s->!s.isBlank()).toList();
  if(!allowed.contains(uri.getHost().toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("服务商域名未被部署配置授权");
  for(InetAddress address:InetAddress.getAllByName(uri.getHost())){
   byte[] b=address.getAddress();int first=Byte.toUnsignedInt(b[0]);
   if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress()||(b.length==4&&(first==0||first>=224||(first==100&&(Byte.toUnsignedInt(b[1])&192)==64)||(first==198&&(Byte.toUnsignedInt(b[1])==18||Byte.toUnsignedInt(b[1])==19))))||(b.length==16&&(first&254)==252))throw new IllegalArgumentException("不允许访问内部网络");
  }
  return URI.create(raw.replaceAll("/+$","")+"/chat/completions");
 }
}
