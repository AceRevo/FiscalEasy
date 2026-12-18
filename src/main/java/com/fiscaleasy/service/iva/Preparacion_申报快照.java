/*
 * 申报快照 | Conserva los datos usados en el cálculo.
 *     1. 记录规则版本、发票及异常 | Guarda la versión de las reglas, las facturas y los avisos.
 *     2. 读取旧快照时检查必需字段 | Comprueba los campos obligatorios al recuperar el detalle.
 */

package com.fiscaleasy.service.iva;

import com.fiscaleasy.model.Declaracion_申报草稿;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.repository.OriginalRepo_原件;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// 组件名对应表单或 JSON 中的字段 | Los componentes conservan los nombres del formulario o del JSON.
public record Preparacion_申报快照(String titular, String nif, LocalDate inicio, LocalDate fin,
        Regla_计算规则 regla, List<Linea_发票明细> facturas, List<Incidencia_核对项> incidencias) {
    // ┌─ D14b · 记录规则版本 | Identificar las reglas aplicadas ───────────────────┐
    public static final Regla_计算规则 REGLA_VIGENTE_现行规则 = new Regla_计算规则(
            "IVA-INTERNO-1", "Cálculo trimestral interno con los tipos 4 %, 10 % y 21 %.",
            "Cuota IVA = base × tipo / 100. Las expedidas aportan su cuota al IVA devengado.",
            "Cuota deducible = cuota IVA × porcentaje confirmado / 100. Las recibidas aportan su cuota deducible.",
            "Resultado = suma del IVA devengado − suma del IVA deducible.",
            "Cuotas de cada factura redondeadas a dos decimales (HALF_UP) antes de sumar.");
    // └─ D14b · 结束 Fin ──────────────────────────────────────────────────────────┘

    /*
     * 检查快照完整性 | Comprueba los campos necesarios antes de mostrar o exportar los datos.
     *     1. 先确认草稿及规则的必需字段 | Comprueba los datos del borrador y sus reglas.
     *     2. 再核对每张发票以及每项提示 | Revisa cada factura y cada incidencia.
     */
    public boolean completa_检查快照完整性() {
        return presentes_检查必填值(titular, nif, inicio, fin, regla, facturas, incidencias)
                && presentes_检查必填值(regla.version, regla.alcance, regla.cuota,
                        regla.deduccion, regla.resultado, regla.redondeo)
                && !facturas.isEmpty() && facturas.stream().allMatch(f_明细行 -> f_明细行 != null
                        && f_明细行.completa_核对明细字段())
                && incidencias.stream().allMatch(i_提示项 -> i_提示项 != null
                        && presentes_检查必填值(i_提示项.factura, i_提示项.detalle));
    }

    // 检查必填值 | Rechaza valores nulos y textos en blanco.
    private static boolean presentes_检查必填值(Object... campos_字段来源) {
        for (Object campo_字段 : campos_字段来源) {
            if (campo_字段 == null || campo_字段 instanceof String texto_文本 && texto_文本.isBlank()) {
                return false;
            }
        }
        return true;
    }

    // ┌─ D14c · 给出待核对事项 | Señalar los datos que conviene revisar ───────────┐
    // 收集核对提示 | Señala problemas de documentación, deducción o resultado.
    public static List<Incidencia_核对项> comprobar_收集核对提示(List<Linea_发票明细> facturas_发票列表,
            BigDecimal resultado_结果) {
        List<Incidencia_核对项> incidencias_异常列表 = new ArrayList<>();
        for (Linea_发票明细 factura_明细行 : facturas_发票列表) {
            // 缺原件会产生核对提示，仍保留该笔计算 | La falta del justificante genera un aviso sin quitar la factura del cálculo.
            if (factura_明细行.original() == null) {
                incidencias_异常列表.add(new Incidencia_核对项(factura_明细行.numero(),
                        "Sin original archivado. Comprueba el justificante."));
            }
            if (Factura_发票.TIPO_RECIBIDA_收到类型.equalsIgnoreCase(factura_明细行.tipo())
                    && factura_明细行.nifProveedor() == null) {
                incidencias_异常列表.add(new Incidencia_核对项(factura_明细行.numero(),
                        "Falta el ID fiscal del proveedor."));
            }
            if (factura_明细行.porcentaje().signum() > 0 && factura_明细行.porcentaje().compareTo(
                    BigDecimal.valueOf(100)) < 0) {
                incidencias_异常列表.add(new Incidencia_核对项(factura_明细行.numero(),
                        "Deducción parcial confirmada. Conserva su justificación."));
            }
        }
        if (resultado_结果.signum() < 0) {
            incidencias_异常列表.add(new Incidencia_核对项("Trimestre",
                    "Resultado negativo. Revisa el tratamiento antes de presentar."));
        }
        return List.copyOf(incidencias_异常列表);
    }
    // └─ D14c · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 计算规则 | Versión y explicación de las operaciones aplicadas al cálculo.
    public record Regla_计算规则(String version, String alcance, String cuota, String deduccion, String resultado,
            String redondeo) {}

    // 发票明细 | Copia de los datos e importes de una factura en el trimestre.
    public record Linea_发票明细(Long id, String numero, LocalDate fecha, String tipo,
            String contraparte, String nifProveedor,
            String descripcion, BigDecimal base, BigDecimal tasa, BigDecimal cuota, BigDecimal porcentaje,
            Boolean confirmada, BigDecimal devengado, BigDecimal deducible, Original_原件 original) {
        // 核对明细字段 | Comprueba los importes y, si hay original, sus metadatos.
        private boolean completa_核对明细字段() {
            return presentes_检查必填值(id, numero, fecha, tipo, contraparte, base, tasa, cuota, porcentaje, confirmada,
                    devengado, deducible)
                    && (original == null || presentes_检查必填值(original.id, original.archivo,
                            original.sha256, original.ubicacion));
        }

        // 生成明细行 | Copia importes y procedencia para conservar el cálculo original.
        public static Linea_发票明细 de_生成明细行(Factura_发票 factura_发票,
                OriginalRepo_原件.Metadatos_原件元数据 metadatos_元数据) {
            Original_原件 original_原件 = metadatos_元数据 == null ? null : new Original_原件(
                    metadatos_元数据.getId(), metadatos_元数据.getNombre(),
                    metadatos_元数据.getSha256(), factura_发票.getOrigen());
            BigDecimal devengado_销项税 = factura_发票.esExpedida_是否为销票()
                    ? factura_发票.getCuotaIva() : BigDecimal.ZERO.setScale(2);
            return new Linea_发票明细(factura_发票.getId(), factura_发票.getNumero(),
                    factura_发票.getFecha(), factura_发票.getTipo(),
                    factura_发票.getContraparte(), factura_发票.getNifProveedor(), factura_发票.getDescripcion(),
                    factura_发票.getBaseImponible(), factura_发票.getTipoIva(), factura_发票.getCuotaIva(),
                    factura_发票.getPorcentajeDeducible(), factura_发票.isDeduccionConfirmada(), devengado_销项税,
                    factura_发票.getCuotaDeducible(), original_原件);
        }
    }

    // 原件 | Datos del documento asociados a la importación.
    public record Original_原件(Long id, String archivo, String sha256, String ubicacion) {}

    // 核对项 | Aviso asociado a una factura o a todo el periodo.
    public record Incidencia_核对项(String factura, String detalle) {}

    // 历史快照 | Combina el borrador, su detalle y la vigencia de los datos.
    public record Guardada_历史快照(Declaracion_申报草稿 borrador, Preparacion_申报快照 datos,
            boolean desactualizada) {}
}
