/*
 * 发票导入服务 | Prepara y confirma lotes de facturas.
 *     1. 把表格或复核后的 PDF 转为预览行 | Convierte la hoja o el PDF revisado en filas.
 *     2. 检查文件内及账簿中的重复项 | Comprueba duplicados en el lote y en los registros.
 *     3. 确认后一起保存发票和原件 | Guarda las facturas y el original en la misma transacción.
 */

package com.fiscaleasy.service.importar;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.DocumentoImportado_导入原件;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.repository.OriginalRepo_原件;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Facturas_发票服务;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class Importacion_发票导入 {
    // 模板 | Comparte el formato de la descarga y la lectura.
    private final Plantilla_发票模板 plantilla_模板 = new Plantilla_发票模板();

    private final LectorPdf_文档读取 lectorPdf_文档读取器;
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    private final Facturas_发票服务 facturas_发票服务;
    private final OriginalRepo_原件 documentos_原件仓库;

    public Importacion_发票导入(Contribuyentes_纳税人服务 contribuyentes_纳税人服务,
            Facturas_发票服务 facturas_发票服务,
            LectorPdf_文档读取 lectorPdf_文档读取器,
            OriginalRepo_原件 documentos_原件仓库) {
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
        this.facturas_发票服务 = facturas_发票服务;
        this.lectorPdf_文档读取器 = lectorPdf_文档读取器;
        this.documentos_原件仓库 = documentos_原件仓库;
    }

    // 下载模板 | Prepara la hoja vacía con las columnas esperadas.
    public byte[] descargarPlantilla_下载模板() {
        return plantilla_模板.crear_创建模板();
    }

    // 预览表格 | Comprueba la hoja antes de pedir confirmación.
    public Vista_导入预览 previsualizar_预览表格(Long contribuyenteId_纳税人编号,
            MultipartFile archivo_文件) throws IOException {
        Contribuyente_纳税人 titular_纳税人 = contribuyentes_纳税人服务.exigir_查找纳税人(contribuyenteId_纳税人编号);
        Original_原件 original_原件 = Original_原件.leer_读取上传文件(archivo_文件, "XLSX");
        return revisar_检查导入行(titular_纳税人, plantilla_模板.leer_读取模板(original_原件.bytes()), original_原件);
    }

    // 读取文档 | Valida el tipo y conserva el original junto con las sugerencias.
    public BorradorPdf_文档草稿 leerPdf_读取文档(Long contribuyenteId_纳税人编号,
            String tipo_类型, MultipartFile archivo_文件, boolean usarOcr_强制识别) throws IOException {
        Contribuyente_纳税人 titular_纳税人 = contribuyentes_纳税人服务.exigir_查找纳税人(contribuyenteId_纳税人编号);
        if (!Factura_发票.TIPO_EXPEDIDA_开具类型.equals(tipo_类型)
                && !Factura_发票.TIPO_RECIBIDA_收到类型.equals(tipo_类型)) {
            throw new IllegalArgumentException("Selecciona si la factura PDF es expedida o recibida.");
        }
        Original_原件 original_原件 = Original_原件.leer_读取上传文件(archivo_文件, "PDF");
        LectorPdf_文档读取.Lectura_识别结果 lectura_读取结果 =
                lectorPdf_文档读取器.leer_读取整张发票(original_原件.bytes(), tipo_类型, usarOcr_强制识别);
        return new BorradorPdf_文档草稿(titular_纳税人.getId(), titular_纳税人.getNombre(),
                tipo_类型, lectura_读取结果.datos(), lectura_读取结果.avisos(),
                lectura_读取结果.fuentes(), lectura_读取结果.totalPaginas(), original_原件);
    }

    // 校验复核结果 | Valida los campos corregidos antes de confirmar el PDF.
    public Vista_导入预览 revisarPdf_校验复核结果(BorradorPdf_文档草稿 borrador_草稿,
            DatosPdf_复核数据 datos_复核数据) {
        Contribuyente_纳税人 titular_纳税人 = contribuyentes_纳税人服务.exigir_查找纳税人(borrador_草稿.contribuyenteId());
        String campos_字段来源 = borrador_草稿.fuentesPara_生成来源说明(datos_复核数据)
                .entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entrada_来源条目 -> entrada_来源条目.getKey() + " · " + entrada_来源条目.getValue())
                .collect(Collectors.joining("\n"));
        return revisar_检查导入行(titular_纳税人, List.of(datos_复核数据.convertir_转换复核数据(borrador_草稿.tipo(),
                campos_字段来源)), borrador_草稿.original());
    }

    /*
     * 检查导入行 | Agrupa las posibles repeticiones y revisa cada fila.
     *     1. 先把同类型同票号的行归组 | Agrupa las filas con el mismo tipo y número.
     *     2. 再检查各行的开票方及库中记录 | Contrasta los emisores y los registros guardados.
     */
    private Vista_导入预览 revisar_检查导入行(Contribuyente_纳税人 titular_纳税人,
            List<Fila_预览行> filas_行列表, Original_原件 original_原件) {
        Map<Clave_查重键, List<Fila_预览行>> repeticiones_重复索引 = new HashMap<>();
        for (Fila_预览行 fila_行 : filas_行列表) {
            Clave_查重键 clave_查重键 = fila_行.clave_生成查重键();
            if (clave_查重键 != null) {
                repeticiones_重复索引.computeIfAbsent(clave_查重键, ignorada_未使用键 -> new ArrayList<>()).add(fila_行);
            }
        }
        List<Fila_预览行> revisadas_已核对项 = filas_行列表.stream()
                .map(fila_行 -> validar_校验预览行(fila_行, titular_纳税人.getId(), repeticiones_重复索引))
                .toList();
        return new Vista_导入预览(titular_纳税人.getId(), titular_纳税人.getNombre(), revisadas_已核对项, original_原件);
    }

    // 文档草稿 | Reúne las sugerencias, los avisos y las fuentes antes de la revisión.
    public record BorradorPdf_文档草稿(Long contribuyenteId, String nombreContribuyente, String tipo,
            DatosPdf_复核数据 datos, List<String> avisos, Map<String, String> fuentes,
            int totalPaginas, Original_原件 original) {
        // 生成来源说明 | Compara cada dato revisado con la propuesta inicial.
        public Map<String, String> fuentesPara_生成来源说明(DatosPdf_复核数据 revision_复核信息) {
            Map<String, String> revisadas_已核对项 = new HashMap<>();
            registrarOrigen_标注字段来源(revisadas_已核对项, "numero", revision_复核信息.numero(), datos.numero());
            registrarOrigen_标注字段来源(revisadas_已核对项, "fecha", revision_复核信息.fecha(), datos.fecha());
            registrarOrigen_标注字段来源(revisadas_已核对项, "contraparte",
                    revision_复核信息.contraparte(), datos.contraparte());
            registrarOrigen_标注字段来源(revisadas_已核对项, "baseImponible",
                    revision_复核信息.baseImponible(), datos.baseImponible());
            registrarOrigen_标注字段来源(revisadas_已核对项, "tipoIva", revision_复核信息.tipoIva(), datos.tipoIva());
            registrarOrigen_标注字段来源(revisadas_已核对项, "descripcion",
                    revision_复核信息.descripcion(), datos.descripcion());
            registrarOrigen_标注字段来源(revisadas_已核对项, "nifProveedor",
                    revision_复核信息.nifProveedor(), datos.nifProveedor());
            return revisadas_已核对项;
        }

        // 标注字段来源 | Distingue el valor extraído de una corrección manual.
        private void registrarOrigen_标注字段来源(Map<String, String> revisadas_已核对项,
                String campo_字段, String valor_值, String sugerido_建议值) {
            if (valor_值 != null && !valor_值.isBlank()) {
                // 按字段对比修改前后的值，未改动的保留原页码 | Conserva la página de origen de cada valor que no se ha modificado.
                String manual_手动来源 = "Introducido manualmente";
                revisadas_已核对项.put(campo_字段, valor_值.strip().equals(sugerido_建议值)
                        ? fuentes.getOrDefault(campo_字段, manual_手动来源) : manual_手动来源);
            }
        }
    }

    // ┌─ D08 · 整批保存并关联原件 | Guardar el lote con su original ───────────────┐
    /*
     * 确认导入 | Guarda el lote que el usuario ha revisado.
     *     1. 拦截空批次和有错误的行 | Rechaza los lotes vacíos o con errores.
     *     2. 把全部发票交给同一个事务保存 | Guarda todas las facturas dentro de una transacción.
     *     3. 原件只存一次，逐张关联来源 | Conserva un solo original y enlaza cada factura con su procedencia.
     */
    @Transactional
    public int confirmar_确认导入(Vista_导入预览 vista_预览) {
        if (!vista_预览.importable_判断能否导入()) {
            throw new IllegalArgumentException("Corrige las incidencias del archivo y vuelve a previsualizarlo.");
        }
        List<Factura_发票> lote_批次 = vista_预览.filas().stream().map(Fila_预览行::crearFactura_创建发票对象).toList();
        // 任一行保存失败都会回滚本次导入 | Si falla una sola fila se revierte la importación completa.
        facturas_发票服务.guardarLote_批量保存(vista_预览.contribuyenteId(), lote_批次);
        Original_原件 original_原件 = vista_预览.original();
        DocumentoImportado_导入原件 documento_文档 = documentos_原件仓库.save(
                new DocumentoImportado_导入原件(lote_批次.get(0).getContribuyente(),
                original_原件.nombre(), original_原件.formato(), huella_计算文件指纹(original_原件.bytes()),
                        original_原件.bytes()));
        // 发票已由 JPA 管理，提交事务时会写入这些关联 | JPA guarda los enlaces de las entidades gestionadas al confirmar la transacción.
        for (int indice_索引 = 0; indice_索引 < lote_批次.size(); indice_索引++) {
            lote_批次.get(indice_索引).vincularOriginal_关联原件(documento_文档,
                    vista_预览.filas().get(indice_索引).origen());
        }
        return lote_批次.size();
    }

    // 计算文件指纹 | Calcula el SHA-256 de los bytes originales.
    private String huella_计算文件指纹(byte[] bytes_字节数组) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes_字节数组));
        } catch (NoSuchAlgorithmException ex_异常) {
            throw new IllegalStateException("SHA-256 no está disponible.", ex_异常);
        }
    }
    // └─ D08 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 校验供应商税号 | Añade el error fiscal a la fila sin perder los demás avisos.
    static String validarNif_校验供应商税号(String tipo_类型, String identificador_标识, List<String> errores_错误列表) {
        try {
            return Contribuyentes_纳税人服务.validarProveedor_校验供应商(tipo_类型, identificador_标识);
        } catch (IllegalArgumentException ex_异常) {
            errores_错误列表.add(ex_异常.getMessage());
            return null;
        }
    }

    // ┌─ D06 · 核对缺项和重复项 | Detectar errores y duplicados ───────────────────┐
    /*
     * 校验预览行 | Comprueba los campos y busca coincidencias en el lote y la base de datos.
     *     1. 先保留读取单元格时产生的错误 | Conserva los errores detectados durante la lectura.
     *     2. 基础字段有效时才试算 | Calcula los importes si los datos básicos son válidos.
     *     3. 同时检查本批次和数据库中的重复项 | Busca duplicados tanto en el lote como en la base.
     */
    private Fila_预览行 validar_校验预览行(Fila_预览行 fila_行, Long contribuyenteId_纳税人编号,
            Map<Clave_查重键, List<Fila_预览行>> repeticiones_重复索引) {
        Factura_发票 factura_发票 = fila_行.crearFactura_创建发票对象();
        List<String> errores_错误列表 = new ArrayList<>(fila_行.errores());
        // 先排除缺项，避免把格式问题误报成计算错误 | Evita calcular con datos que ya tienen errores de formato.
        if (errores_错误列表.isEmpty()) {
            try {
                facturas_发票服务.prepararParaGuardar_校验并计算(factura_发票);
            } catch (IllegalArgumentException ex_异常) {
                errores_错误列表.add(ex_异常.getMessage());
            }
        }
        Clave_查重键 clave_查重键 = fila_行.clave_生成查重键();
        if (clave_查重键 != null) {
            if (repeticiones_重复索引.get(clave_查重键).stream().anyMatch(otra_另一项 -> otra_另一项 != fila_行
                    && Factura_发票.mismoEmisor_比较开票方(otra_另一项.nifProveedor(),
                            fila_行.nifProveedor()))) {
                errores_错误列表.add("Número repetido en el archivo para este tipo de factura.");
            }
            if (facturas_发票服务.estaDuplicada_判断是否重复(contribuyenteId_纳税人编号, factura_发票)) {
                errores_错误列表.add("Ya existe en FiscalEasy para este contribuyente y tipo de factura.");
            }
        }
        return new Fila_预览行(fila_行.numeroFila(), fila_行.tipo(), fila_行.numero(),
                fila_行.fecha(), fila_行.contraparte(),
                fila_行.baseImponible(), fila_行.tipoIva(), fila_行.descripcion(),
                        fila_行.nifProveedor(), fila_行.origen(), List.copyOf(errores_错误列表));
    }
    // └─ D06 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 导入预览 | Lote provisional que el usuario puede revisar.
    public record Vista_导入预览(Long contribuyenteId, String nombreContribuyente,
            List<Fila_预览行> filas, Original_原件 original) {
        // 判断能否导入 | Exige al menos una fila y ninguna incidencia pendiente.
        public boolean importable_判断能否导入() {
            return !filas.isEmpty() && filas.stream().allMatch(fila_行 -> fila_行.errores().isEmpty());
        }
    }

    // 预览行 | Datos y errores de una factura antes de registrarla.
    public record Fila_预览行(int numeroFila, String tipo, String numero, LocalDate fecha, String contraparte,
            BigDecimal baseImponible, BigDecimal tipoIva, String descripcion, String nifProveedor,
            String origen, List<String> errores) {
        // 生成查重键 | Combina tipo y número normalizado para agrupar coincidencias.
        private Clave_查重键 clave_生成查重键() {
            return tipo == null || numero == null ? null : new Clave_查重键(tipo, numero.toUpperCase(Locale.ROOT));
        }

        // 创建发票对象 | Construye la factura antes de asignarle el titular del lote.
        private Factura_发票 crearFactura_创建发票对象() {
            Factura_发票 factura_发票 = new Factura_发票(null, tipo, numero, fecha, contraparte,
                    baseImponible, tipoIva, descripcion);
            factura_发票.setNifProveedor(nifProveedor);
            return factura_发票;
        }
    }

    // 原件 | Datos del documento asociados a la importación.
    public record Original_原件(String nombre, String formato, byte[] bytes) {
        static final int MAX_BYTES_文件字节上限 = 1024 * 1024;

        // 读取上传文件 | Comprueba la extensión y el límite de tamaño antes de conservar los bytes.
        static Original_原件 leer_读取上传文件(MultipartFile archivo_文件, String formato_格式) throws IOException {
            String nombre_名称 = archivo_文件.getOriginalFilename();
            String extension_扩展名 = "." + formato_格式.toLowerCase(Locale.ROOT);
            if (nombre_名称 == null || !nombre_名称.toLowerCase(Locale.ROOT).endsWith(extension_扩展名)) {
                throw new IllegalArgumentException("Selecciona un archivo " + extension_扩展名 + ".");
            }
            if (archivo_文件.getSize() > MAX_BYTES_文件字节上限) {
                throw new IllegalArgumentException("El archivo supera el límite de 1 MB.");
            }
            return new Original_原件(nombre_名称, formato_格式, archivo_文件.getBytes());
        }

        // 去掉上传路径并限制文件名长度 | Elimina la ruta y limita la longitud del nombre.
        public Original_原件 {
            String sinRuta_文件名 = nombre.substring(Math.max(nombre.lastIndexOf('/'), nombre.lastIndexOf('\\')) + 1)
                    .replaceAll("[\\p{Cntrl}]", "_").strip();
            nombre = sinRuta_文件名.length() > 200 ? sinRuta_文件名.substring(
                    sinRuta_文件名.length() - 200) : sinRuta_文件名;
        }
    }

    // 查重键 | Agrupa facturas por tipo y número para comparar emisores.
    private record Clave_查重键(String tipo, String numero) {}
}
