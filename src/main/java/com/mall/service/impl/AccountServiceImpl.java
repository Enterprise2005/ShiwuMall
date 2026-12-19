package com.mall.service.impl;
import com.mall.service.AccountService;
import com.mall.mapper.UserMapper;
import com.mall.pojo.*;
import com.mall.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.dao.DuplicateKeyException;
@Service
public class AccountServiceImpl implements AccountService {
 private final UserMapper users; private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(12);
 private final String dummy=encoder.encode("unused-password-for-timing");
 public AccountServiceImpl(UserMapper users){this.users=users;}
 @Transactional public User register(AccountRequests.Register r){
  validateBytes(r.password());
  try {users.insert(r.username(),encoder.encode(r.password()),r.nickname().strip());}
  catch(DuplicateKeyException e){throw new BusinessException(409,"USERNAME_EXISTS","用户名已存在");}
  return users.findByUsername(r.username());
 }
 public User login(AccountRequests.Login r){
  validateBytes(r.password());
  User u=r.username()!=null&&r.username().matches("[a-zA-Z0-9_]{4,32}")?users.findByUsername(r.username()):null;
  boolean matches=encoder.matches(r.password(),u==null?dummy:u.passwordHash());
  if(!matches||u==null||!u.enabled()) throw new BusinessException(401,"LOGIN_FAILED","用户名或密码错误，或账户已停用");
  return u;
 }
 public User require(long id,int version){User u=users.findById(id);if(u==null||!u.enabled()||u.sessionVersion()!=version)throw new BusinessException(401,"SESSION_EXPIRED","请重新登录");return u;}
 @Transactional public User profile(long id,String nickname){users.updateNickname(id,nickname.strip());return users.findById(id);}
 @Transactional public User password(long id,AccountRequests.Password r){
  validateBytes(r.oldPassword()); validateBytes(r.newPassword()); User u=users.findById(id);
  if(!encoder.matches(r.oldPassword(),u.passwordHash()))throw new BusinessException(400,"PASSWORD_INVALID","原密码不正确");
  if(users.updatePassword(id,u.passwordHash(),encoder.encode(r.newPassword()))!=1)throw new BusinessException(409,"ACCOUNT_CHANGED","账户已变更，请重新登录");
  return users.findById(id);
 }
 private static void validateBytes(String password){
  try{if(java.nio.charset.StandardCharsets.UTF_8.newEncoder().encode(java.nio.CharBuffer.wrap(password)).remaining()>72)throw new BusinessException(400,"PASSWORD_TOO_LONG","密码 UTF-8 编码不能超过72字节");}
  catch(java.nio.charset.CharacterCodingException e){throw new BusinessException(400,"PASSWORD_INVALID_ENCODING","密码包含无效 Unicode 字符");}
 }
}
