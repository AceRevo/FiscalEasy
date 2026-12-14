/*
 * 导入控制器 | Coordina la importación desde el navegador.
 *     1. 在会话中暂存待复核数据 | Conserva la revisión en la sesión.
 *     2. 只为通过校验的预览发放确认码 | Emite un código solo si la vista previa es válida.
 *     3. 每份预览只允许确认一次 | Permite confirmar cada vista una sola vez.
 */

package com.fiscaleasy.controller;

import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.importar.DatosPdf_复核数据;
import com.fiscaleasy.service.importar.Importacion_发票导入;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@Controller
@RequestMapping("/facturas/importar")
public class ImportarWeb_导入 {
    private static final String VISTA_视图名 = "importar-facturas_导入发票";
    private static final String PENDIENTE_待确认键 = ImportarWeb_导入.class.getName()
            + ".pendiente";
    private static final String REVISION_PDF_复核键 = ImportarWeb_导入.class.getName()
            + ".revisionPdf";
    private static final String VOLVER_返回路径 = "redirect:/facturas/importar";
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    private final Importacion_发票导入 importacion_导入服务;

    public ImportarWeb_导入(Contribuyentes_纳税人服务 contribuyentes_纳税人服务,
            Importacion_发票导入 importacion_导入服务) {
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
        this.importacion_导入服务 = importacion_导入服务;
    }

    // 显示导入页 | Carga los titulares disponibles para la importación.
    @GetMapping
    public String formulario_显示导入页(Model model_页面模型) {
        model_页面模型.addAttribute("contribuyentes", contribuyentes_纳税人服务.obtenerTodos_查询全部());
        return VISTA_视图名;
    }

