package com.mall.service.impl;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.SecureRandom;
import java.util.*;
import java.nio.charset.StandardCharsets;
@Component
public class GuideSecretCipher {
 private final String master;
 public GuideSecretCipher(@Value("${AI_CONFIG_MASTER_KEY:}")String master){this.master=master;}
 private SecretKeySpec key(){byte[] bytes=Base64.getDecoder().decode(master);if(bytes.length!=32)throw new IllegalStateException("请配置32字节Base64主密钥");return new SecretKeySpec(bytes,"AES");}
 public String encrypt(String text)throws Exception{byte[] nonce=new byte[12];new SecureRandom().nextBytes(nonce);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(),new GCMParameterSpec(128,nonce));byte[] encrypted=c.doFinal(text.getBytes(StandardCharsets.UTF_8));byte[] all=new byte[nonce.length+encrypted.length];System.arraycopy(nonce,0,all,0,12);System.arraycopy(encrypted,0,all,12,encrypted.length);return Base64.getEncoder().encodeToString(all);}
 public String decrypt(String text)throws Exception{byte[] all=Base64.getDecoder().decode(text);if(all.length<28)throw new IllegalArgumentException("配置密文无效");Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Arrays.copyOf(all,12)));return new String(c.doFinal(Arrays.copyOfRange(all,12,all.length)),StandardCharsets.UTF_8);}
}
