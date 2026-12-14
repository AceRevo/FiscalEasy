/*
 * 抵扣待确认异常 | Señala las facturas que bloquean el cálculo.
 *     1. 保存待确认发票的编号和票号 | Conserva los identificadores y números pendientes.
 *     2. 让页面能定位待补资料 | Permite enlazar cada incidencia desde la vista.
 */

package com.fiscaleasy.service.iva;

import java.util.List;

public class DeduccionPendiente_抵扣待确认 extends IllegalStateException {
    private final List<FacturaPendiente_待确认发票> facturas_发票列表;

    // 组装提示并保留待确认的发票 | Prepara el aviso y conserva las facturas pendientes.
    public DeduccionPendiente_抵扣待确认(List<FacturaPendiente_待确认发票> facturas_发票列表) {
        super(facturas_发票列表.size() == 1
                ? "Confirma el porcentaje deducible de la factura " + facturas_发票列表.get(0).numero() + "."
                : "Confirma el porcentaje deducible de " + facturas_发票列表.size() + " facturas recibidas.");
        this.facturas_发票列表 = List.copyOf(facturas_发票列表);
    }

    // 向页面提供待确认的发票 | Devuelve las facturas que deben revisarse.
    public List<FacturaPendiente_待确认发票> getFacturas() { return facturas_发票列表; }

    // 待确认发票 | Identificador para el enlace y número para la pantalla.
    public record FacturaPendiente_待确认发票(Long id, String numero) {}
}
