/*
 * 发票控制器 | Gestiona las peticiones de la página de facturas.
 *     1. 按条件展示发票 | Filtra las facturas para la vista.
 *     2. 处理手工录入和抵扣确认 | Recoge los datos y la confirmación de la deducción.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Facturas_发票服务;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/facturas")
public class FacturasWeb_发票 {

    private static final String VISTA_FACTURAS_发票视图 = "facturas_发票";
    private static final String REDIRECT_FACTURAS_发票跳转 = "redirect:/facturas";

    private final Facturas_发票服务 facturas_发票服务;
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;

    private final BorradorWeb_草稿跳转 borrador;

    public FacturasWeb_发票(BorradorWeb_草稿跳转 borrador,
            Facturas_发票服务 facturas_发票服务,
            Contribuyentes_纳税人服务 contribuyentes_纳税人服务) {
        this.borrador = borrador;
        this.facturas_发票服务 = facturas_发票服务;
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
    }

    /*
     * 筛选发票 | Aplica los filtros y conserva la selección en pantalla.
     *     1. 只填季度时采用当年 | Usa el año actual si solo se indica el trimestre.
     *     2. 查询失败时显示空表和具体原因 | Muestra una tabla vacía y el motivo si falla el filtro.
     */
    @GetMapping
    public String listarFacturas_筛选发票(@RequestParam(name = "contribuyenteId",
            required = false) Long contribuyenteId_纳税人编号,
            @RequestParam(name = "ejercicio", required = false) Integer ejercicio_年度,
            @RequestParam(name = "trimestre", required = false) Integer trimestre_季度,
            Model model_页面模型) {
        Integer ano_年份 = ejercicio_年度;
        if (ano_年份 == null && trimestre_季度 != null) {
            ano_年份 = Periodo_纳税期间.hoy_获取当地日期().getYear();
        }
        try {
            model_页面模型.addAttribute("facturas", facturas_发票服务.filtrar_按条件筛选(
                    contribuyenteId_纳税人编号, ano_年份, trimestre_季度));
        } catch (IllegalArgumentException ex_异常) {
            model_页面模型.addAttribute("facturas", List.of());
            model_页面模型.addAttribute("error", ex_异常.getMessage());
        }
        model_页面模型.addAttribute("contribuyentes", contribuyentes_纳税人服务.obtenerTodos_查询全部());
        model_页面模型.addAttribute("contribuyenteId", contribuyenteId_纳税人编号);
        model_页面模型.addAttribute("ejercicio", ano_年份);
        model_页面模型.addAttribute("trimestre", trimestre_季度);
        return VISTA_FACTURAS_发票视图;
    }

    // 回填发票 | Carga los datos de la factura que se va a editar.
    @GetMapping("/editar")
    public String editarFactura_回填发票(@RequestParam("id") Long id_编号, Model model_页面模型) {
        facturas_发票服务.obtenerPorId_按编号查询(id_编号).ifPresent(
                f_发票 -> model_页面模型.addAttribute("facturaEditar", f_发票));
        model_页面模型.addAttribute("facturas", facturas_发票服务.obtenerTodas_查询全部());
        model_页面模型.addAttribute("contribuyentes", contribuyentes_纳税人服务.obtenerTodos_查询全部());
        return VISTA_FACTURAS_发票视图;
    }

    // ┌─ A01b · 网页接收字段并转交服务 | Recoger y delegar el formulario ──────────┐
    // 由服务在事务内查找并锁定纳税人 | El servicio carga al titular con bloqueo dentro de la transacción.
    @PostMapping("/guardar")
    public String guardarFactura_保存发票(@RequestParam(name = "id", required = false) Long id_编号,
            @RequestParam("contribuyenteId") Long contribuyenteId_纳税人编号,
            @RequestParam("tipo") String tipo_类型,
            @RequestParam("numero") String numero_票号,
            @RequestParam("fecha") LocalDate fecha_日期,
            @RequestParam("contraparte") String contraparte_交易方,
            @RequestParam("baseImponible") BigDecimal baseImponible_计税基础,
            @RequestParam("tipoIva") BigDecimal tipoIva_增值税率,
            @RequestParam(name = "porcentajeDeducible", required = false) BigDecimal porcentajeDeducible_抵扣比例,
            @RequestParam(name = "deduccionConfirmada", defaultValue = "false") boolean deduccionConfirmada_已确认抵扣,
            @RequestParam(name = "descripcion", required = false) String descripcion_说明,
            @RequestParam(name = "nifProveedor", required = false) String nifProveedor_供应商税号,
            @RequestParam(name = "calcular", defaultValue = "false") boolean calcular,
            RedirectAttributes flash_跳转消息) {
        boolean guardada = ErroresWeb_网页异常.ejecutar_处理提交(flash_跳转消息, "Factura guardada correctamente.", () -> {
            Factura_发票 factura_发票 = new Factura_发票(null, tipo_类型,
                    numero_票号, fecha_日期, contraparte_交易方,
                    baseImponible_计税基础, tipoIva_增值税率, porcentajeDeducible_抵扣比例, descripcion_说明);
            factura_发票.setId(id_编号);
            factura_发票.setDeduccionConfirmada(deduccionConfirmada_已确认抵扣);
            factura_发票.setNifProveedor(nifProveedor_供应商税号);
            facturas_发票服务.guardar_保存发票(contribuyenteId_纳税人编号, factura_发票);
        });
        if (guardada && calcular) return borrador.abrir_打开草稿(contribuyenteId_纳税人编号, fecha_日期, flash_跳转消息);
        if (guardada) flash_跳转消息.addAttribute("contribuyenteId", contribuyenteId_纳税人编号);
        return REDIRECT_FACTURAS_发票跳转;
    }
    // └─ A01b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ D08b · 查看来源与指纹 | Consultar el origen y la huella ──────────────────┐
    // 查看来源 | Muestra dónde se encontró la factura importada.
    @GetMapping("/origen")
    public String origen_查看来源(@RequestParam("id") Long id_编号, Model model_页面模型) {
        Factura_发票 factura_发票 = facturas_发票服务.facturaConOriginal_查找带原件的发票(id_编号);
        model_页面模型.addAttribute("factura", factura_发票);
        return "origen-factura_发票来源";
    }
    // └─ D08b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 删除发票 | Tramita la baja por POST y vuelve a la lista.
    @PostMapping("/eliminar")
    public String eliminarFactura_删除发票(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        ErroresWeb_网页异常.ejecutar_处理提交(flash_跳转消息, "Factura eliminada.",
                () -> facturas_发票服务.eliminar_删除发票(id_编号));
        return REDIRECT_FACTURAS_发票跳转;
    }
}
