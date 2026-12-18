/*
 * 发票文件服务 | Lee y calcula facturas de ejemplo.
 *     1. 从服务器配置的资源解析数组 | Lee la lista del recurso elegido por el servidor.
 *     2. 复用发票服务校验和计算 | Reutiliza el servicio para validar y calcular.
 *     3. 只返回预览结果 | Devuelve el resultado sin dar de alta la factura.
 */

package com.fiscaleasy.service;

import com.fiscaleasy.model.Factura_发票;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;

@Service
public class FacturasJson_发票文件 {
    // ┌─ T05 · 输入与输出对象 | Datos de entrada y resultado ──────────────────────┐
    // 发票输入 | Seis datos que acepta la API para calcular una factura.
    public record Entrada_发票输入(String numero, String tipo, LocalDate fecha, String contraparte,
            BigDecimal baseImponible, BigDecimal tipoIva) {}

    // 试算结果 | Número, cuota, total y estado de la deducción devueltos al cliente.
    public record Resultado_试算结果(String numero, BigDecimal cuotaIva, BigDecimal total, boolean deduccionPendiente) {}
    // └─ T05 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 样例资源 | Recurso elegido por la configuración del servidor.
    private final Resource archivo_样例资源;

    // 转换器 | Convierte objetos Java y texto JSON con Jackson.
    private final ObjectMapper json_转换器;

    private final Facturas_发票服务 facturas_发票服务;

    // ┌─ A04 · 服务器选择并打开文件 | Abrir el recurso configurado ────────────────┐
    // 从配置接收文件地址与依赖 | Recibe el recurso configurado y los servicios que lo procesan.
    public FacturasJson_发票文件(
            @Value("${fiscaleasy.facturas-json:classpath:datos/facturas.json}") Resource archivo_样例资源,
            ObjectMapper json_转换器, Facturas_发票服务 facturas_发票服务) {
        this.archivo_样例资源 = archivo_样例资源;
        this.json_转换器 = json_转换器;
        this.facturas_发票服务 = facturas_发票服务;
    }

    // 打开文件 | Abre el recurso para su lectura.
    private InputStream abrir_打开文件() throws IOException {
        // NIO 区分缺失和被占用的文件，JAR 中的资源直接按流读取 | NIO distingue un fichero ausente de uno bloqueado. Dentro del JAR se usa el flujo del recurso.
        return archivo_样例资源.isFile() ? Files.newInputStream(archivo_样例资源.getFile().toPath())
                : archivo_样例资源.getInputStream();
    }
    // └─ A04 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // ┌─ T03b · 读取并校验 JSON 数组 | Leer y validar el array JSON ───────────────┐
    /*
     * 解析发票列表 | Lee el array JSON y valida cada entrada con las reglas de facturación.
     *     1. 打开资源并在离开时关闭流 | Abre el recurso y cierra el flujo al salir.
     *     2. 把 JSON 数组还原为发票列表 | Convierte el array JSON en una lista de entradas.
     *     3. 空数组有效，逐张检查非空项 | Acepta una lista vacía y valida cada factura.
     */
    public List<Entrada_发票输入> leer_解析发票列表() throws IOException {
        try (var flujo_输入流 = abrir_打开文件()) {
            List<Entrada_发票输入> datos_数据 = json_转换器.readerForListOf(
                    Entrada_发票输入.class).readValue(flujo_输入流);
            if (datos_数据 == null || datos_数据.contains(null)) {
                throw new IllegalStateException("Se esperaba una lista de facturas.");
            }
            // 在返回整张清单前，用单张试算的规则检查每一行 | Aplica las reglas del cálculo individual antes de devolver la lista.
            datos_数据.forEach(this::calcular_试算发票);
            return datos_数据;
        } catch (JsonProcessingException | IllegalArgumentException ex_异常) {
            throw new IllegalStateException("El archivo de facturas contiene datos incorrectos.", ex_异常);
        }
    }
    // └─ T03b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ T04b · 试算后直接返回 | Calcular sin guardar ─────────────────────────────┐
    /*
     * 试算发票 | Calcula la cuota y el total sin guardar la factura.
     *     1. 创建未入库的临时发票 | Construye una factura temporal sin titular persistente.
     *     2. 复用手工录入时的校验和金额规则 | Aplica la misma validación y el mismo cálculo que el formulario.
     *     3. 返回四个字段，不确认抵扣 | Devuelve cuatro campos y deja pendiente la deducción de las compras.
     */
    public Resultado_试算结果 calcular_试算发票(Entrada_发票输入 datos_数据) {
        Factura_发票 factura_发票 = new Factura_发票(null, datos_数据.tipo(), datos_数据.numero(),
                datos_数据.fecha(), datos_数据.contraparte(),
                datos_数据.baseImponible(), datos_数据.tipoIva(), null);
        // 这一步只填充金额，实际入库需要另行调用保存方法 | Este paso calcula los importes sin llamar al método de guardado.
        facturas_发票服务.prepararParaGuardar_校验并计算(factura_发票);
        return new Resultado_试算结果(factura_发票.getNumero(), factura_发票.getCuotaIva(),
                factura_发票.getTotal(), factura_发票.isDeduccionPendiente());
    }
    // └─ T04b · 结束 Fin ──────────────────────────────────────────────────────────┘
}
