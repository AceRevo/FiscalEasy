package com.fiscaleasy.service.iva;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.Factura_发票;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.fiscaleasy.service.Contribuyentes_纳税人服务.validarNif_校验税号;

/*
 * AEAT 2026 导出 | Genera ficheros locales para su validación en la sede.
 *     1. 季度 303 使用有效快照 | El 303 usa el detalle vigente del trimestre.
 *     2. 账簿从一月累计 | Los libros incluyen el ejercicio hasta el cierre elegido.
 */
public final class Aeat_税务导出 {
    private Aeat_税务导出() {}

    public static final int EJERCICIO_年度 = 2026;
    private static final String REQUISITO_适用条件 =
            "Se requiere un borrador vigente de " + EJERCICIO_年度 + " en régimen general.";

    // ┌─ D17a · 定长栏位的位置 | Posiciones del fichero de longitud fija ──────────┐
    // DR303 2026 v1.01，页内起始位置从 1 算起 | Posiciones desde 1 dentro de cada página.
    private static final int ANCHO_IMPORTE_金额宽度 = 17, ANCHO_TIPO_比例宽度 = 5;
    // 第 1 页 | Liquidación del régimen general.
    private static final int BASE_4 = 209, TIPO_4 = 226, CUOTA_4 = 231;
    private static final int BASE_10 = 287, TIPO_10 = 304, CUOTA_10 = 309;
    private static final int BASE_21 = 326, TIPO_21 = 343, CUOTA_21 = 348;
    private static final int RECARGO_157 = 484, RECARGO_169 = 523, RECARGO_20 = 601, RECARGO_23 = 640;
    private static final int IVA_DEVENGADO_27 = 696, BASE_COMPRAS_28 = 713, CUOTA_COMPRAS_29 = 730;
    private static final int IVA_DEDUCIBLE_45 = 1002, RESULTADO_REGIMEN_46 = 1019;
    // 第 3 页 | Resultado y atribución al Estado.
    private static final int SUMA_64 = 199, PORCENTAJE_ESTADO_65 = 216, CUOTA_ESTADO_66 = 221;
    private static final int RESULTADO_69 = 340, LIQUIDACION_71 = 408;
    // └─ D17a · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ D18b · 判断 303 是否可用 | Comprobar si se admite el modelo 303 ──────────┐
    // 页面和下载共用适用范围 | La pantalla y la descarga admiten el mismo perfil.
    public static boolean admite_支持申报(Preparacion_申报快照.Guardada_历史快照 copia_快照) {
        var d_草稿 = copia_快照.borrador();
        return !copia_快照.desactualizada() && d_草稿.getEjercicio() == EJERCICIO_年度 && Contribuyente_纳税人.REGIMEN_GENERAL_一般税制
                .equalsIgnoreCase(d_草稿.getContribuyente().getRegimenFiscal().trim());
    }
    // └─ D18b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // DR303e26 v1.01，位置从 1 起算 | Posiciones desde 1. Importes en céntimos, N para negativos.
    private static void importe_填写金额(StringBuilder pagina_页, int posicion_位置, BigDecimal valor_金额) {
        String cifras_数字 = valor_金额.abs().movePointRight(2).toBigIntegerExact().toString();
        String signo_符号 = valor_金额.signum() < 0 ? "N" : "";
        int ceros_补零 = ANCHO_IMPORTE_金额宽度 - signo_符号.length() - cifras_数字.length();
        if (ceros_补零 < 0) throw new IllegalArgumentException("Importe fuera de rango para el 303.");
        int inicio = posicion_位置 - 1;
        pagina_页.replace(inicio, inicio + ANCHO_IMPORTE_金额宽度, signo_符号 + "0".repeat(ceros_补零) + cifras_数字);
    }

    // 百分比使用两位隐含小数 | El tipo se expresa en centésimas de punto porcentual.
    private static void tipo_填写比例(StringBuilder pagina, int posicion, BigDecimal porcentaje) {
        int inicio = posicion - 1;
        String cifras = porcentaje.movePointRight(2).toBigIntegerExact().toString();
        pagina.replace(inicio, inicio + ANCHO_TIPO_比例宽度, "0".repeat(ANCHO_TIPO_比例宽度 - cifras.length()) + cifras);
    }

