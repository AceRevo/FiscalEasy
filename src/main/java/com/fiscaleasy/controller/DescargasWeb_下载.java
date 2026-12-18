package com.fiscaleasy.controller;

import com.fiscaleasy.model.DocumentoImportado_导入原件;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.Facturas_发票服务;
import com.fiscaleasy.service.excel.Exportar_表格导出;
import com.fiscaleasy.service.importar.Importacion_发票导入;
import com.fiscaleasy.service.iva.Aeat_税务导出;
import com.fiscaleasy.service.iva.Vista303_申报预览;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

// 文件响应 | Centraliza las descargas sin cambiar las rutas de los formularios.
@Controller
public class DescargasWeb_下载 {
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final Declaraciones_申报服务 declaraciones_申报服务;
    private final Exportar_表格导出 excel_表格导出;
    private final Facturas_发票服务 facturas_发票服务;
    private final Importacion_发票导入 importacion_导入服务;

    public DescargasWeb_下载(Declaraciones_申报服务 declaraciones, Exportar_表格导出 excel,
            Facturas_发票服务 facturas, Importacion_发票导入 importacion) {
        this.declaraciones_申报服务 = declaraciones;
        this.excel_表格导出 = excel;
        this.facturas_发票服务 = facturas;
        this.importacion_导入服务 = importacion;
    }

