package com.mall;
import com.mall.config.DemoAdminInitializer;
import com.mall.mapper.UserMapper;
import com.mall.pojo.User;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DemoAdminInitializerTest {
 private UserMapper existing(String role){return (UserMapper)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{UserMapper.class},(p,m,a)->{assertEquals("findByUsername",m.getName(),"Existing accounts must not be changed");return new User(1L,"admin","hash","name",role,true,0);});}
 @Test void ordinaryAdminNameCannotSilentlyDisableBootstrap(){assertThrows(IllegalStateException.class,()->new DemoAdminInitializer(existing("USER"),"").run(null));}
 @Test void existingAdministratorIsPreserved(){assertDoesNotThrow(()->new DemoAdminInitializer(existing("ADMIN"),"").run(null));}
}
