/*
 * PDF读取器 | Extrae datos de una factura de varias páginas.
 *     1. 逐页选择文字提取或识别 | Elige texto u OCR en cada página.
 *     2. 按标签收集字段和来源 | Reúne valores y procedencia por etiqueta.
 *     3. 把冲突值留给用户核对 | Deja los valores en conflicto para la revisión.
 */

package com.fiscaleasy.service.importar;

import com.fiscaleasy.model.Factura_发票;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
final class LectorPdf_文档读取 {
    private static final int MAX_PAGINAS_页数上限 = 5;
    private static final int MAX_POSICIONES_字符位置上限 = 20000;
    private static final Pattern NUMERO_票号标签 = etiqueta_构造标签规则(
            "(?:n[uú]mero|n\\.?[º°o])\\s*(?:de\\s+)?factura|factura(?:\\s+(?:n[uú]mero|n\\.?[º°o]))?");
    private static final Pattern FECHA_日期标签 = etiqueta_构造标签规则(
            "fecha(?:\\s+(?:de\\s+)?(?:emisi[oó]n|factura))?");
    private static final Pattern PROVEEDOR_供应商标签 = etiqueta_构造标签规则("proveedor|emisor|contraparte");
    private static final Pattern NIF_PROVEEDOR_供应商税号标签 = etiqueta_构造标签规则(
            "(?:nif|cif|id fiscal)\\s+(?:(?:del?)\\s+)?(?:proveedor|emisor)");
    private static final Pattern CLIENTE_客户标签 = etiqueta_构造标签规则("cliente|destinatario|contraparte");
    private static final Pattern BASE_税基标签 = etiqueta_构造标签规则("base\\s+imponible");
    private static final Pattern IVA_税率标签 = Pattern.compile(
            "(?iu)^(?:tipo(?:\\s+de)?\\s+iva\\s*[:=]\\s*|iva\\s*[:=]\\s*(?=\\d+(?:[.,]\\d+)?\\s*%))"
                    + "(\\d+(?:[.,]\\d+)?\\s*%?)$");
    private static final Pattern DESCRIPCION_说明标签 = etiqueta_构造标签规则("descripci[oó]n|concepto");

    private final OcrPdf_扫描识别 ocr_识别引擎;

    LectorPdf_文档读取(OcrPdf_扫描识别 ocr_识别引擎) {
        this.ocr_识别引擎 = ocr_识别引擎;
    }