    // ┌─ D17d · 统一下载响应 | Preparar la respuesta de descarga ──────────────────┐
    // 未指定文件名时在网页内展示 | Sin nombre se muestra la imagen en la página.
    private static ResponseEntity<byte[]> archivo_发送文件(String nombre, MediaType tipo, byte[] contenido) {
        var respuesta = ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").contentType(tipo);
        if (nombre != null) {
            respuesta.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                    .filename(nombre, StandardCharsets.UTF_8).build().toString());
        }
        return respuesta.body(contenido);
    }
    // └─ D17d · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ D16b · 网页预览和 PDF 入口 | Servir la imagen o el PDF ───────────────────┐
    // 预览与下载都要重查快照 | No se reutiliza una vista previa si han cambiado las facturas.
    @GetMapping("/declaraciones/preparacion/303.{formato:png|pdf}")
    public ResponseEntity<byte[]> vista303_预览申报(@RequestParam("id") Long id,
            @PathVariable("formato") String formato, @RequestParam(defaultValue = "es", name = "idioma") String idioma)
            throws IOException {
        var datos = Aeat_税务导出.datos303_申报栏位(declaraciones_申报服务.obtenerPreparacion_获取申报快照(id));
        boolean pdf = formato.equals("pdf");
        String nombre = pdf ? "Modelo303-" + Aeat_税务导出.EJERCICIO_年度 + "-" + datos.trimestre() + "T-borrador.pdf" : null;
        return archivo_发送文件(nombre, pdf ? MediaType.APPLICATION_PDF : MediaType.IMAGE_PNG,
                Vista303_申报预览.generar_生成(datos, idioma.equals("zh"), pdf));
    }
    // └─ D16b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ D17c · 选择账簿或申报文件 | Elegir el libro o el fichero 303 ─────────────┐
    // 导出时重新核对快照。税号不放进 URL | Revalida el borrador y recibe los NIF por POST.
    @PostMapping("/declaraciones/aeat")
    public ResponseEntity<byte[]> aeat_下载税务文件(@RequestParam("id") Long id_编号,
            @RequestParam("formato") String formato_格式, @RequestParam Map<String, String> campos_表单) {
        var copia_快照 = declaraciones_申报服务.obtenerPreparacion_获取申报快照(id_编号);
        var d_草稿 = copia_快照.borrador();
        Aeat_税务导出.exigirVigente_检查适用条件(copia_快照);
        if (!"si".equals(campos_表单.get("conforme"))) throw new IllegalArgumentException("Confirma las condiciones.");
        String prefijo_前缀 = Aeat_税务导出.EJERCICIO_年度 + Contribuyentes_纳税人服务.validarNif_校验税号(copia_快照.datos().nif());
        if ("303".equals(formato_格式)) {
            String nombre_文件名 = prefijo_前缀 + "_" + d_草稿.getTrimestre() + "T.303";
            return archivo_发送文件(nombre_文件名, MediaType.APPLICATION_OCTET_STREAM,
                    Aeat_税务导出.modelo303_生成申报文件(copia_快照, campos_表单.get("nifED")));
        }
        if (!"xlsx".equals(formato_格式)) throw new IllegalArgumentException("Formato desconocido.");
        var lista_发票 = excel_表格导出.acumuladas_累计发票(d_草稿.getContribuyente().getId(), d_草稿.getEjercicio(), d_草稿.getTrimestre());
        String nombre_文件名 = prefijo_前缀 + "C" + copia_快照.datos().titular().replaceAll("[^\\p{L}0-9 ._-]", "_") + ".xlsx";
        return archivo_发送文件(nombre_文件名, XLSX, Aeat_税务导出.libros_生成账簿(lista_发票, campos_表单));
    }
    // └─ D17c · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 导出准备包 | Descarga el libro generado a partir de la copia guardada.
    @GetMapping("/declaraciones/preparacion/xlsx")
    public ResponseEntity<byte[]> exportarPreparacion_导出准备包(@RequestParam("id") Long id_编号) {
        var guardada_已保存数据 = declaraciones_申报服务.obtenerPreparacion_获取申报快照(id_编号);
        String nombre_名称 = "preparacion_iva_" + guardada_已保存数据.borrador().getEjercicio() + "_T"
                + guardada_已保存数据.borrador().getTrimestre() + "_" + id_编号 + ".xlsx";
        return archivo_发送文件(nombre_名称, XLSX, excel_表格导出.generar_生成准备包(guardada_已保存数据));
    }

    @GetMapping("/declaraciones/exportar")
    public ResponseEntity<byte[]> exportarExcel_下载累计账簿(@RequestParam("contribuyenteId") Long contribuyenteId_纳税人编号,
            @RequestParam("ejercicio") int ejercicio_年度,
            @RequestParam("trimestre") int trimestre_季度) {
        String nombreArchivo_文件名 = "libros_iva_" + ejercicio_年度 + "_T" + trimestre_季度 + ".xlsx";
        return archivo_发送文件(nombreArchivo_文件名, XLSX, excel_表格导出.exportarLibrosIva_导出增值税账簿(
                contribuyenteId_纳税人编号, ejercicio_年度, trimestre_季度));
    }

    @GetMapping("/facturas/original")
    public ResponseEntity<byte[]> original_下载发票原件(@RequestParam("id") Long id_编号) {
        return descargar_发送原件(facturas_发票服务.facturaConOriginal_查找带原件的发票(id_编号).getDocumento());
    }

    // 按编号下载原件 | Recupera el documento enlazado desde un borrador.
    @GetMapping("/facturas/documento")
    public ResponseEntity<byte[]> documento_按编号下载原件(@RequestParam("id") Long id_编号) {
        return descargar_发送原件(facturas_发票服务.documento_查询原件(id_编号));
    }

    private ResponseEntity<byte[]> descargar_发送原件(DocumentoImportado_导入原件 archivo_文件) {
        MediaType tipo_类型 = "PDF".equals(archivo_文件.getFormato()) ? MediaType.APPLICATION_PDF : XLSX;
        return archivo_发送文件(archivo_文件.getNombre(), tipo_类型, archivo_文件.getContenido());
    }

    @GetMapping("/facturas/importar/plantilla")
    public ResponseEntity<byte[]> descargarPlantilla_下载模板() {
        return archivo_发送文件("plantilla-facturas.xlsx", XLSX, importacion_导入服务.descargarPlantilla_下载模板());
    }
}