    // 网页、PDF 和定长文件共用同一组栏位 | Una sola liquidación para la vista, el PDF y el fichero.
    public record Modelo303(String nif, String nombre, int trimestre, Map<Integer, BigDecimal> casillas) {
        BigDecimal valor(int casilla) { return casillas.getOrDefault(casilla, BigDecimal.ZERO); }
    }

    public static void exigirVigente_检查适用条件(Preparacion_申报快照.Guardada_历史快照 copia_快照) {
        if (!admite_支持申报(copia_快照)) throw new IllegalStateException(REQUISITO_适用条件);
    }

    public static Modelo303 datos303_申报栏位(Preparacion_申报快照.Guardada_历史快照 copia_快照) {
        exigirVigente_检查适用条件(copia_快照);
        var d_草稿 = copia_快照.borrador();
        var datos_明细 = copia_快照.datos();
        String nombre_名称 = datos_明细.titular().strip().toUpperCase(Locale.ROOT);
        if (!nombre_名称.matches("[A-ZÁÉÍÓÚÜÑ0-9 .,'&/-]{1,80}") || !nombre_名称.matches(".*[A-ZÑ].*")) {
            throw new IllegalArgumentException("Revisa el nombre fiscal del titular (hasta 80 caracteres latinos).");
        }
        Map<Integer, BigDecimal> importes_金额 = new HashMap<>();
        for (var f_发票 : datos_明细.facturas()) {
            if (Factura_发票.TIPO_EXPEDIDA_开具类型.equals(f_发票.tipo())) {
                int base_栏位 = switch (f_发票.tasa().intValueExact()) {
                    case 4 -> 1;
                    case 10 -> 4;
                    case 21 -> 7;
                    default -> throw new IllegalArgumentException("Tipo de IVA no admitido.");
                };
                importes_金额.merge(base_栏位, f_发票.base(), BigDecimal::add);
                importes_金额.merge(base_栏位 + 2, f_发票.cuota(), BigDecimal::add);
            } else if (!f_发票.confirmada()) {
                throw new IllegalStateException("Confirma la deducción de " + f_发票.numero());
            } else if (f_发票.deducible().signum() > 0) {
                // 第28栏只汇总可抵扣收票的完整税基 | Casilla 28, base íntegra si la cuota deducible es positiva.
                importes_金额.merge(28, f_发票.base(), BigDecimal::add);
            }
        }
        // ┌─ D16a · 填写 303 核心栏位 | Asignar las casillas del modelo 303 ───────────┐
        importes_金额.put(2, BigDecimal.valueOf(4));
        importes_金额.put(5, BigDecimal.TEN);
        importes_金额.put(8, BigDecimal.valueOf(21));
        importes_金额.put(65, BigDecimal.valueOf(100));
        importes_金额.put(27, d_草稿.getIvaDevengado());
        importes_金额.put(29, d_草稿.getIvaDeducible());
        importes_金额.put(45, d_草稿.getIvaDeducible());
        // 普通境内业务，无其他调整 | Sin saldos previos ni ajustes, 100 % Estado.
        for (int n : new int[]{46, 64, 66, 69, 71}) importes_金额.put(n, d_草稿.getResultado());
        return new Modelo303(validarNif_校验税号(datos_明细.nif()), nombre_名称, d_草稿.getTrimestre(), Map.copyOf(importes_金额));
        // └─ D16a · 结束 Fin ──────────────────────────────────────────────────────────┘
    }

