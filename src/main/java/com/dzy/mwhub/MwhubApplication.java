package com.dzy.mwhub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.dzy.mwhub.config.MwhubProperties;

@SpringBootApplication
@EnableConfigurationProperties(MwhubProperties.class)
public class MwhubApplication {
    public static void main(String[] args) {
        SpringApplication.run(MwhubApplication.class, args);
    }
}
