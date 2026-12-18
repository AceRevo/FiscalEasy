/*
 * 申报控制器 | Coordina la consulta del IVA trimestral.
 *     1. 收集纳税人和季度 | Recoge el titular y el trimestre.
 *     2. 分别处理试算、保存和复核 | Separa la consulta, el cálculo y la revisión.
 *     3. 按请求下载账簿或准备包 | Devuelve los libros o el paquete solicitado.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.excel.Exportar_表格导出;
import com.fiscaleasy.service.iva.Aeat_税务导出;
import com.fiscaleasy.service.iva.DeduccionPendiente_抵扣待确认;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import com.fiscaleasy.service.iva.Preparacion_申报快照;
import com.fiscaleasy.service.iva.ResumenIva_税率汇总;
import com.fiscaleasy.service.iva.Vista303_申报预览;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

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
        var copia_快照 = buscarPreparacion_查询申报快照(id_编号);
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
                        d_草稿.getContribuyente().getId(), 2026, d_草稿.getTrimestre()));
            } catch (DeduccionPendiente_抵扣待确认 ex_异常) {
                model_页面模型.addAttribute("avisoLibros", ex_异常.getMessage());
            }
        }
        return "preparacion-iva_申报明细";
    }

    // 预览与下载都要重查快照 | No se reutiliza una vista previa si han cambiado las facturas.
    @GetMapping("/preparacion/303.{formato:png|pdf}")
    public ResponseEntity<byte[]> vista303_预览申报(@RequestParam("id") Long id,
            @PathVariable("formato") String formato, @RequestParam(defaultValue = "es", name = "idioma") String idioma)
            throws java.io.IOException {
        try {
            var datos = Aeat_税务导出.datos303_申报栏位(buscarPreparacion_查询申报快照(id));
            boolean pdf = formato.equals("pdf");
            var respuesta = ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.IMAGE_PNG);
            if (pdf) respuesta.header(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"Modelo303-2026-" + datos.trimestre() + "T-borrador.pdf\"");
            return respuesta.body(Vista303_申报预览.generar_生成(datos, idioma.equals("zh"), pdf));
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    // 导出时重新核对快照。税号不放进 URL | Revalida el borrador y recibe los NIF por POST.
    @PostMapping("/aeat")
    public ResponseEntity<?> aeat_下载税务文件(@RequestParam("id") Long id_编号,
            @RequestParam("formato") String formato_格式, @RequestParam Map<String, String> campos_表单) {
        var copia_快照 = buscarPreparacion_查询申报快照(id_编号);
        var d_草稿 = copia_快照.borrador();
        try {
            if (!Aeat_税务导出.admite_支持申报(copia_快照)) {
                throw new IllegalStateException("Se requiere un borrador vigente de 2026 en régimen general.");
            }
            if (!"si".equals(campos_表单.get("conforme"))) throw new IllegalArgumentException("Confirma las condiciones.");
            String prefijo_前缀 = "2026" + Contribuyentes_纳税人服务.validarNif_校验税号(copia_快照.datos().nif());
            if ("303".equals(formato_格式)) {
                String nombre_文件名 = prefijo_前缀 + "_" + d_草稿.getTrimestre() + "T.303";
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .header("X-Content-Type-Options", "nosniff")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                                .filename(nombre_文件名, StandardCharsets.UTF_8).build().toString())
                        .body(Aeat_税务导出.modelo303_生成申报文件(copia_快照, campos_表单.get("nifED")));
            }
            if (!"xlsx".equals(formato_格式)) throw new IllegalArgumentException("Formato desconocido.");
            var lista_发票 = excel_表格导出.acumuladas_累计发票(d_草稿.getContribuyente().getId(), 2026, d_草稿.getTrimestre());
            String nombre_文件名 = prefijo_前缀 + "C" + copia_快照.datos().titular().replaceAll("[^\\p{L}0-9 ._-]", "_") + ".xlsx";
            return descargaExcel_下载表格(nombre_文件名).cacheControl(CacheControl.noStore())
                    .body(Aeat_税务导出.libros_生成账簿(lista_发票, campos_表单));
        } catch (IllegalArgumentException | IllegalStateException ex_异常) {
            return ResponseEntity.status(ex_异常 instanceof IllegalStateException ? 409 : 400)
                    .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8)).body(ex_异常.getMessage());
        }
    }

    // 导出准备包 | Descarga el libro generado a partir de la copia guardada.
    @GetMapping("/preparacion/xlsx")
    public ResponseEntity<byte[]> exportarPreparacion_导出准备包(@RequestParam("id") Long id_编号) {
        Preparacion_申报快照.Guardada_历史快照 guardada_已保存数据 = buscarPreparacion_查询申报快照(id_编号);
        String nombre_名称 = "preparacion_iva_" + guardada_已保存数据.borrador().getEjercicio() + "_T"
                + guardada_已保存数据.borrador().getTrimestre() + "_" + id_编号 + ".xlsx";
        return descargaExcel_下载表格(nombre_名称).cacheControl(CacheControl.noStore())
                .body(excel_表格导出.generar_生成准备包(guardada_已保存数据));
    }

    // 查询申报快照 | Distingue un borrador inexistente de un detalle ilegible.
    private Preparacion_申报快照.Guardada_历史快照 buscarPreparacion_查询申报快照(Long id_编号) {
        try {
            return declaraciones_申报服务.obtenerPreparacion_获取申报快照(id_编号);
        } catch (IllegalArgumentException ex_异常) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex_异常.getMessage(), ex_异常);
        } catch (IllegalStateException ex_异常) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex_异常.getMessage(), ex_异常);
        }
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
        try {
            declaraciones_申报服务.calcularYGuardar_计算并保存(contribuyenteId_纳税人编号,
                    ejercicio_年度, trimestre_季度);
            flash_跳转消息.addFlashAttribute("mensaje", "Borrador interno de IVA calculado y guardado.");
        } catch (IllegalArgumentException | IllegalStateException ex_异常) {
            flash_跳转消息.addFlashAttribute(ATTR_ERROR_错误属性, ex_异常.getMessage());
        }
        incluirPeriodo_填写期间(flash_跳转消息, contribuyenteId_纳税人编号, ejercicio_年度, trimestre_季度);
        return REDIRECT_DECLARACIONES_申报跳转;
    }

    // 标为已复核 | Marca el borrador como revisado solo si sigue vigente.
    @PostMapping("/revisar")
    public String marcarRevisada_标为已复核(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        try {
            declaraciones_申报服务.marcarRevisada_标为已复核(id_编号);
            flash_跳转消息.addFlashAttribute("mensaje", "Declaración marcada como REVISADA.");
        } catch (IllegalArgumentException | IllegalStateException ex_异常) {
            flash_跳转消息.addFlashAttribute(ATTR_ERROR_错误属性, ex_异常.getMessage());
            declaraciones_申报服务.obtenerPorId_按编号查询(id_编号).ifPresent(borrador_草稿 ->
                    incluirPeriodo_填写期间(flash_跳转消息, borrador_草稿.getContribuyente().getId(),
                            borrador_草稿.getEjercicio(), borrador_草稿.getTrimestre()));
        }
        return REDIRECT_DECLARACIONES_申报跳转;
    }

    // 删除申报记录 | Elimina el borrador elegido mediante POST.
    @PostMapping("/eliminar")
    public String eliminarDeclaracion_删除申报记录(@RequestParam("id") Long id_编号, RedirectAttributes flash_跳转消息) {
        declaraciones_申报服务.eliminar_删除记录(id_编号);
        flash_跳转消息.addFlashAttribute("mensaje", "Declaración eliminada.");
        return REDIRECT_DECLARACIONES_申报跳转;
    }

    /*
     * 下载累计账簿 | Devuelve el XLSX o explica qué impide generarlo.
     *     1. 先检查期间与收票抵扣状态 | Comprueba el periodo y las deducciones de las compras.
     *     2. 有误时返回说明，成功时发送工作簿 | Explica el fallo o entrega el libro para descargar.
     */
    @GetMapping("/exportar")
    public ResponseEntity<?> exportarExcel_下载累计账簿(@RequestParam("contribuyenteId") Long contribuyenteId_纳税人编号,
            @RequestParam("ejercicio") int ejercicio_年度,
            @RequestParam("trimestre") int trimestre_季度) {
        byte[] archivo_文件;
        try {
            archivo_文件 = excel_表格导出.exportarLibrosIva_导出增值税账簿(contribuyenteId_纳税人编号,
                    ejercicio_年度, trimestre_季度);
        } catch (IllegalArgumentException ex_异常) {
            return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body(ex_异常.getMessage());
        } catch (DeduccionPendiente_抵扣待确认 ex_异常) {
            return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.TEXT_PLAIN).body(
                    ex_异常.getMessage());
        }
        String nombreArchivo_文件名 = "libros_iva_" + ejercicio_年度 + "_T" + trimestre_季度 + ".xlsx";

        return descargaExcel_下载表格(nombreArchivo_文件名).body(archivo_文件);
    }

    // 两种 Excel 下载共用文件头 | Ambos libros comparten las cabeceras de descarga.
    private ResponseEntity.BodyBuilder descargaExcel_下载表格(String nombreArchivo_文件名) {
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nombreArchivo_文件名, StandardCharsets.UTF_8).build().toString());
    }

    // 页面渲染和跳转使用同一组筛选条件 | La vista y la redirección conservan los mismos filtros.
    private void incluirPeriodo_填写期间(Model model_页面模型, Long id_编号, int ejercicio_年度, int trimestre_季度) {
        model_页面模型.addAttribute("contribuyenteId", id_编号);
        model_页面模型.addAttribute("ejercicio", ejercicio_年度);
        model_页面模型.addAttribute("trimestre", trimestre_季度);
    }
}
