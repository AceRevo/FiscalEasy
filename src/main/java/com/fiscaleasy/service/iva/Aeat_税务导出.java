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

    // 页面和下载共用适用范围 | La pantalla y la descarga admiten el mismo perfil.
    public static boolean admite_支持申报(Preparacion_申报快照.Guardada_历史快照 copia_快照) {
        var d_草稿 = copia_快照.borrador();
        return !copia_快照.desactualizada() && d_草稿.getEjercicio() == 2026 && Contribuyente_纳税人.REGIMEN_GENERAL_一般税制
                .equalsIgnoreCase(d_草稿.getContribuyente().getRegimenFiscal().trim());
    }

    // DR303e26 v1.01，位置从 1 起算 | Posiciones desde 1. Importes en céntimos, N para negativos.
    private static void importe_填写金额(StringBuilder pagina_页, int posicion_位置, BigDecimal valor_金额) {
        String cifras_数字 = valor_金额.abs().movePointRight(2).toBigIntegerExact().toString();
        String signo_符号 = valor_金额.signum() < 0 ? "N" : "";
        int ceros_补零 = 17 - signo_符号.length() - cifras_数字.length();
        if (ceros_补零 < 0) throw new IllegalArgumentException("Importe fuera de rango para el 303.");
        pagina_页.replace(posicion_位置 - 1, posicion_位置 + 16, signo_符号 + "0".repeat(ceros_补零) + cifras_数字);
    }

    // 网页、PDF 和定长文件共用同一组栏位 | Una sola liquidación para la vista, el PDF y el fichero.
    public record Modelo303(String nif, String nombre, int trimestre, Map<Integer, BigDecimal> casillas) {
        BigDecimal valor(int casilla) { return casillas.getOrDefault(casilla, BigDecimal.ZERO); }
    }

    public static Modelo303 datos303_申报栏位(Preparacion_申报快照.Guardada_历史快照 copia_快照) {
        if (!admite_支持申报(copia_快照)) {
            throw new IllegalStateException("Se requiere un borrador vigente de 2026 en régimen general.");
        }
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
    }

    public static byte[] modelo303_生成申报文件(Preparacion_申报快照.Guardada_历史快照 copia_快照, String nifED_开发方税号) {
        Modelo303 datos = datos303_申报栏位(copia_快照);
        String periodo_期间 = "2026" + datos.trimestre() + "T";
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
        // 固定税率及附加税率 | Constantes de las casillas 02, 05, 08, 157, 169, 20 y 23.
        Map.of(2, 225, 5, 303, 8, 342).forEach((n, pos) ->
                p1_首页.replace(pos, pos + 5, String.format(Locale.ROOT, "%05d", datos.valor(n).movePointRight(2).intValueExact())));
        p1_首页.replace(483, 488, "00175").replace(522, 527, "00050")
                .replace(600, 605, "00140").replace(639, 644, "00520");

        // 栏号对应文件中的起始位置 | Casilla y primera posición en cada página del DR303.
        Map.of(1, 209, 3, 231, 4, 287, 6, 309, 7, 326, 9, 348, 27, 696, 28, 713, 29, 730, 45, 1002)
                .forEach((n, pos) -> importe_填写金额(p1_首页, pos, datos.valor(n)));
        importe_填写金额(p1_首页, 1019, datos.valor(46));

        var p3_结果页 = new StringBuilder("<T30303000>" + "0".repeat(413) + " ".repeat(16)
                + "0".repeat(17) + " ".repeat(548) + "</T30303000>");
        p3_结果页.replace(215, 220, datos.valor(65).movePointRight(2).toPlainString());
        Map.of(64, 199, 66, 221, 69, 340, 71, 408)
                .forEach((n, pos) -> importe_填写金额(p3_结果页, pos, datos.valor(n)));
        String did_银行页 = "<T303DID00>" + " ".repeat(182) + "0" + " ".repeat(617) + "</T303DID00>";
        return (cabecera_文件头 + p1_首页 + p3_结果页 + did_银行页 + "</" + etiqueta_标签)
                .getBytes(StandardCharsets.ISO_8859_1);
    }

    // 收票必须在开票当季登记 | El cálculo de FiscalEasy solo admite recepción en el mismo trimestre.
    private static LocalDate recepcion_收票日(Factura_发票 f_发票, Map<String, String> campos_表单) {
        if (f_发票.esExpedida_是否为销票()) return f_发票.getFecha();
        try {
            LocalDate fecha_日期 = LocalDate.parse(campos_表单.getOrDefault("fecha_" + f_发票.getId(), ""));
            if (!fecha_日期.isBefore(f_发票.getFecha()) && fecha_日期.getYear() == 2026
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

    // 保留官方三行表头，逐列写入真实日期和数值 | Conserva las tres cabeceras y los formatos de la plantilla.
    public static byte[] libros_生成账簿(List<Factura_发票> facturas_发票列表, Map<String, String> campos_表单) {
        String iae_活动 = campos_表单.getOrDefault("iae", "").strip().toUpperCase(Locale.ROOT);
        if (!iae_活动.matches("A0[345][0-9]{3,4}")) throw new IllegalArgumentException("Revisa la actividad y el epígrafe IAE.");
        var orden_顺序 = new ArrayList<>(facturas_发票列表);
        orden_顺序.sort(Comparator.comparing((Factura_发票 f) -> recepcion_收票日(f, campos_表单))
                .thenComparing(Factura_发票::getId));
        try (var plantilla_模板 = new ClassPathResource("datos/LibrosIVA-2026.xlsx").getInputStream();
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
                escribir_按列填写(fila_行, "A", 2026, Periodo_纳税期间.trimestreDe_计算所属季度(f_发票.getFecha()) + "T",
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
}
