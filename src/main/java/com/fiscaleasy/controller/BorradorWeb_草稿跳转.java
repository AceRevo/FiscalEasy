package com.fiscaleasy.controller;

import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import com.fiscaleasy.service.iva.DeduccionPendiente_抵扣待确认;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.NoSuchElementException;

// 录票和导入共用同一条路径，按发票日期计算 | Tras guardar, usa el trimestre de la factura.
@Component
record BorradorWeb_草稿跳转(Declaraciones_申报服务 servicio) {
    String abrir_打开草稿(Long titular, LocalDate fecha, RedirectAttributes flash) {
        return calcular_计算草稿(titular, fecha.getYear(), Periodo_纳税期间.trimestreDe_计算所属季度(fecha), true, flash);
    }

    String calcular_计算草稿(Long titular, int ejercicio, int trimestre, boolean abrir, RedirectAttributes flash) {
        try {
            var borrador = servicio.calcularYGuardar_计算并保存(titular, ejercicio, trimestre);
            if (abrir) return "redirect:/declaraciones/preparacion?id=" + borrador.getId();
            flash.addFlashAttribute("mensaje", "Borrador interno de IVA calculado y guardado.");
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            if (abrir && ex instanceof DeduccionPendiente_抵扣待确认 pendiente && pendiente.getFacturas().size() == 1) {
                return "redirect:/facturas/editar?id=" + pendiente.getFacturas().get(0).id();
            }
            // 入账成功但抵扣待确认时保留发票，季度页列出待办 | La factura se conserva y el trimestre muestra lo pendiente.
            flash.addFlashAttribute("error", ex.getMessage());
        }
        flash.addAttribute("contribuyenteId", titular).addAttribute("ejercicio", ejercicio).addAttribute("trimestre", trimestre);
        return "redirect:/declaraciones";
    }
}
