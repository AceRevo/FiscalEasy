package com.fiscaleasy;

import org.springframework.boot.SpringApplication;

/**
 * Lanzador ASCII para Windows (CP1252), IntelliJ IDEA y Maven spring-boot:run.
 * Delega el arranque en FiscalEasyApplication_启动器 sin duplicar @SpringBootApplication.
 */
public final class FiscalEasyApplication {

    private FiscalEasyApplication() {}

    public static void main(String[] args) {
        SpringApplication.run(FiscalEasyApplication_启动器.class, args);
    }
}
