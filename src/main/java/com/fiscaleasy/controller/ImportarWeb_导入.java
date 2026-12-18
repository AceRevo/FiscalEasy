/*
 * 导入控制器 | Coordina la importación desde el navegador.
 *     1. 显示上传、复核和确认页面 | Prepara las vistas de carga, revisión y confirmación.
 *     2. 会话服务管理复核数据与确认码 | El servicio de sesión gestiona la revisión y el código.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.importar.DatosPdf_复核数据;
import com.fiscaleasy.service.importar.SesionImportacion_导入会话;
import com.fiscaleasy.service.importar.SesionImportacion_导入会话.Previa_预览;
import com.fiscaleasy.service.importar.SesionImportacion_导入会话.RevisionPdf_文档复核;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

@Controller
@RequestMapping("/facturas/importar")
public class ImportarWeb_导入 {
    private static final String VISTA_视图名 = "importar-facturas_导入发票";
    private static final String VOLVER_返回路径 = "redirect:/facturas/importar";
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    private final SesionImportacion_导入会话 sesion_会话;

    private final BorradorWeb_草稿跳转 borrador;

    public ImportarWeb_导入(BorradorWeb_草稿跳转 borrador,
            Contribuyentes_纳税人服务 contribuyentes_纳税人服务,
            SesionImportacion_导入会话 sesion_会话) {
        this.borrador = borrador;
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
        this.sesion_会话 = sesion_会话;
    }

    // 显示导入页 | Carga los titulares disponibles para la importación.
    @GetMapping
    public String formulario_显示导入页(@RequestParam(name = "contribuyenteId", required = false) Long titular,
            Model model_页面模型) {
        model_页面模型.addAttribute("contribuyenteId", titular);
        model_页面模型.addAttribute("contribuyentes", contribuyentes_纳税人服务.obtenerTodos_查询全部());
        return VISTA_视图名;
    }

    // 自动模式也走原有的查重、单次确认码和事务 | Solo se confirma un lote válido y sin avisos.
    @PostMapping(value = "/procesar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String procesar_按文件导入(@RequestParam("contribuyenteId") Long id,
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(name = "tipo", defaultValue = "") String tipo,
            @RequestParam(name = "usarOcr", defaultValue = "false") boolean ocr,
            @RequestParam(name = "automatico", defaultValue = "false") boolean automatico,
            Model model, RedirectAttributes flash) {
        boolean pdf = String.valueOf(archivo.getOriginalFilename()).toLowerCase(Locale.ROOT).endsWith(".pdf");
        if (!automatico) return pdf ? previsualizarPdf_预览文档(id, tipo, archivo, ocr, model)
                : previsualizar_预览表格(id, archivo, model);

        if (pdf) model.addAttribute("tipoPdf", tipo);
        return previsualizar_处理上传(id, model, () -> {
            Previa_预览 previa;
            if (pdf) {
                var revision = sesion_会话.pdf_读取文档(id, tipo, archivo, ocr);
                if (!revision.pdf().avisos().isEmpty()) return mostrarEdicion_回填复核页面(revision, model);
                previa = sesion_会话.revisar_复核文档(revision.id(), revision.datos());
                if (previa.token() == null) return mostrarEdicion_回填复核页面(previa.revision(), model);
            } else {
                previa = sesion_会话.tabla_预览表格(id, archivo);
                model.addAttribute("fuentesPdf", Map.of());
                if (previa.token() == null) return mostrarPrevia_显示预览(previa, model);
            }
            // 跨季时让用户选择申报期间 | No elijas un trimestre arbitrario para un lote mixto.
            var filas = previa.vista().filas();
            var fecha = filas.get(0).fecha();
            var periodo = Periodo_纳税期间.trimestre_确定季度范围(fecha.getYear(), Periodo_纳税期间.trimestreDe_计算所属季度(fecha));
            if (filas.stream().anyMatch(f -> f.fecha().isBefore(periodo.inicio()) || f.fecha().isAfter(periodo.fin()))) {
                model.addAttribute("variosTrimestres", true);
                return mostrarPrevia_显示预览(previa, model);
            }
            confirmar_确认导入(previa.token(), flash);
            return borrador.abrir_打开草稿(id, fecha, flash);
        });
    }

    // 上传时保留表单选择 | Conserva las opciones de la carga si la lectura falla.
    @PostMapping(value = "/previsualizar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String previsualizar_预览表格(@RequestParam("contribuyenteId") Long id,
            @RequestParam("archivo") MultipartFile archivo, Model model) {
        return previsualizar_处理上传(id, model, () -> {
            model.addAttribute("fuentesPdf", Map.of());
            return mostrarPrevia_显示预览(sesion_会话.tabla_预览表格(id, archivo), model);
        });
    }

    // ┌─ D02 · 上传 PDF | Recibir el PDF para su revisión ─────────────────────────┐
    @PostMapping(value = "/previsualizar-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String previsualizarPdf_预览文档(@RequestParam("contribuyenteId") Long id,
            @RequestParam("tipo") String tipo, @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(name = "usarOcr", defaultValue = "false") boolean ocr, Model model) {
        model.addAttribute("tipoPdf", tipo);
        model.addAttribute("usarOcr", ocr);
        return previsualizar_处理上传(id, model,
                () -> mostrarEdicion_回填复核页面(sesion_会话.pdf_读取文档(id, tipo, archivo, ocr), model));
    }
    // └─ D02 · 结束 Fin ───────────────────────────────────────────────────────────┘

    @FunctionalInterface
    private interface Lectura_文件读取 {
        String leer_读取() throws IOException;
    }

    private String previsualizar_处理上传(Long id, Model model_页面模型, Lectura_文件读取 lectura) {
        model_页面模型.addAttribute("contribuyenteId", id);
        try {
            return lectura.leer_读取();
        } catch (IllegalArgumentException ex_异常) {
            model_页面模型.addAttribute("error", ex_异常.getMessage());
        } catch (IOException ex_异常) {
            model_页面模型.addAttribute("error", model_页面模型.containsAttribute("tipoPdf")
                    ? "No se pudo leer el PDF subido." : "No se pudo leer el archivo subido.");
        }
        return formulario_显示导入页(id, model_页面模型);
    }

    // 继续复核 | Recupera la revisión pendiente sin volver a subir el fichero.
    @GetMapping("/editar-pdf")
    public String editarPdf_继续复核(Model model) {
        return mostrarEdicion_回填复核页面(sesion_会话.revision_读取复核(null), model);
    }

    // ┌─ D07a · 复核修正后的字段 | Validar los datos corregidos ───────────────────┐
    // 校验失败保留修改和来源 | Si hay errores, vuelve a mostrar los datos revisados y sus fuentes.
    @PostMapping("/revisar-pdf")
    public String revisarPdf_校验复核结果(@RequestParam("revision") String id,
            @ModelAttribute DatosPdf_复核数据 datos, Model model,
            @RequestParam(name = "automatico", defaultValue = "false") boolean automatico, RedirectAttributes flash) {
        var previa = sesion_会话.revisar_复核文档(id, datos);
        if (previa.token() == null) return mostrarEdicion_回填复核页面(previa.revision(), model);
        if (automatico) {
            confirmar_确认导入(previa.token(), flash);
            return borrador.abrir_打开草稿(previa.vista().contribuyenteId(), previa.vista().filas().get(0).fecha(), flash);
        }
        model.addAttribute("origenPdf", true);
        model.addAttribute("fuentesPdf", previa.revision().pdf().fuentesPara_生成来源说明(datos));
        return mostrarPrevia_显示预览(previa, model);
    }
    // └─ D07a · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 回填复核页面 | Muestra los datos, las fuentes y los errores de cada campo.
    private String mostrarEdicion_回填复核页面(RevisionPdf_文档复核 revision_复核信息, Model model_页面模型) {
        model_页面模型.addAttribute("revision", revision_复核信息.id());
        model_页面模型.addAttribute("datosPdf", revision_复核信息.datos());
        model_页面模型.addAttribute("avisosPdf", revision_复核信息.pdf().avisos());
        model_页面模型.addAttribute("fuentesPdf", revision_复核信息.pdf().fuentesPara_生成来源说明(
                revision_复核信息.datos()));
        model_页面模型.addAttribute("totalPaginasPdf", revision_复核信息.pdf().totalPaginas());
        model_页面模型.addAttribute("erroresPdf", revision_复核信息.errores());
        model_页面模型.addAttribute("nombreContribuyente", revision_复核信息.pdf().nombreContribuyente());
        model_页面模型.addAttribute("tipoPdf", revision_复核信息.pdf().tipo());
        return VISTA_视图名;
    }

    // 浏览器只接收确认码 | El lote se queda en el servidor.
    private String mostrarPrevia_显示预览(Previa_预览 previa, Model model) {
        model.addAttribute("filas", previa.vista().filas());
        model.addAttribute("nombreContribuyente", previa.vista().nombreContribuyente());
        if (previa.token() != null) model.addAttribute("token", previa.token());
        return VISTA_视图名;
    }

    // ┌─ D07c · 第一次确认发票内容 | Confirmar la importación ─────────────────────┐
    @PostMapping("/confirmar")
    public String confirmar_确认导入(@RequestParam("token") String token, RedirectAttributes flash) {
        int total = sesion_会话.confirmar_确认导入(token);
        flash.addFlashAttribute("mensaje", "Facturas importadas: " + total + ".");
        return "redirect:/facturas";
    }
    // └─ D07c · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 复核或确认失败时回到导入页 | Vuelve al formulario si falla la revisión o la confirmación.
    @ExceptionHandler(IllegalArgumentException.class)
    public String volver_返回导入页(IllegalArgumentException ex, RedirectAttributes flash) {
        flash.addFlashAttribute("error", ex.getMessage());
        return VOLVER_返回路径;
    }
}
