package com.fiscaleasy;

import org.springframework.boot.SpringApplication;

/**
 * Lanzador ASCII para Windows (CP1252), IntelliJ IDEA y Maven spring-boot:run.
 * Delega el arranque en FiscalEasyApplication_启动器 sin duplicar @SpringBootApplication.
 */
public final class FiscalEasyApplication {

    private FiscalEasyApplication() {}

    // ┌─ T01a · 兼容启动入口 | Lanzador para Windows ──────────────────────────────┐
    public static void main(String[] args) {
        SpringApplication.run(FiscalEasyApplication_启动器.class, args);
    }
    // └─ T01a · 结束 Fin ──────────────────────────────────────────────────────────┘
}
