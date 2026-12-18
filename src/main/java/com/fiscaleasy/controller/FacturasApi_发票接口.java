/*
 * 发票接口控制器 | Expone la API JSON de facturas.
 *     1. 用 GET 查询样例文件 | Consulta el fichero de ejemplo con GET.
 *     2. 用 POST 计算一张发票的金额 | Calcula los importes de una factura con POST.
 *     3. 将异常转换为明确的响应 | Traduce los fallos a respuestas HTTP.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.service.FacturasJson_发票文件;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.Map;

// ┌─ T02 · 接口路径与依赖注入 | Ruta e inyección del servicio ─────────────────┐
@RestController
@RequestMapping(value = "/api/facturas", produces = MediaType.APPLICATION_JSON_VALUE)
public class FacturasApi_发票接口 {
    private final FacturasJson_发票文件 facturas_文件服务;

    public FacturasApi_发票接口(FacturasJson_发票文件 facturas_文件服务) {
        this.facturas_文件服务 = facturas_文件服务;
    }
// └─ T02 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // ┌─ T03a · GET 查询样例 | Consultar las facturas ─────────────────────────────┐
    /*
     * 读取发票列表 | Atiende la consulta GET sin modificar el fichero.
     *     1. 把文件读取交给发票文件服务 | Delega la lectura del fichero en el servicio.
     *     2. 将返回的列表序列化为 JSON 数组 | Spring convierte la lista devuelta en un array JSON.
     */
    @GetMapping
    public List<FacturasJson_发票文件.Entrada_发票输入> listar_读取发票列表() throws IOException {
        return facturas_文件服务.leer_解析发票列表();
    }
    // └─ T03a · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ T04a · POST 接收一张发票 | Recibir una factura en el cuerpo ──────────────┐
    /*
     * 试算发票 | Calcula la cuota y el total sin guardar la factura.
     *     1. 用请求正文创建一张发票的输入对象 | Spring convierte el cuerpo de la petición en una entrada.
     *     2. 把试算结果交给 Spring 写入响应 | Devuelve el cálculo para que Spring escriba la respuesta.
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public FacturasJson_发票文件.Resultado_试算结果 calcular_试算发票(
            @RequestBody FacturasJson_发票文件.Entrada_发票输入 datos_数据) {
        return facturas_文件服务.calcular_试算发票(datos_数据);
    }
    // └─ T04a · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ E02 · 异常转为 HTTP 响应 | Traducir errores a respuestas HTTP ────────────┐
    // 拒绝错误请求 | Devuelve 400 si el cuerpo o sus campos no son válidos.
    @ExceptionHandler({HttpMessageNotReadableException.class, IllegalArgumentException.class})
    public ResponseEntity<Map<String, String>> solicitudInvalida_拒绝错误请求(RuntimeException ex_异常) {
        String mensaje_消息 = ex_异常 instanceof IllegalArgumentException ? ex_异常.getMessage()
                : "Envía una factura JSON válida.";
        return ResponseEntity.badRequest().body(Map.of("error", mensaje_消息));
    }

    // 报告文件错误 | Devuelve 409 si los datos del fichero no forman una lista válida.
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> archivoInvalido_报告文件错误(IllegalStateException ex_异常) {
        return ResponseEntity.status(409).body(Map.of("error", ex_异常.getMessage()));
    }

    // 区分读取错误 | Distingue la ausencia del fichero de un fallo temporal de acceso.
    @ExceptionHandler(IOException.class)
    public ResponseEntity<Map<String, String>> errorDeLectura_区分读取错误(IOException ex_异常) {
        if (ex_异常 instanceof FileNotFoundException || ex_异常 instanceof NoSuchFileException) {
            return ResponseEntity.status(404).body(Map.of("error", "No se encontró el archivo de facturas."));
        }
        return ResponseEntity.status(503).body(Map.of("error", "No se pudo leer el archivo de facturas."));
    }
    // └─ E02 · 结束 Fin ───────────────────────────────────────────────────────────┘
}
