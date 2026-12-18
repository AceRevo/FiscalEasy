/*
 * 纳税期间 | Delimita el periodo de consulta.
 *     1. 校验年度与季度 | Valida el ejercicio y el trimestre.
 *     2. 计算含首尾两天的日期范围 | Calcula el intervalo con ambos extremos incluidos.
 */

package com.fiscaleasy.service.iva;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;

public record Periodo_纳税期间(LocalDate inicio, LocalDate fin) {
    public static final int PRIMER_EJERCICIO_最早年度 = 1000;
    public static final int ULTIMO_EJERCICIO_最晚年度 = 9999;

    // 获取当地日期 | Usa la fecha de Madrid aunque cambie la zona horaria del equipo.
    public static LocalDate hoy_获取当地日期() {
        return LocalDate.now(ZoneId.of("Europe/Madrid"));
    }

    // 计算所属季度 | Obtiene el trimestre que contiene la fecha.
    public static int trimestreDe_计算所属季度(LocalDate fecha_日期) {
        return fecha_日期.get(IsoFields.QUARTER_OF_YEAR);
    }

    // ┌─ D11 · 确定季度起止日 | Delimitar el trimestre ────────────────────────────┐
    // 确定年度范围 | Valida el año y devuelve sus fechas extremas.
    public static Periodo_纳税期间 ejercicio_确定年度范围(int ejercicio_年度) {
        if (ejercicio_年度 < PRIMER_EJERCICIO_最早年度 || ejercicio_年度 > ULTIMO_EJERCICIO_最晚年度) {
            throw new IllegalArgumentException("El ejercicio debe estar entre 1000 y 9999.");
        }
        return new Periodo_纳税期间(LocalDate.of(ejercicio_年度, 1, 1), LocalDate.of(ejercicio_年度, 12, 31));
    }

    /*
     * 确定季度范围 | Calcula el inicio del trimestre y el último día incluido.
     *     1. 校验年度和一至四季度 | Valida el ejercicio y el número de trimestre.
     *     2. 从一月起每季度跳过三个月 | Avanza tres meses por cada trimestre anterior.
     *     3. 下季度首日减一天就是截止日 | Resta un día al inicio del trimestre siguiente.
     */
    public static Periodo_纳税期间 trimestre_确定季度范围(int ejercicio_年度, int trimestre_季度) {
        Periodo_纳税期间 anual_全年 = ejercicio_确定年度范围(ejercicio_年度);
        if (trimestre_季度 < 1 || trimestre_季度 > 4) {
            throw new IllegalArgumentException("El trimestre debe estar entre 1 y 4.");
        }
        LocalDate inicio_开始日 = anual_全年.inicio().plusMonths((trimestre_季度 - 1) * 3L);
        return new Periodo_纳税期间(inicio_开始日, inicio_开始日.plusMonths(3).minusDays(1));
    }
    // └─ D11 · 结束 Fin ───────────────────────────────────────────────────────────┘
}
