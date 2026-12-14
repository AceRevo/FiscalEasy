/*
 * 发票控制器 | Gestiona las peticiones de la página de facturas.
 *     1. 按条件展示发票 | Filtra las facturas para la vista.
 *     2. 处理手工录入和抵扣确认 | Recoge los datos y la confirmación de la deducción.
 *     3. 提供原件和来源查询 | Permite consultar la procedencia y descargar el original.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.DocumentoImportado_导入原件;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.repository.OriginalRepo_原件;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Facturas_发票服务;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/facturas")
public class FacturasWeb_发票 {

    private static final String VISTA_FACTURAS_发票视图 = "facturas_发票";
    private static final String REDIRECT_FACTURAS_发票跳转 = "redirect:/facturas";
    private static final String ATTR_CONTRIBUYENTES_名单属性 = "contribuyentes";
    private static final String ATTR_MENSAJE_提示属性 = "mensaje";

    private final Facturas_发票服务 facturas_发票服务;
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    private final OriginalRepo_原件 documentos_原件仓库;

    public FacturasWeb_发票(Facturas_发票服务 facturas_发票服务,
            Contribuyentes_纳税人服务 contribuyentes_纳税人服务,
            OriginalRepo_原件 documentos_原件仓库) {
        this.facturas_发票服务 = facturas_发票服务;
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
        this.documentos_原件仓库 = documentos_原件仓库;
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
        model_页面模型.addAttribute(ATTR_CONTRIBUYENTES_名单属性,
                contribuyentes_纳税人服务.obtenerTodos_查询全部());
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
        model_页面模型.addAttribute(ATTR_CONTRIBUYENTES_名单属性,
                contribuyentes_纳税人服务.obtenerTodos_查询全部());
        return VISTA_FACTURAS_发票视图;
    }

    /*
     * 保存发票 | Recoge los datos del formulario y la confirmación de la deducción.
     *     1. 查找纳税人及编辑前的发票 | Localiza al titular y, al editar, la factura anterior.
     *     2. 分别处理抵扣比例和确认选项 | Trata por separado el porcentaje y su confirmación.
     *     3. 保存后用提示消息返回列表 | Vuelve al listado con el resultado del guardado.
     */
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
            RedirectAttributes flash_跳转消息) {
        try {
            Contribuyente_纳税人 contribuyente_纳税人 =
                    contribuyentes_纳税人服务.obtenerPorId_按编号查询(contribuyenteId_纳税人编号)
                    .orElseThrow(() -> new IllegalArgumentException("Contribuyente no encontrado."));

            Factura_发票 anterior_原记录 = id_编号 != null
                    ? facturas_发票服务.obtenerPorId_按编号查询(id_编号)
                            .orElseThrow(() -> new IllegalArgumentException("Factura no encontrada."))
                    : null;
            // 未重新填写比例时保留原值，是否确认仍由表单决定 | Conserva el porcentaje anterior si falta el dato y lee la confirmación del formulario.
            if (porcentajeDeducible_抵扣比例 == null && !deduccionConfirmada_已确认抵扣 && anterior_原记录 != null) {
                porcentajeDeducible_抵扣比例 = anterior_原记录.getPorcentajeDeducible();
            }
            Factura_发票 factura_发票 = new Factura_发票(contribuyente_纳税人, tipo_类型,
                    numero_票号, fecha_日期, contraparte_交易方,
                    baseImponible_计税基础, tipoIva_增值税率, porcentajeDeducible_抵扣比例, descripcion_说明);
            factura_发票.setId(id_编号);
            factura_发票.setDeduccionConfirmada(deduccionConfirmada_已确认抵扣);
            factura_发票.setNifProveedor(nifProveedor_供应商税号 == null && anterior_原记录 != null
                    ? anterior_原记录.getNifProveedor() : nifProveedor_供应商税号);

            facturas_发票服务.guardar_保存发票(factura_发票);
            flash_跳转消息.addFlashAttribute(ATTR_MENSAJE_提示属性, "Factura guardada correctamente.");
        } catch (IllegalArgumentException ex_异常) {
            flash_跳转消息.addFlashAttribute("error", ex_异常.getMessage());
        }
        return REDIRECT_FACTURAS_发票跳转;
    }

    // 查看来源 | Muestra dónde se encontró la factura importada.
    @GetMapping("/origen")
    public String origen_查看来源(@RequestParam("id") Long id_编号, Model model_页面模型) {
        Factura_发票 factura_发票 = facturaConOriginal_查找带原件的发票(id_编号);
        model_页面模型.addAttribute("factura", factura_发票);
        return "origen-factura_发票来源";
    }

    // 下载发票原件 | Localiza el documento a partir de una factura.
    @GetMapping("/original")
    public ResponseEntity<byte[]> original_下载发票原件(@RequestParam("id") Long id_编号) {
        return descargar_发送原件(facturaConOriginal_查找带原件的发票(id_编号).getDocumento());
    }

    // 按编号下载原件 | Recupera el documento enlazado desde un borrador.
    @GetMapping("/documento")
    public ResponseEntity<byte[]> documento_按编号下载原件(@RequestParam("id") Long id_编号) {
        return descargar_发送原件(documentos_原件仓库.findById(id_编号).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
    }

    // 查找带原件的发票 | Exige que la factura exista y tenga un documento asociado.
    private Factura_发票 facturaConOriginal_查找带原件的发票(Long id_编号) {
        return facturas_发票服务.obtenerPorId_按编号查询(id_编号).filter(f_发票 -> f_发票.getDocumento() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // 发送原件 | Envía los bytes con el nombre y el tipo de archivo adecuados.
    private ResponseEntity<byte[]> descargar_发送原件(DocumentoImportado_导入原件 archivo_文件) {
        MediaType tipo_类型 = "PDF".equals(archivo_文件.getFormato()) ? MediaType.APPLICATION_PDF
                : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        return ResponseEntity.ok().contentType(tipo_类型).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archivo_文件.getNombre(),
                                StandardCharsets.UTF_8).build().toString())
                .body(archivo_文件.getContenido());
    }

    // 删除发票 | Tramita la baja por POST y vuelve a la lista.
    @PostMapping("/eliminar")
    public String eliminarFactura_删除发票(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        facturas_发票服务.eliminar_删除发票(id_编号);
        flash_跳转消息.addFlashAttribute(ATTR_MENSAJE_提示属性, "Factura eliminada.");
        return REDIRECT_FACTURAS_发票跳转;
    }
}
