package com.mall.service;
import com.mall.pojo.*;
public interface AccountService {
 User register(AccountRequests.Register request);
 User login(AccountRequests.Login request);
 User require(long id,int version);
 User profile(long id,String nickname);
 User password(long id,AccountRequests.Password request);
}
