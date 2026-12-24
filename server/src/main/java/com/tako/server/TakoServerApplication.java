package com.tako.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.tako.server.mapper")
public class TakoServerApplication {

  public static void main(String[] args) {
    SpringApplication.run(TakoServerApplication.class, args);
  }
}
