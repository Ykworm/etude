package com.etude.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.etude.server.mapper")
public class EtudeServerApplication {

  public static void main(String[] args) {
    SpringApplication.run(EtudeServerApplication.class, args);
  }
}