    // 下载模板 | Prepara la hoja vacía con las columnas esperadas.
    @GetMapping("/plantilla")
    public ResponseEntity<byte[]> descargarPlantilla_下载模板() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plantilla-facturas.xlsx\"")
                .body(importacion_导入服务.descargarPlantilla_下载模板());
    }

    /*
     * 预览表格 | Comprueba la hoja antes de pedir confirmación.
     *     1. 清除上一次上传的确认信息 | Retira la autorización de la carga anterior.
     *     2. 读取模板，并按校验结果展示预览 | Lee la plantilla y presenta la revisión de sus filas.
     */
    @PostMapping(value = "/previsualizar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String previsualizar_预览表格(@RequestParam("contribuyenteId") Long contribuyenteId_纳税人编号,
            @RequestParam("archivo") MultipartFile archivo_文件,
            HttpSession sesion_会话, Model model_页面模型) {
        reiniciarImportacion_清除旧预览(sesion_会话);
        model_页面模型.addAttribute("contribuyenteId", contribuyenteId_纳税人编号);
        try {
            Importacion_发票导入.Vista_导入预览 vista_预览 =
                    importacion_导入服务.previsualizar_预览表格(contribuyenteId_纳税人编号, archivo_文件);
            model_页面模型.addAttribute("fuentesPdf", Map.of());
            return prepararConfirmacion_准备确认(vista_预览, null, sesion_会话, model_页面模型);
        } catch (IllegalArgumentException ex_异常) {
            model_页面模型.addAttribute("error", ex_异常.getMessage());
        } catch (IOException ex_异常) {
            model_页面模型.addAttribute("error", "No se pudo leer el archivo subido.");
        }
        return formulario_显示导入页(model_页面模型);
    }

    /*
     * 预览文档 | Abre una revisión del PDF en la sesión actual.
     *     1. 作废旧的复核与确认记录 | Descarta la revisión y el código anteriores.
     *     2. 识别字段并在本次会话保存草稿 | Extrae los campos y guarda el borrador en la sesión.
     */
    @PostMapping(value = "/previsualizar-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String previsualizarPdf_预览文档(@RequestParam("contribuyenteId") Long contribuyenteId_纳税人编号,
            @RequestParam("tipo") String tipo_类型,
            @RequestParam("archivo") MultipartFile archivo_文件, @RequestParam(name = "usarOcr",
                    defaultValue = "false") boolean usarOcr_强制识别,
            HttpSession sesion_会话, Model model_页面模型) {
        reiniciarImportacion_清除旧预览(sesion_会话);
        model_页面模型.addAttribute("contribuyenteId", contribuyenteId_纳税人编号);
        model_页面模型.addAttribute("tipoPdf", tipo_类型);
        model_页面模型.addAttribute("usarOcr", usarOcr_强制识别);
        try {
            Importacion_发票导入.BorradorPdf_文档草稿 pdf_文档 =
                    importacion_导入服务.leerPdf_读取文档(contribuyenteId_纳税人编号,
                    tipo_类型, archivo_文件, usarOcr_强制识别);
            RevisionPdf_文档复核 revision_复核信息 = new RevisionPdf_文档复核(UUID.randomUUID().toString(),
                    pdf_文档, pdf_文档.datos(), List.of());
            sesion_会话.setAttribute(REVISION_PDF_复核键, revision_复核信息);
            return mostrarEdicion_回填复核页面(revision_复核信息, model_页面模型);
        } catch (IllegalArgumentException ex_异常) {
            model_页面模型.addAttribute("error", ex_异常.getMessage());
        } catch (IOException ex_异常) {
            model_页面模型.addAttribute("error", "No se pudo leer el PDF subido.");
        }
        return formulario_显示导入页(model_页面模型);
    }

    // 继续复核 | Recupera la revisión pendiente sin volver a subir el fichero.
    @GetMapping("/editar-pdf")
    public String editarPdf_继续复核(HttpServletRequest peticion_请求, Model model_页面模型,
            RedirectAttributes flash_跳转消息) {
        RevisionPdf_文档复核 revision_复核信息 = obtenerRevision_读取会话复核(peticion_请求.getSession(false));
        if (revision_复核信息 == null) {
            flash_跳转消息.addFlashAttribute("error", "La revisión ya no está disponible. Vuelve a subir el PDF.");
            return VOLVER_返回路径;
        }
        return mostrarEdicion_回填复核页面(revision_复核信息, model_页面模型);
    }

    /*
     * 校验复核结果 | Valida los campos corregidos antes de confirmar el PDF.
     *     1. 比对页面与会话中的复核编号 | Comprueba que coincidan los códigos de revisión.
     *     2. 废弃上次确认码并重新校验字段 | Retira el código anterior y vuelve a comprobar los campos.
     *     3. 有错时回到复核，否则显示最终预览 | Devuelve los errores al formulario o muestra la vista final.
     */
    @PostMapping("/revisar-pdf")
    public String revisarPdf_校验复核结果(@RequestParam("revision") String revision_复核码,
            @ModelAttribute DatosPdf_复核数据 datos,
            HttpServletRequest peticion_请求, Model model_页面模型, RedirectAttributes flash_跳转消息) {
        HttpSession sesion_会话 = peticion_请求.getSession(false);
        RevisionPdf_文档复核 guardada_已保存数据 = obtenerRevision_读取会话复核(sesion_会话);
        if (guardada_已保存数据 == null || !guardada_已保存数据.id().equals(revision_复核码)) {
            flash_跳转消息.addFlashAttribute("error", "La revisión ya no está disponible. Vuelve a subir el PDF.");
            return VOLVER_返回路径;
        }
        sesion_会话.removeAttribute(PENDIENTE_待确认键);
        Importacion_发票导入.Vista_导入预览 vista_预览;
        try {
            vista_预览 = importacion_导入服务.revisarPdf_校验复核结果(guardada_已保存数据.pdf(), datos);
        } catch (IllegalArgumentException ex_异常) {
            flash_跳转消息.addFlashAttribute("error", ex_异常.getMessage());
            return VOLVER_返回路径;
        }
        RevisionPdf_文档复核 editada_修改结果 = new RevisionPdf_文档复核(revision_复核码,
                guardada_已保存数据.pdf(), datos, vista_预览.filas().get(0).errores());
        sesion_会话.setAttribute(REVISION_PDF_复核键, editada_修改结果);
        if (!vista_预览.importable_判断能否导入()) {
            return mostrarEdicion_回填复核页面(editada_修改结果, model_页面模型);
        }
        model_页面模型.addAttribute("origenPdf", true);
        model_页面模型.addAttribute("fuentesPdf", editada_修改结果.pdf().fuentesPara_生成来源说明(datos));
        return prepararConfirmacion_准备确认(vista_预览, revision_复核码, sesion_会话, model_页面模型);
    }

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

    // 准备确认 | Crea un código de un solo uso para un lote válido.
    private String prepararConfirmacion_准备确认(Importacion_发票导入.Vista_导入预览 vista_预览,
            String revisionPdf_复核编号,
            HttpSession sesion_会话, Model model_页面模型) {
        model_页面模型.addAttribute("filas", vista_预览.filas());
        model_页面模型.addAttribute("nombreContribuyente", vista_预览.nombreContribuyente());
        if (vista_预览.importable_判断能否导入()) {
            // 浏览器只接收确认码，待写入的数据留在服务器 | El navegador recibe el código y los datos del lote quedan en la sesión.
            String token_确认码 = UUID.randomUUID().toString();
            sesion_会话.setAttribute(PENDIENTE_待确认键, new Pendiente_待确认批次(token_确认码,
                    new AtomicReference<>(vista_预览), revisionPdf_复核编号));
            model_页面模型.addAttribute("token", token_确认码);
        }
        return VISTA_视图名;
    }

    /*
     * 确认导入 | Guarda el lote que el usuario ha revisado.
     *     1. 核对会话和一次性确认码 | Comprueba la sesión y el código de un solo uso.
     *     2. 原子地取走预览，避免重复提交 | Retira la vista en una sola operación para evitar envíos repetidos.
     *     3. 保存成功后清理对应的复核信息 | Tras guardar, retira la revisión correspondiente.
     */
    @PostMapping("/confirmar")
    public String confirmar_确认导入(@RequestParam("token") String token_确认码,
            HttpServletRequest peticion_请求, RedirectAttributes flash_跳转消息) {
        HttpSession sesion_会话 = peticion_请求.getSession(false);
        Object guardado_会话数据 = sesion_会话 == null ? null : sesion_会话.getAttribute(PENDIENTE_待确认键);
        Pendiente_待确认批次 pendiente_待确认项 = guardado_会话数据 instanceof Pendiente_待确认批次 actual_有效预览
                ? actual_有效预览 : null;
        // 同时点击两次时，只有第一次能取到预览 | Si coinciden dos envíos, solo uno obtiene la vista previa.
        Importacion_发票导入.Vista_导入预览 vista_预览 =
                pendiente_待确认项 != null && pendiente_待确认项.token().equals(token_确认码)
                ? pendiente_待确认项.vista().getAndSet(null) : null;
        if (vista_预览 == null) {
            flash_跳转消息.addFlashAttribute("error",
                    "La previsualización ya no está disponible. Vuelve a subir el archivo.");
            return VOLVER_返回路径;
        }
        try {
            int total_导入数 = importacion_导入服务.confirmar_确认导入(vista_预览);
            RevisionPdf_文档复核 revision_复核信息 = obtenerRevision_读取会话复核(sesion_会话);
            if (revision_复核信息 != null && revision_复核信息.id().equals(pendiente_待确认项.revisionPdf())) {
                sesion_会话.removeAttribute(REVISION_PDF_复核键);
            }
            flash_跳转消息.addFlashAttribute("mensaje", "Facturas importadas: " + total_导入数 + ".");
            return "redirect:/facturas";
        } catch (IllegalArgumentException ex_异常) {
            flash_跳转消息.addFlashAttribute("error",
                    ex_异常.getMessage() + " No se guardó el lote. Vuelve a previsualizarlo.");
            return VOLVER_返回路径;
        }
    }

    // 读取会话复核 | Busca la revisión en la sesión existente sin crear otra.
    private RevisionPdf_文档复核 obtenerRevision_读取会话复核(HttpSession sesion_会话) {
        return sesion_会话 != null && sesion_会话.getAttribute(
                REVISION_PDF_复核键) instanceof RevisionPdf_文档复核 revision_复核信息 ? revision_复核信息 : null;
    }

    // 清除旧预览 | Retira la confirmación y la revisión anteriores.
    private void reiniciarImportacion_清除旧预览(HttpSession sesion_会话) {
        sesion_会话.removeAttribute(PENDIENTE_待确认键);
        sesion_会话.removeAttribute(REVISION_PDF_复核键);
    }

    // 待确认批次 | Código y vista que se pueden consumir una sola vez.
    private record Pendiente_待确认批次(String token,
            AtomicReference<Importacion_发票导入.Vista_导入预览> vista, String revisionPdf) {}

    // 文档复核 | Vincula la propuesta del PDF con los cambios de esta sesión.
    private record RevisionPdf_文档复核(String id, Importacion_发票导入.BorradorPdf_文档草稿 pdf,
            DatosPdf_复核数据 datos,
            List<String> errores) {}
}