    /*
     * 读取整张发票 | Comprueba el documento y recorre sus páginas en orden.
     *     1. 核对文件头、大小、权限和页数 | Comprueba la cabecera, el tamaño, los permisos y las páginas.
     *     2. 逐页提取，记下无法识别的页码 | Lee página a página y anota dónde no obtuvo texto.
     *     3. 合并候选字段并记录来源 | Reúne los candidatos y su procedencia.
     */
    Lectura_识别结果 leer_读取整张发票(byte[] archivo_文件, String tipo_类型, boolean usarOcr_强制识别) {
        if (archivo_文件.length < 5
                || archivo_文件.length > Importacion_发票导入.Original_原件.MAX_BYTES_文件字节上限
                || !"%PDF-".equals(new String(archivo_文件, 0, 5, StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException("Selecciona un documento PDF válido de hasta 1 MB.");
        }
        try (PDDocument documento_文档 = Loader.loadPDF(archivo_文件)) {
            if (documento_文档.isEncrypted() || !documento_文档.getCurrentAccessPermission().canExtractContent()) {
                throw new IllegalArgumentException("El PDF está protegido. Usa una copia sin protección.");
            }
            // ┌─ D03a · 逐页读取同一张发票 | Recorrer las páginas de una factura ──────────┐
            int totalPaginas_总页数 = documento_文档.getNumberOfPages();
            if (totalPaginas_总页数 < 1 || totalPaginas_总页数 > MAX_PAGINAS_页数上限) {
                throw new IllegalArgumentException("Sube una sola factura en un PDF de hasta "
                        + MAX_PAGINAS_页数上限 + " páginas.");
            }
            List<PaginaLeida_已读页> paginas_页面列表 = new ArrayList<>();
            List<String> avisos_提示列表 = new ArrayList<>();
            for (int indice_索引 = 0; indice_索引 < totalPaginas_总页数; indice_索引++) {
                int numero_页码 = indice_索引 + 1;
                if (!documento_文档.getPage(indice_索引).hasContents()) {
                    continue;
                }
                PaginaLeida_已读页 pagina_页面 = leerPagina_读取单页(documento_文档, indice_索引, usarOcr_强制识别);
                if (pagina_页面.lineas().isEmpty()) {
                    avisos_提示列表.add("Página " + numero_页码 + ": el OCR no encontró texto. Comprueba el original.");
                } else {
                    paginas_页面列表.add(pagina_页面);
                }
            }
            if (paginas_页面列表.isEmpty()) {
                throw new IllegalArgumentException(
                        "El PDF no contiene texto extraíble. Usa un escaneo legible o registra la factura manualmente.");
            }
            return extraer_提取发票字段(paginas_页面列表, totalPaginas_总页数, tipo_类型, avisos_提示列表);
            // └─ D03a · 结束 Fin ──────────────────────────────────────────────────────────┘
        } catch (InvalidPasswordException ex_异常) {
            throw new IllegalArgumentException("El PDF está protegido. Usa una copia sin protección.", ex_异常);
        } catch (IOException ex_异常) {
            throw new IllegalArgumentException("No se pudo leer el PDF. Comprueba que el archivo se abre.", ex_异常);
        }
    }

    // ┌─ D03b · 提取文字或转交 OCR | Extraer texto o usar OCR ─────────────────────┐
    /*
     * 读取单页 | Intenta extraer texto y recurre al OCR cuando corresponde.
     *     1. 区分从零开始的索引和从一开始的页码 | Convierte el índice que empieza en cero en número de página.
     *     2. 优先提取文字，必要时调用识别程序 | Intenta extraer el texto y recurre al OCR si hace falta.
     */
    private PaginaLeida_已读页 leerPagina_读取单页(PDDocument documento_文档, int indice_索引,
            boolean usarOcr_强制识别) throws IOException {
        int numero_页码 = indice_索引 + 1;
        try {
            if (!usarOcr_强制识别) {
                TextoLimitado_限长提取器 extractor_提取器 = new TextoLimitado_限长提取器();
                extractor_提取器.setSortByPosition(true);
                // PDFBox 的提取器按页码从一开始计数 | El extractor de PDFBox numera las páginas desde uno.
                extractor_提取器.setStartPage(numero_页码);
                extractor_提取器.setEndPage(numero_页码);
                String texto_文本 = extractor_提取器.getText(documento_文档);
                if (!texto_文本.isBlank()) {
                    return new PaginaLeida_已读页(numero_页码, false, lineasDe_整理文本行(texto_文本));
                }
            }
            return new PaginaLeida_已读页(numero_页码, true,
                    lineasDe_整理文本行(ocr_识别引擎.reconocer_识别扫描页(documento_文档, indice_索引)));
        } catch (IllegalArgumentException ex_异常) {
            throw new IllegalArgumentException("Página " + numero_页码 + ": " + ex_异常.getMessage(), ex_异常);
        }
    }
    // └─ D03b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 整理文本行 | Normaliza espacios especiales y descarta las líneas vacías.
    private List<String> lineasDe_整理文本行(String texto_文本) {
        return texto_文本.replace('\u00a0', ' ').replace('\u202f', ' ').lines().map(String::strip)
                .filter(linea_行内容 -> !linea_行内容.isEmpty()).toList();
    }

    // 提取发票字段 | Busca las etiquetas correspondientes al tipo de factura.
    private Lectura_识别结果 extraer_提取发票字段(List<PaginaLeida_已读页> paginas_页面列表,
            int totalPaginas_总页数, String tipo_类型, List<String> avisos_提示列表) {
        if (paginas_页面列表.stream().anyMatch(PaginaLeida_已读页::ocr)) {
            avisos_提示列表.add(
                    "Datos propuestos por OCR. Comprueba todos los campos con tu factura antes de confirmar.");
        }
        Pattern contraparte_交易方标签 = Factura_发票.TIPO_RECIBIDA_收到类型.equals(tipo_类型)
                ? PROVEEDOR_供应商标签 : CLIENTE_客户标签;
        Map<String, String> fuentes_字段来源 = new LinkedHashMap<>();
        DatosPdf_复核数据 datos_复核数据 = new DatosPdf_复核数据(
                candidato_筛选候选值(paginas_页面列表, NUMERO_票号标签, "número", "numero",
                        true, avisos_提示列表, fuentes_字段来源),
                candidato_筛选候选值(paginas_页面列表, FECHA_日期标签, "fecha", "fecha",
                        true, avisos_提示列表, fuentes_字段来源),
                candidato_筛选候选值(paginas_页面列表, contraparte_交易方标签, "contraparte",
                        "contraparte", true, avisos_提示列表, fuentes_字段来源),
                candidato_筛选候选值(paginas_页面列表, BASE_税基标签, "base imponible",
                        "baseImponible", true, avisos_提示列表, fuentes_字段来源),
                candidato_筛选候选值(paginas_页面列表, IVA_税率标签, "tipo de IVA", "tipoIva",
                        true, avisos_提示列表, fuentes_字段来源),
                candidato_筛选候选值(paginas_页面列表, DESCRIPCION_说明标签, "descripción",
                        "descripcion", false, avisos_提示列表, fuentes_字段来源),
                Factura_发票.TIPO_RECIBIDA_收到类型.equals(tipo_类型)
                        ? candidato_筛选候选值(paginas_页面列表, NIF_PROVEEDOR_供应商税号标签,
                                "NIF del proveedor", "nifProveedor", false, avisos_提示列表, fuentes_字段来源) : "");
        return new Lectura_识别结果(datos_复核数据, List.copyOf(avisos_提示列表),
                Map.copyOf(fuentes_字段来源), totalPaginas_总页数);
    }

    /*
     * 筛选候选值 | Conserva un valor único y marca los conflictos para revisión.
     *     1. 查找各页中匹配标签的值 | Busca los valores de la etiqueta en todas las páginas.
     *     2. 相同结果只保留一份，同时记录来源 | Conserva una sola copia de cada valor y sus páginas.
     *     3. 不同结果不自动取舍，交给人工复核 | Si hay discrepancias, deja el campo para revisión.
     */
    private String candidato_筛选候选值(List<PaginaLeida_已读页> paginas_页面列表,
            Pattern patron_匹配规则, String campo_字段, String clave_字段键, boolean obligatorio_必填,
            List<String> avisos_提示列表, Map<String, String> fuentes_字段来源) {
        Set<String> valores_候选值 = new LinkedHashSet<>();
        Set<PaginaLeida_已读页> coincidencias_匹配页 = new LinkedHashSet<>();
        for (PaginaLeida_已读页 pagina_页面 : paginas_页面列表) {
            for (String linea_行内容 : pagina_页面.lineas()) {
                Matcher coincidencia_匹配项 = patron_匹配规则.matcher(linea_行内容);
                if (coincidencia_匹配项.find()) {
                    valores_候选值.add(coincidencia_匹配项.group(1).strip());
                    coincidencias_匹配页.add(pagina_页面);
                }
            }
        }

        // ┌─ D04 · 标注来源页和冲突 | Indicar las páginas y los conflictos ────────────┐
        // 多页出现同一个值也只算一个候选 | El mismo dato en varias páginas cuenta como un único candidato.
        if (valores_候选值.size() == 1) {
            String origen_来源 = coincidencias_匹配页.stream().map(
                    PaginaLeida_已读页::origen_标注页码和读取方式).collect(Collectors.joining(", "));
            fuentes_字段来源.put(clave_字段键, StringUtils.capitalize(origen_来源));
            return valores_候选值.iterator().next();
        }
        if (valores_候选值.size() > 1) {
            String numeros_页码列表 = coincidencias_匹配页.stream().map(pagina_页面 -> Integer.toString(
                    pagina_页面.numero()))
                    .collect(Collectors.joining(", "));
            String lugar_位置 = coincidencias_匹配页.size() > 1 ? "las páginas " : "la página ";
            avisos_提示列表.add(campo_字段 + ": se encontraron varios valores en " + lugar_位置
                    + numeros_页码列表 + ". Comprueba la factura.");
        } else if (obligatorio_必填) {
            avisos_提示列表.add(campo_字段 + ": rellena el dato que aparece en la factura.");
        }
        return "";
        // └─ D04 · 结束 Fin ───────────────────────────────────────────────────────────┘
    }

    // 构造标签规则 | Reconoce etiquetas al principio de línea seguidas de un valor.
    private static Pattern etiqueta_构造标签规则(String nombres_标签名称) {
        return Pattern.compile("(?iu)^(?:" + nombres_标签名称 + ")\\s*[:=]\\s*(\\S.*)$");
    }

    // 识别结果 | Resultado de combinar los campos de todas las páginas.
    record Lectura_识别结果(DatosPdf_复核数据 datos, List<String> avisos,
            Map<String, String> fuentes, int totalPaginas) {}

    // 已读页 | Conserva el número de página, el método y las líneas.
    private record PaginaLeida_已读页(int numero, boolean ocr, List<String> lineas) {
        // 标注页码和读取方式 | Indica la página y si el texto procede del OCR.
        String origen_标注页码和读取方式() {
            return "página " + numero + (ocr ? " (OCR)" : " (texto)");
        }
    }

    // 限长提取器 | Detiene la extracción si una página contiene demasiadas posiciones.
    private static class TextoLimitado_限长提取器 extends PDFTextStripper {
        private int posiciones_位置数;

        // 限制字符数量 | Cuenta las posiciones de texto antes de delegar en PDFBox.
        @Override
        protected void processTextPosition(TextPosition posicion_位置) {
            if (++posiciones_位置数 > MAX_POSICIONES_字符位置上限) {
                throw new IllegalArgumentException("La página contiene demasiado texto para esta importación.");
            }
            super.processTextPosition(posicion_位置);
        }
    }
}
