/*
 * 申报控制器 | Coordina la consulta del IVA trimestral.
 *     1. 收集纳税人和季度 | Recoge el titular y el trimestre.
 *     2. 分别处理试算、保存和复核 | Separa la consulta, el cálculo y la revisión.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.excel.Exportar_表格导出;
import com.fiscaleasy.service.iva.Aeat_税务导出;
import com.fiscaleasy.service.iva.DeduccionPendiente_抵扣待确认;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import com.fiscaleasy.service.iva.ResumenIva_税率汇总;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/declaraciones")
public class DeclaracionesWeb_申报 {

    private static final String REDIRECT_DECLARACIONES_申报跳转 = "redirect:/declaraciones";
    private static final String ATTR_ERROR_错误属性 = "error";

    private final Declaraciones_申报服务 declaraciones_申报服务;
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    private final Exportar_表格导出 excel_表格导出;

    public DeclaracionesWeb_申报(Declaraciones_申报服务 declaraciones_申报服务,
            Contribuyentes_纳税人服务 contribuyentes_纳税人服务,
            Exportar_表格导出 excel_表格导出) {
        this.declaraciones_申报服务 = declaraciones_申报服务;
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
        this.excel_表格导出 = excel_表格导出;
    }

    // 显示申报快照 | Muestra el detalle histórico del borrador elegido.
    @GetMapping("/preparacion")
    public String preparacion_显示申报快照(@RequestParam("id") Long id_编号, Model model_页面模型) {
        var copia_快照 = declaraciones_申报服务.obtenerPreparacion_获取申报快照(id_编号);
        model_页面模型.addAttribute("preparacion", copia_快照);
        var d_草稿 = copia_快照.borrador();
        if (Aeat_税务导出.admite_支持申报(copia_快照)) {
            try {
                model_页面模型.addAttribute("modelo303", Aeat_税务导出.datos303_申报栏位(copia_快照));
            } catch (IllegalArgumentException ex) {
                model_页面模型.addAttribute("aviso303", ex.getMessage());
            }
            try {
                model_页面模型.addAttribute("acumuladas", excel_表格导出.acumuladas_累计发票(
                        d_草稿.getContribuyente().getId(), d_草稿.getEjercicio(), d_草稿.getTrimestre()));
            } catch (DeduccionPendiente_抵扣待确认 ex_异常) {
                model_页面模型.addAttribute("avisoLibros", ex_异常.getMessage());
            }
        }
        return "preparacion-iva_申报明细";
    }

    /*
     * 列出申报记录 | Prepara la selección de periodo, los avisos y el historial.
     *     1. 用当前日期补足未选的期间 | Completa el periodo con la fecha actual.
     *     2. 有纳税人时试算，没有时只校验期间 | Calcula el desglose si hay titular y, en caso contrario, valida el periodo.
     *     3. 即使试算失败也允许查看历史 | Mantiene el historial visible si falla el cálculo previo.
     */
    @GetMapping
    public String listarDeclaraciones_列出申报记录(@RequestParam(name = "contribuyenteId",
            required = false) Long contribuyenteId_纳税人编号,
            @RequestParam(name = "ejercicio", required = false) Integer ejercicio_年度,
            @RequestParam(name = "trimestre", required = false) Integer trimestre_季度,
            Model model_页面模型) {
        List<Contribuyente_纳税人> contribuyentes_纳税人列表 = contribuyentes_纳税人服务.obtenerTodos_查询全部();
        LocalDate hoy_今天 = Periodo_纳税期间.hoy_获取当地日期();
        int ano_年份 = ejercicio_年度 != null ? ejercicio_年度 : hoy_今天.getYear();
        int trim_季度 = trimestre_季度 != null ? trimestre_季度
                : Periodo_纳税期间.trimestreDe_计算所属季度(hoy_今天);
        Long titularSeleccionado_选中纳税人 = contribuyenteId_纳税人编号;
        if (titularSeleccionado_选中纳税人 == null && !contribuyentes_纳税人列表.isEmpty()) {
            titularSeleccionado_选中纳税人 = contribuyentes_纳税人列表.get(0).getId();
        }

        try {
            if (titularSeleccionado_选中纳税人 == null) {
                Periodo_纳税期间.trimestre_确定季度范围(ano_年份, trim_季度);
            } else {
                mostrarDesglose_展示税率明细(titularSeleccionado_选中纳税人, ano_年份, trim_季度, model_页面模型);
            }
        } catch (IllegalArgumentException | IllegalStateException ex_异常) {
            if (!model_页面模型.containsAttribute(ATTR_ERROR_错误属性)) {
                model_页面模型.addAttribute(ATTR_ERROR_错误属性, ex_异常.getMessage());
            }
            model_页面模型.addAttribute("revisarFacturas", ex_异常 instanceof IllegalStateException);
            // 把缺少确认的发票交给页面，方便用户逐张处理 | Pasa las facturas pendientes a la vista para que el usuario pueda revisarlas.
            if (ex_异常 instanceof DeduccionPendiente_抵扣待确认 pendiente_待确认异常) {
                model_页面模型.addAttribute("deduccionesPendientes", pendiente_待确认异常.getFacturas());
            }
        }

        model_页面模型.addAttribute("declaraciones",
                contribuyenteId_纳税人编号 != null
                        ? declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(contribuyenteId_纳税人编号)
                        : declaraciones_申报服务.obtenerTodas_查询全部());
        model_页面模型.addAttribute("contribuyentes", contribuyentes_纳税人列表);
        incluirPeriodo_填写期间(model_页面模型, titularSeleccionado_选中纳税人, ano_年份, trim_季度);
        return "declaraciones_季度申报";
    }

    // 展示税率明细 | Entrega a la vista las filas y sus totales.
    private void mostrarDesglose_展示税率明细(Long contribuyenteId_纳税人编号, int ejercicio_年度,
            int trimestre_季度, Model model_页面模型) {
        List<ResumenIva_税率汇总> desglose_税率明细 =
                declaraciones_申报服务.obtenerDesglosePorTipoIva_按税率汇总(contribuyenteId_纳税人编号,
                ejercicio_年度, trimestre_季度);
        var totales_合计 = ResumenIva_税率汇总.totalizar_计算合计(desglose_税率明细);
        model_页面模型.addAttribute("desglose", desglose_税率明细);
        model_页面模型.addAttribute("totalDevengado", totales_合计.devengado());
        model_页面模型.addAttribute("totalDeducible", totales_合计.deducible());
        model_页面模型.addAttribute("totalResultado", totales_合计.resultado_计算税额差());
    }

    // 生成申报草稿 | Calcula el periodo y conserva los filtros tras la redirección.
    @PostMapping("/calcular")
    public String calcularDeclaracion_生成申报草稿(@RequestParam("contribuyenteId") Long contribuyenteId_纳税人编号,
            @RequestParam("ejercicio") int ejercicio_年度,
            @RequestParam("trimestre") int trimestre_季度,
            RedirectAttributes flash_跳转消息) {
        ErroresWeb_网页异常.ejecutar_处理提交(flash_跳转消息, "Borrador interno de IVA calculado y guardado.",
                () -> declaraciones_申报服务.calcularYGuardar_计算并保存(contribuyenteId_纳税人编号, ejercicio_年度, trimestre_季度));
        incluirPeriodo_填写期间(flash_跳转消息, contribuyenteId_纳税人编号, ejercicio_年度, trimestre_季度);
        return REDIRECT_DECLARACIONES_申报跳转;
    }

    // 标为已复核 | Marca el borrador como revisado solo si sigue vigente.
    @PostMapping("/revisar")
    public String marcarRevisada_标为已复核(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        boolean revisada_已复核 = ErroresWeb_网页异常.ejecutar_处理提交(flash_跳转消息,
                "Declaración marcada como REVISADA.", () -> declaraciones_申报服务.marcarRevisada_标为已复核(id_编号));
        if (!revisada_已复核) {
            declaraciones_申报服务.obtenerPorId_按编号查询(id_编号).ifPresent(borrador_草稿 ->
                    incluirPeriodo_填写期间(flash_跳转消息, borrador_草稿.getContribuyente().getId(),
                            borrador_草稿.getEjercicio(), borrador_草稿.getTrimestre()));
        }
        return REDIRECT_DECLARACIONES_申报跳转;
    }

    // 删除申报记录 | Elimina el borrador elegido mediante POST.
    @PostMapping("/eliminar")
    public String eliminarDeclaracion_删除申报记录(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        ErroresWeb_网页异常.ejecutar_处理提交(flash_跳转消息, "Declaración eliminada.",
                () -> declaraciones_申报服务.eliminar_删除记录(id_编号));
        return REDIRECT_DECLARACIONES_申报跳转;
    }

    // 页面渲染和跳转使用同一组筛选条件 | La vista y la redirección conservan los mismos filtros.
    private void incluirPeriodo_填写期间(Model model_页面模型, Long id_编号, int ejercicio_年度, int trimestre_季度) {
        model_页面模型.addAttribute("contribuyenteId", id_编号);
        model_页面模型.addAttribute("ejercicio", ejercicio_年度);
        model_页面模型.addAttribute("trimestre", trimestre_季度);
    }
}