    // ┌─ D17b · 生成 303 定长文件 | Construir el fichero del modelo 303 ───────────┐
    public static byte[] modelo303_生成申报文件(Preparacion_申报快照.Guardada_历史快照 copia_快照, String nifED_开发方税号) {
        Modelo303 datos = datos303_申报栏位(copia_快照);
        String periodo_期间 = Integer.toString(EJERCICIO_年度) + datos.trimestre() + "T";
        String etiqueta_标签 = "T3030" + periodo_期间 + "0000>";
        String cabecera_文件头 = "<" + etiqueta_标签 + "<AUX>" + " ".repeat(70) + "0100    "
                + validarNif_校验税号(nifED_开发方税号) + " ".repeat(213) + "</AUX>";

        // 一般税制，缴款、留抵或零结果 | Régimen general. Ingreso, compensación o resultado cero.
        BigDecimal saldo_差额 = datos.valor(71);
        String tipo_类型 = saldo_差额.signum() > 0 ? "I" : saldo_差额.signum() < 0 ? "C" : "N";
        // 109–130 仅一般税制、非 SII、须报 390 | Solo régimen general, sin SII, obligado al 390.
        var p1_首页 = new StringBuilder("<T30301000> " + tipo_类型 + datos.nif()
                + "%-80s".formatted(datos.nombre()) + periodo_期间 + "223222222         2"
                + (datos.trimestre() == 4 ? "200" : "000")
                + "0".repeat(905) + " ".repeat(534) + "</T30301000>");
        tipo_填写比例(p1_首页, TIPO_4, datos.valor(2));
        tipo_填写比例(p1_首页, TIPO_10, datos.valor(5));
        tipo_填写比例(p1_首页, TIPO_21, datos.valor(8));
        tipo_填写比例(p1_首页, RECARGO_157, new BigDecimal("1.75"));
        tipo_填写比例(p1_首页, RECARGO_169, new BigDecimal("0.50"));
        tipo_填写比例(p1_首页, RECARGO_20, new BigDecimal("1.40"));
        tipo_填写比例(p1_首页, RECARGO_23, new BigDecimal("5.20"));

        Map.of(1, BASE_4, 3, CUOTA_4, 4, BASE_10, 6, CUOTA_10, 7, BASE_21, 9, CUOTA_21,
                27, IVA_DEVENGADO_27, 28, BASE_COMPRAS_28, 29, CUOTA_COMPRAS_29, 45, IVA_DEDUCIBLE_45)
                .forEach((n, pos) -> importe_填写金额(p1_首页, pos, datos.valor(n)));
        importe_填写金额(p1_首页, RESULTADO_REGIMEN_46, datos.valor(46));

        var p3_结果页 = new StringBuilder("<T30303000>" + "0".repeat(413) + " ".repeat(16)
                + "0".repeat(17) + " ".repeat(548) + "</T30303000>");
        tipo_填写比例(p3_结果页, PORCENTAJE_ESTADO_65, datos.valor(65));
        Map.of(64, SUMA_64, 66, CUOTA_ESTADO_66, 69, RESULTADO_69, 71, LIQUIDACION_71)
                .forEach((n, pos) -> importe_填写金额(p3_结果页, pos, datos.valor(n)));
        String did_银行页 = "<T303DID00>" + " ".repeat(182) + "0" + " ".repeat(617) + "</T303DID00>";
        return (cabecera_文件头 + p1_首页 + p3_结果页 + did_银行页 + "</" + etiqueta_标签)
                .getBytes(StandardCharsets.ISO_8859_1);
    }
    // └─ D17b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 收票必须在开票当季登记 | El cálculo de FiscalEasy solo admite recepción en el mismo trimestre.
    private static LocalDate recepcion_收票日(Factura_发票 f_发票, Map<String, String> campos_表单) {
        if (f_发票.esExpedida_是否为销票()) return f_发票.getFecha();
        try {
            LocalDate fecha_日期 = LocalDate.parse(campos_表单.getOrDefault("fecha_" + f_发票.getId(), ""));
            if (!fecha_日期.isBefore(f_发票.getFecha()) && fecha_日期.getYear() == EJERCICIO_年度
                    && Periodo_纳税期间.trimestreDe_计算所属季度(fecha_日期)
                    == Periodo_纳税期间.trimestreDe_计算所属季度(f_发票.getFecha())) return fecha_日期;
        } catch (DateTimeParseException ex_异常) {
            throw new IllegalArgumentException("Falta la fecha de recepción de " + f_发票.getNumero());
        }
        throw new IllegalArgumentException("Revisa la recepción de " + f_发票.getNumero() + " en el mismo trimestre.");
    }

