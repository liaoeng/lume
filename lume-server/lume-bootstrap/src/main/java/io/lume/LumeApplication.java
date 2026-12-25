package io.lume;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Pure executable bootstrap shell for Lume Server (zero business logic).
 */
@EnableAsync
@EnableScheduling
@MapperScan("io.lume.**.infrastructure.persistence.mapper")
@SpringBootApplication(scanBasePackages = "io.lume")
public class LumeApplication {

    public static void main(String[] args) {
        SpringApplication.run(LumeApplication.class, args);
    }
}
