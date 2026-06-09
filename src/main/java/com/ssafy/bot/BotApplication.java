package com.ssafy.bot;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.ssafy.bot.dao")
public class BotApplication {

    public static void main(String[] args) {
        // 배포 리전(시드니 등)과 무관하게 애플리케이션 기본 타임존을 한국 시간으로 고정
        // TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        SpringApplication.run(BotApplication.class, args);
    }
}
