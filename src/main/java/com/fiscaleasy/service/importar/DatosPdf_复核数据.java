/*
 * PDF复核数据 | Recoge los campos revisados de una factura PDF.
 *     1. 先保留表单原文 | Conserva los valores del formulario como texto.
 *     2. 转换日期和金额并汇总错误 | Convierte fechas e importes y reúne los errores.
 */

package com.fiscaleasy.service.importar;

import com.fiscaleasy.service.iva.Periodo_纳税期间;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

// 组件名对应表单或 JSON 中的字段 | Los componentes conservan los nombres del formulario o del JSON.
public record DatosPdf_复核数据(String numero, String fecha, String contraparte, String baseImponible,
            String tipoIva, String descripcion, String nifProveedor) {
    private static final DateTimeFormatter FECHA_ESPANOLA_西班牙日期 =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    // 转换复核数据 | Convierte el formulario revisado en una fila con sus posibles errores.
    Importacion_发票导入.Fila_预览行 convertir_转换复核数据(String tipo_类型, String origen_来源) {
        List<String> errores_错误列表 = new ArrayList<>();
        String numeroFactura_发票号 = texto_校验文本(numero, "número", 40, true, errores_错误列表);
        String parte_交易方 = texto_校验文本(contraparte, "contraparte", 120, true, errores_错误列表);
        String concepto_摘要 = texto_校验文本(descripcion, "descripción", 255, false, errores_错误列表);
        LocalDate dia_日期 = fechaRevisada_解析复核日期(errores_错误列表);
        BigDecimal base_计税基础 = importe_解析计税基础(errores_错误列表);
        BigDecimal iva_税率 = porcentaje_解析税率(errores_错误列表);
        String nif_税号 = Importacion_发票导入.validarNif_校验供应商税号(tipo_类型,
                nifProveedor, errores_错误列表);
        return new Importacion_发票导入.Fila_预览行(1, tipo_类型,
                numeroFactura_发票号, dia_日期, parte_交易方,
                base_计税基础, iva_税率, concepto_摘要, nif_税号, origen_来源, List.copyOf(errores_错误列表));
    }

    // 校验文本 | Comprueba los campos obligatorios y su longitud.
    private String texto_校验文本(String valor_值, String campo_字段, int maximo_上限,
            boolean obligatorio_必填, List<String> errores_错误列表) {
        String limpio_清理后文本 = limpiar_清理空白(valor_值);
        if (limpio_清理后文本.isEmpty()) {
            if (obligatorio_必填) {
                errores_错误列表.add(campo_字段 + ": obligatorio.");
            }
            return null;
        }
        if (limpio_清理后文本.length() > maximo_上限) {
            errores_错误列表.add(campo_字段 + ": máximo " + maximo_上限 + " caracteres.");
            return null;
        }
        return limpio_清理后文本;
    }

    // 解析复核日期 | Acepta una fecha española o ISO y valida el año.
    private LocalDate fechaRevisada_解析复核日期(List<String> errores_错误列表) {
        String valor_值 = limpiar_清理空白(fecha);
        try {
            LocalDate dia_日期 = LocalDate.parse(valor_值,
                    valor_值.contains("/") ? FECHA_ESPANOLA_西班牙日期 : DateTimeFormatter.ISO_LOCAL_DATE);
            Periodo_纳税期间.ejercicio_确定年度范围(dia_日期.getYear());
            return dia_日期;
        } catch (DateTimeParseException | IllegalArgumentException ex_异常) {
            errores_错误列表.add("fecha: usa una fecha válida en DD/MM/AAAA o AAAA-MM-DD (ejercicio 1000 a 9999).");
            return null;
        }
    }

    // 解析计税基础 | Interpreta el separador decimal sin adivinar importes ambiguos.
    private BigDecimal importe_解析计税基础(List<String> errores_错误列表) {
        String valor_值 = limpiar_清理空白(baseImponible).replaceFirst("(?iu)\\s*(?:eur|€)$", "").strip();
        if (valor_值.matches("[0-9]{1,3}(?:\\.[0-9]{3}){1,3},[0-9]{1,2}")) {
            // 只有匹配西班牙千位与小数格式后才去掉点号 | Elimina el punto solo cuando se reconoce el formato español de millares.
            valor_值 = valor_值.replace(".", "");
        }
        if (valor_值.matches("[0-9]{1,10}(?:[.,][0-9]{1,2})?")) {
            return new BigDecimal(valor_值.replace(',', '.'));
        }
        errores_错误列表.add(
                "base imponible: usa un importe con hasta dos decimales. Si hay dudas, quita el separador de miles.");
        return null;
    }

    // 解析税率 | Convierte el porcentaje escrito en un número decimal.
    private BigDecimal porcentaje_解析税率(List<String> errores_错误列表) {
        String valor_值 = limpiar_清理空白(tipoIva).replaceFirst("\\s*%$", "").strip();
        if (valor_值.matches("[0-9]{1,3}(?:[.,][0-9]{1,2})?")) {
            return new BigDecimal(valor_值.replace(',', '.'));
        }
        errores_错误列表.add("tipo de IVA: indica 4, 10 o 21.");
        return null;
    }

    // 清理空白 | Quita espacios y convierte un valor ausente en texto vacío.
    private String limpiar_清理空白(String valor_值) {
        return valor_值 == null ? "" : valor_值.strip();
    }
}
