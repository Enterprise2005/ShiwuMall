package com.mall.mapper;
import com.mall.pojo.User;
import org.apache.ibatis.annotations.Param;
public interface UserMapper {
 @org.apache.ibatis.annotations.Update("UPDATE mall_user SET role='ADMIN' WHERE username='admin'") void promoteDemoAdmin();
 User findById(long id);
 User findByUsername(String username);
 void insert(@Param("username") String username,@Param("passwordHash") String passwordHash,@Param("nickname") String nickname);
 void updateNickname(@Param("id") long id,@Param("nickname") String nickname);
 int updatePassword(@Param("id") long id,@Param("oldHash") String oldHash,@Param("hash") String hash);
}
