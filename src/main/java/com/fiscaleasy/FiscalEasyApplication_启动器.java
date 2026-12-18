/*
 * 启动器 | Inicia la aplicación web.
 *     1. 从主类所在包扫描组件 | Descubre los componentes a partir del paquete principal.
 *     2. 加载配置并启动内嵌服务器 | Carga la configuración y arranca el servidor integrado.
 */

package com.fiscaleasy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// ┌─ T01 · 启动 Spring Boot | Iniciar la aplicación ───────────────────────────┐
@SpringBootApplication
public class FiscalEasyApplication_启动器 {
    /*
     * 启动程序 | Arranca Spring y le pasa los argumentos de la consola.
     *     1. 把主类和启动参数传给 Spring | Entrega a Spring la clase principal y los argumentos.
     *     2. 由 Spring 创建控制器、服务和仓库 | Spring crea los controladores, servicios y repositorios.
     */
    public static void main(String[] args_参数) {
        SpringApplication.run(FiscalEasyApplication_启动器.class, args_参数);
    }
}
// └─ T01 · 结束 Fin ───────────────────────────────────────────────────────────┘