    // 从指定列开始按模板格式填写 | Escribe valores consecutivos respetando el formato de cada columna.
    private static void escribir_按列填写(Row fila_行, String columna_首列, Object... valores_数据) {
        int i = CellReference.convertColStringToIndex(columna_首列);
        for (Object valor_值 : valores_数据) {
            var celda_单元格 = fila_行.createCell(i);
            celda_单元格.setCellStyle(fila_行.getSheet().getColumnStyle(i++));
            if (valor_值 instanceof Number n) celda_单元格.setCellValue(n.doubleValue());
            else if (valor_值 instanceof LocalDate fecha_日期) celda_单元格.setCellValue(fecha_日期);
            else if (valor_值 != null) celda_单元格.setCellValue(valor_值.toString());
        }
    }

    // ┌─ D15c · 套用 AEAT 账簿模板 | Rellenar la plantilla de la AEAT ─────────────┐
    // 保留官方三行表头，逐列写入真实日期和数值 | Conserva las tres cabeceras y los formatos de la plantilla.
    public static byte[] libros_生成账簿(List<Factura_发票> facturas_发票列表, Map<String, String> campos_表单) {
        String iae_活动 = campos_表单.getOrDefault("iae", "").strip().toUpperCase(Locale.ROOT);
        if (!iae_活动.matches("A0[345][0-9]{3,4}")) throw new IllegalArgumentException("Revisa la actividad y el epígrafe IAE.");
        var orden_顺序 = new ArrayList<>(facturas_发票列表);
        orden_顺序.sort(Comparator.comparing((Factura_发票 f) -> recepcion_收票日(f, campos_表单))
                .thenComparing(Factura_发票::getId));
        try (var plantilla_模板 = new ClassPathResource("datos/LibrosIVA-" + EJERCICIO_年度 + ".xlsx").getInputStream();
             var libro_工作簿 = new XSSFWorkbook(plantilla_模板);
             var salida_输出 = new ByteArrayOutputStream()) {
            int recibidas_收票数 = 0;
            for (var f_发票 : orden_顺序) {
                boolean venta_销票 = f_发票.esExpedida_是否为销票();
                if ((!venta_销票 && !f_发票.esRecibida_是否为收票()) || !f_发票.tieneIvaAdmitido_检查税率()
                        || f_发票.getContraparte().length() > 40 || (venta_销票 && f_发票.getNumero().length() > 20)) {
                    throw new IllegalArgumentException("Revisa el tipo, nombre o número de " + f_发票.getNumero());
                }
                String nif_税号 = validarNif_校验税号(f_发票.getNifProveedor() != null ? f_发票.getNifProveedor()
                        : campos_表单.get("nif_" + f_发票.getId()));
                var hoja_表 = libro_工作簿.getSheet(venta_销票 ? "EXPEDIDAS" : "RECIBIDAS");
                var fila_行 = hoja_表.createRow(hoja_表.getLastRowNum() + 1);
                escribir_按列填写(fila_行, "A", EJERCICIO_年度, Periodo_纳税期间.trimestreDe_计算所属季度(f_发票.getFecha()) + "T",
                        "A", iae_活动.substring(1, 3), iae_活动.substring(3), "F1");
                escribir_按列填写(fila_行, "I", f_发票.getFecha());
                if (venta_销票) {
                    escribir_按列填写(fila_行, "L", f_发票.getNumero());
                    escribir_按列填写(fila_行, "P", nif_税号, f_发票.getContraparte(), "01", "S1");
                } else {
                    escribir_按列填写(fila_行, "K", f_发票.getNumero());
                    escribir_按列填写(fila_行, "M", recepcion_收票日(f_发票, campos_表单), Integer.toString(++recibidas_收票数));
                    escribir_按列填写(fila_行, "R", nif_税号, f_发票.getContraparte(), "01", "N", "N", "N");
                    escribir_按列填写(fila_行, "AD", f_发票.getCuotaDeducible());
                }
                escribir_按列填写(fila_行, venta_销票 ? "U" : "Z", f_发票.getTotal(), f_发票.getBaseImponible(),
                        f_发票.getTipoIva(), f_发票.getCuotaIva());
            }
            libro_工作簿.write(salida_输出);
            if (salida_输出.size() > 4 * 1024 * 1024) throw new IllegalArgumentException("El libro supera 4 MB.");
            return salida_输出.toByteArray();
        } catch (IOException ex_异常) {
            throw new IllegalStateException("No se pudo generar el libro AEAT.", ex_异常);
        }
    }
    // └─ D15c · 结束 Fin ──────────────────────────────────────────────────────────┘
}
