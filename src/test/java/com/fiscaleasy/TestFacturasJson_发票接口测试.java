/*
 * 发票接口测试 | Prueba el contrato JSON con MockMvc.
 *     1. 用临时文件模拟内容变化和错误 | Simula cambios y fallos con un fichero temporal.
 *     2. 提交不同发票并核对金额 | Envía distintas facturas y comprueba los importes.
 */

package com.fiscaleasy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TestFacturasJson_发票接口测试 {
    private static final String API_接口路径 = "/api/facturas";
    private static final String VENTA_销售样例 = """
            {"numero":"A1","tipo":"EXPEDIDA","fecha":"2026-11-02",
             "contraparte":"Cliente","baseImponible":100,"tipoIva":21}
            """;

    // 临时目录 | JUnit crea y limpia este directorio de prueba.
    @TempDir
    static Path directorio_临时目录;

    // 模拟客户端 | Simula peticiones sin abrir un puerto de red.
    @Autowired
    MockMvc mvc_模拟客户端;

    // 配置临时文件 | Dirige la prueba al archivo del directorio temporal.
    @DynamicPropertySource
    static void archivo_配置临时文件(DynamicPropertyRegistry propiedades_配置项) {
        propiedades_配置项.add("fiscaleasy.facturas-json",
                () -> directorio_临时目录.resolve("facturas.json").toUri().toString());
    }

    // ┌─ P01 · 更换样例和损坏文件 | Probar cambios y errores del fichero ──────────┐
    /*
     * 反复读取与报错 | Cambia el fichero entre consultas y comprueba los códigos de error.
     *     1. 依次模拟缺文件和不可读路径 | Simula un archivo ausente y una ruta ilegible.
     *     2. 改写临时文件，检查每次 GET 都重新读取 | Cambia el fichero y comprueba cada GET.
     *     3. 再用损坏或不完整的数据复测 | Prueba también datos dañados o incompletos.
     */
    @Test
    void lecturaConCambios_反复读取与报错() throws Exception {
        Path archivo_文件 = directorio_临时目录.resolve("facturas.json");
        mvc_模拟客户端.perform(get(API_接口路径)).andExpect(status().isNotFound()).andExpect(
                jsonPath("$.error").exists());
        Files.createDirectory(archivo_文件);
        mvc_模拟客户端.perform(get(API_接口路径)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").exists());
        Files.delete(archivo_文件);
        for (String datos_样例内容 : new String[]{"[]", "[" + VENTA_销售样例 + "]",
                "[" + VENTA_销售样例.replace("A1", "B2") + "]"}) {
            // 请求前改写测试文件，确认结果确实来自文件 | Cambia el fichero temporal para verificar que el GET vuelve a leerlo.
            Files.writeString(archivo_文件, datos_样例内容);
            mvc_模拟客户端.perform(get(API_接口路径)).andExpect(status().isOk()).andExpect(
                    content().contentTypeCompatibleWith(APPLICATION_JSON))
                    .andExpect(content().json(datos_样例内容));
            assertThat(Files.readString(archivo_文件)).isEqualTo(datos_样例内容);
        }
        for (String datos_样例内容 : new String[]{"[", "null", "[null]", "[{}]", "[] []"}) {
            Files.writeString(archivo_文件, datos_样例内容);
            mvc_模拟客户端.perform(get(API_接口路径)).andExpect(status().isConflict()).andExpect(
                    jsonPath("$.error").exists());
        }
    }
    // └─ P01 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // ┌─ P02 · 试算结果与错误请求 | Comprobar el cálculo y los errores ────────────┐
    // 试算不入库 | Verifica el resultado y el estado pendiente de una compra.
    @Test
    void calculoSinAlta_试算不入库() throws Exception {
        mvc_模拟客户端.perform(post(API_接口路径).contentType(APPLICATION_JSON).content(VENTA_销售样例))
                .andExpect(status().isOk()).andExpect(jsonPath("$.numero").value("A1"))
                .andExpect(jsonPath("$.cuotaIva").value(21)).andExpect(jsonPath("$.total").value(121));
        String compra_采购发票 = VENTA_销售样例.replace("EXPEDIDA", "RECIBIDA").replace("100", "50");
        mvc_模拟客户端.perform(post(API_接口路径).contentType(APPLICATION_JSON).content(compra_采购发票))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(60.50))
                .andExpect(jsonPath("$.deduccionPendiente").value(true));
        for (String datos_样例内容 : new String[]{"{", "{}", "null", VENTA_销售样例 + "{}",
                VENTA_销售样例.replace("21", "18")}) {
            mvc_模拟客户端.perform(post(API_接口路径).contentType(APPLICATION_JSON).content(datos_样例内容))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        }
    }
    // └─ P02 · 结束 Fin ───────────────────────────────────────────────────────────┘
}
