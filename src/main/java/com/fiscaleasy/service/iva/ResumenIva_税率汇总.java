/*
 * 分税率汇总 | Agrupa los importes por tipo de IVA.
 *     1. 区分销项税和可抵扣进项税 | Distingue el IVA devengado del deducible.
 *     2. 按同一组明细计算差额 | Calcula la diferencia a partir del mismo desglose.
 */

package com.fiscaleasy.service.iva;

import java.math.BigDecimal;
import java.util.List;

public record ResumenIva_税率汇总(int tipoIva,
        BigDecimal baseExpedida, BigDecimal ivaDevengado,
        BigDecimal baseRecibida, BigDecimal ivaDeducible) {

    // ┌─ D13c · 销项税减可抵扣税额 | Restar el IVA deducible ──────────────────────┐
    // 计算合计 | Suma las cuotas de todas las filas del desglose.
    public static Totales_税额合计 totalizar_计算合计(List<ResumenIva_税率汇总> desglose_税率明细) {
        BigDecimal devengado_销项税 = BigDecimal.ZERO.setScale(2);
        BigDecimal deducible_可抵扣额 = BigDecimal.ZERO.setScale(2);
        for (ResumenIva_税率汇总 fila_行 : desglose_税率明细) {
            devengado_销项税 = devengado_销项税.add(fila_行.ivaDevengado);
            deducible_可抵扣额 = deducible_可抵扣额.add(fila_行.ivaDeducible);
        }
        return new Totales_税额合计(devengado_销项税, deducible_可抵扣额);
    }

    // 税额合计 | Importes acumulados de IVA devengado y deducible.
    public record Totales_税额合计(BigDecimal devengado, BigDecimal deducible) {
        // 计算税额差 | Resta el IVA deducible del devengado.
        public BigDecimal resultado_计算税额差() { return devengado.subtract(deducible); }
    }
    // └─ D13c · 结束 Fin ──────────────────────────────────────────────────────────┘
}
