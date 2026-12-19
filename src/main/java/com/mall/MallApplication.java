package com.mall;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.mybatis.spring.annotation.MapperScan;
@SpringBootApplication @MapperScan("com.mall.mapper")
public class MallApplication { public static void main(String[] args) { SpringApplication.run(MallApplication.class,args); } }
