/*
 * 发票模板 | Crea y lee la plantilla de facturas.
 *     1. 核对压缩包大小与表头 | Comprueba el tamaño del paquete y las cabeceras.
 *     2. 逐行校验日期、文本和金额 | Valida fechas, textos e importes por fila.
 *     3. 保留原始行号供复核 | Conserva la fila de origen para la revisión.
 */

package com.fiscaleasy.service.importar;

import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.service.excel.Libro_工作簿;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbookType;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipInputStream;

import static com.fiscaleasy.model.Factura_发票.TIPO_EXPEDIDA_开具类型;
import static com.fiscaleasy.model.Factura_发票.TIPO_RECIBIDA_收到类型;

final class Plantilla_发票模板 {
    static final int MAX_FILAS_行数上限 = 200;
    private static final int MAX_DESCOMPRIMIDO_解压上限 =
            16 * Importacion_发票导入.Original_原件.MAX_BYTES_文件字节上限;
    private static final int MAX_ENTRADAS_ZIP_条目上限 = 128;
    private static final String HOJA_工作表名 = "Facturas";
    private static final List<String> CABECERAS_表头 = List.of(
            "tipo", "numero", "fecha", "contraparte", "base_imponible", "tipo_iva", "descripcion", "nif_proveedor");

    // 旧模板缺少最后一列供应商税号 | Las plantillas antiguas no llevan la última columna.
    private static final int COLUMNA_NIF_税号列 = CABECERAS_表头.size() - 1;

    // 创建模板 | Genera la hoja y conserva como texto los campos sensibles al formato.
    byte[] crear_创建模板() {
        try (var libro_工作簿 = new Libro_工作簿()) {
            Sheet hoja_工作表 = libro_工作簿.hoja_创建工作表(HOJA_工作表名, CABECERAS_表头.toArray(String[]::new));
            hoja_工作表.setDefaultColumnWidth(18);
            hoja_工作表.setColumnWidth(3, 26 * 256);
            hoja_工作表.setColumnWidth(6, 26 * 256);
            hoja_工作表.setColumnWidth(COLUMNA_NIF_税号列, 20 * 256);
            var texto_文本 = libro_工作簿.formato_创建单元格格式("@");
            hoja_工作表.setDefaultColumnStyle(1, texto_文本);
            hoja_工作表.setDefaultColumnStyle(2, texto_文本);
            hoja_工作表.setDefaultColumnStyle(COLUMNA_NIF_税号列, texto_文本);
            return libro_工作簿.contenido_导出字节();
        } catch (IOException ex_异常) {
            throw new IllegalStateException("No se pudo generar la plantilla XLSX.", ex_异常);
        }
    }

    // ┌─ D05 · 按模板读取 Excel | Leer las filas de la plantilla ──────────────────┐
    /*
     * 读取模板 | Convierte las filas no vacías en datos revisables.
     *     1. 先检查大小再解压工作簿 | Comprueba el tamaño antes de abrir el libro.
     *     2. 按表头判断是否包含供应商税号 | Detecta si la plantilla incluye el NIF del proveedor.
     *     3. 忽略空行并保留原始行号 | Omite las filas vacías y conserva su numeración.
     */
    List<Importacion_发票导入.Fila_预览行> leer_读取模板(byte[] archivo_文件) {
        if (archivo_文件.length == 0
                || archivo_文件.length > Importacion_发票导入.Original_原件.MAX_BYTES_文件字节上限) {
            throw new IllegalArgumentException("El archivo XLSX debe ocupar entre 1 byte y 1 MB.");
        }
        comprobarTamanoDelPaquete_检查压缩包(archivo_文件);
        try (XSSFWorkbook libro_工作簿 = abrir_打开工作簿(archivo_文件)) {
            Sheet hoja_工作表 = comprobarPlantilla_核对模板(libro_工作簿);
            boolean conNif_含税号列 = !vacia_判断是否为空(hoja_工作表.getRow(0).getCell(COLUMNA_NIF_税号列));
            List<Importacion_发票导入.Fila_预览行> filas_行列表 = new ArrayList<>();
            for (int i = 1; i <= hoja_工作表.getLastRowNum(); i++) {
                Row fila_行 = hoja_工作表.getRow(i);
                if (fila_行 != null && contieneDatos_检查行内容(fila_行, 0)) {
                    filas_行列表.add(leerFila_读取发票行(fila_行, conNif_含税号列));
                }
            }
            if (filas_行列表.isEmpty()) {
                throw new IllegalArgumentException("La plantilla no contiene facturas.");
            }
            return filas_行列表;
        } catch (IOException | POIXMLException ex_异常) {
            throw archivoInvalido_报告文件错误(ex_异常);
        }
    }
    // └─ D05 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 打开工作簿 | Traduce los errores de POI en un aviso para el usuario.
    private XSSFWorkbook abrir_打开工作簿(byte[] archivo_文件) {
        try {
            return new XSSFWorkbook(new ByteArrayInputStream(archivo_文件));
        } catch (IOException | POIXMLException | IllegalArgumentException ex_异常) {
            throw archivoInvalido_报告文件错误(ex_异常);
        }
    }

    // 检查压缩包 | Limita el número de entradas y los bytes descomprimidos.
    private void comprobarTamanoDelPaquete_检查压缩包(byte[] archivo_文件) {
        try (ZipInputStream zip_压缩包 = new ZipInputStream(new ByteArrayInputStream(archivo_文件))) {
            int entradas_条目数 = 0;
            int bytes_字节数组 = 0;
            byte[] bloque_缓冲区 = new byte[8192];
            while (zip_压缩包.getNextEntry() != null) {
                if (++entradas_条目数 > MAX_ENTRADAS_ZIP_条目上限) {
                    throw new IllegalArgumentException("El XLSX contiene demasiadas entradas.");
                }
                int leidos_读取量;
                while ((leidos_读取量 = zip_压缩包.read(bloque_缓冲区)) != -1) {
                    bytes_字节数组 += leidos_读取量;
                    if (bytes_字节数组 > MAX_DESCOMPRIMIDO_解压上限) {
                        throw new IllegalArgumentException("El XLSX supera el límite de tamaño descomprimido.");
                    }
                }
            }
            if (entradas_条目数 == 0) {
                throw archivoInvalido_报告文件错误(null);
            }
        } catch (IOException ex_异常) {
            throw archivoInvalido_报告文件错误(ex_异常);
        }
    }

    // 核对模板 | Verifica el nombre de la hoja, las columnas y el límite de filas.
    private Sheet comprobarPlantilla_核对模板(XSSFWorkbook libro_工作簿) {
        if (libro_工作簿.getWorkbookType() != XSSFWorkbookType.XLSX || libro_工作簿.getNumberOfSheets() != 1
                || !HOJA_工作表名.equals(libro_工作簿.getSheetName(0))) {
            throw new IllegalArgumentException("Usa la plantilla XLSX con una única hoja llamada Facturas.");
        }
        Sheet hoja_工作表 = libro_工作簿.getSheetAt(0);
        Row cabecera_表头 = hoja_工作表.getRow(0);
        for (int i = 0; i < CABECERAS_表头.size(); i++) {
            Cell celda_单元格 = cabecera_表头 == null ? null : cabecera_表头.getCell(i);
            if (i == COLUMNA_NIF_税号列 && vacia_判断是否为空(celda_单元格)) {
                continue;
            }
            if (celda_单元格 == null || celda_单元格.getCellType() != CellType.STRING
                    || !CABECERAS_表头.get(i).equals(celda_单元格.getStringCellValue())) {
                throw new IllegalArgumentException("Las cabeceras no coinciden con la plantilla de FiscalEasy.");
            }
        }
        if (contieneDatos_检查行内容(cabecera_表头, CABECERAS_表头.size())) {
            throw new IllegalArgumentException("La plantilla no admite columnas adicionales.");
        }
        if (hoja_工作表.getLastRowNum() > MAX_FILAS_行数上限) {
            throw new IllegalArgumentException("La plantilla admite hasta " + MAX_FILAS_行数上限 + " filas de datos.");
        }
        return hoja_工作表;
    }

    /*
     * 读取发票行 | Recoge los campos y mantiene los errores junto al número de fila.
     *     1. 逐列读取并把错误收集到本行 | Lee las columnas y reúne los errores de la fila.
     *     2. 把表格行号和内容交给预览 | Devuelve los datos con el número de fila visible en Excel.
     */
    private Importacion_发票导入.Fila_预览行 leerFila_读取发票行(Row fila_行,
            boolean conNif_含税号列) {
        List<String> errores_错误列表 = new ArrayList<>();
        String tipo_类型 = texto_校验文本(fila_行, 0, 20, true, errores_错误列表);
        if (tipo_类型 != null) {
            tipo_类型 = tipo_类型.toUpperCase(Locale.ROOT);
            if (!TIPO_EXPEDIDA_开具类型.equals(tipo_类型) && !TIPO_RECIBIDA_收到类型.equals(tipo_类型)) {
                errores_错误列表.add("tipo: indica EXPEDIDA o RECIBIDA.");
                tipo_类型 = null;
            }
        }
        String numero_票号 = texto_校验文本(fila_行, 1, 40, true, errores_错误列表);
        LocalDate fecha_日期 = fecha_读取日期(fila_行, errores_错误列表);
        String contraparte_交易方 = texto_校验文本(fila_行, 3, 120, true, errores_错误列表);
        BigDecimal base_计税基础 = decimal_读取小数(fila_行, 4, errores_错误列表);
        BigDecimal iva_税率 = decimal_读取小数(fila_行, 5, errores_错误列表);
        String descripcion_说明 = texto_校验文本(fila_行, 6, 255, false, errores_错误列表);
        if (base_计税基础 != null && base_计税基础.stripTrailingZeros().scale() > 2) {
            errores_错误列表.add("base_imponible: usa un importe con hasta dos decimales.");
        }
        if (contieneDatos_检查行内容(fila_行, conNif_含税号列 ? CABECERAS_表头.size() : COLUMNA_NIF_税号列)) {
            errores_错误列表.add("La fila contiene datos fuera de las columnas de la plantilla.");
        }
        String nif_税号 = conNif_含税号列 ? texto_校验文本(fila_行, COLUMNA_NIF_税号列,
                null, false, errores_错误列表) : null;
        String nifProveedor_供应商税号 = Importacion_发票导入.validarNif_校验供应商税号(tipo_类型,
                nif_税号, errores_错误列表);
        return new Importacion_发票导入.Fila_预览行(fila_行.getRowNum() + 1,
                tipo_类型, numero_票号, fecha_日期, contraparte_交易方,
                base_计税基础, iva_税率, descripcion_说明, nifProveedor_供应商税号,
                        "Facturas · fila " + (fila_行.getRowNum() + 1), List.copyOf(errores_错误列表));
    }

    // 校验文本 | Comprueba los campos obligatorios y su longitud.
    private String texto_校验文本(Row fila_行, int columna_列, Integer maximo_上限,
            boolean obligatorio_必填, List<String> errores_错误列表) {
        Cell celda_单元格 = dato_读取单元格值(fila_行, columna_列, obligatorio_必填, errores_错误列表);
        if (celda_单元格 == null) {
            return null;
        }
        if (celda_单元格.getCellType() != CellType.STRING) {
            errores_错误列表.add(CABECERAS_表头.get(columna_列) + ": usa texto.");
            return null;
        }
        String valor_值 = celda_单元格.getStringCellValue().strip();
        if (maximo_上限 != null && valor_值.length() > maximo_上限) {
            errores_错误列表.add(CABECERAS_表头.get(columna_列) + ": máximo " + maximo_上限 + " caracteres.");
            return null;
        }
        return valor_值;
    }

    // 读取日期 | Reconoce fechas de Excel o texto ISO y comprueba el ejercicio.
    private LocalDate fecha_读取日期(Row fila_行, List<String> errores_错误列表) {
        Cell celda_单元格 = dato_读取单元格值(fila_行, 2, true, errores_错误列表);
        if (celda_单元格 == null) {
            return null;
        }
        try {
            LocalDate fecha_日期 = celda_单元格.getCellType() == CellType.NUMERIC
                    && DateUtil.isCellDateFormatted(celda_单元格)
                    ? celda_单元格.getLocalDateTimeCellValue().toLocalDate()
                    : LocalDate.parse(celda_单元格.getCellType() == CellType.STRING
                            ? celda_单元格.getStringCellValue().strip() : "");
            Periodo_纳税期间.ejercicio_确定年度范围(fecha_日期.getYear());
            return fecha_日期;
        } catch (DateTimeParseException | IllegalArgumentException ex_异常) {
            errores_错误列表.add("fecha: usa una fecha válida de Excel o AAAA-MM-DD (ejercicio 1000 a 9999).");
            return null;
        }
    }

    // 读取小数 | Interpreta un importe o porcentaje y anota los formatos inválidos.
    private BigDecimal decimal_读取小数(Row fila_行, int columna_列, List<String> errores_错误列表) {
        Cell celda_单元格 = dato_读取单元格值(fila_行, columna_列, true, errores_错误列表);
        if (celda_单元格 == null) {
            return null;
        }
        if (celda_单元格.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(celda_单元格)) {
            return new BigDecimal(NumberToTextConverter.toText(celda_单元格.getNumericCellValue()));
        }
        if (celda_单元格.getCellType() == CellType.STRING) {
            String texto_文本 = celda_单元格.getStringCellValue().strip();
            if (texto_文本.length() <= 16 && texto_文本.matches("-?[0-9]+([.,][0-9]+)?")) {
                return new BigDecimal(texto_文本.replace(',', '.'));
            }
        }
        errores_错误列表.add(CABECERAS_表头.get(columna_列) + ": usa un número sin separador de miles.");
        return null;
    }

    // 读取单元格值 | Obtiene el contenido de una celda sin evaluar fórmulas.
    private Cell dato_读取单元格值(Row fila_行, int columna_列, boolean obligatorio_必填, List<String> errores_错误列表) {
        Cell celda_单元格 = fila_行.getCell(columna_列);
        if (vacia_判断是否为空(celda_单元格)) {
            if (obligatorio_必填) {
                errores_错误列表.add(CABECERAS_表头.get(columna_列) + ": obligatorio.");
            }
            return null;
        }

        // 只允许确定的输入值，不执行表格公式 | Acepta valores fijos y rechaza las fórmulas sin ejecutarlas.
        if (celda_单元格.getCellType() == CellType.FORMULA) {
            errores_错误列表.add(CABECERAS_表头.get(columna_列) + ": no se admiten fórmulas.");
            return null;
        }
        return celda_单元格;
    }

    // 检查行内容 | Detecta valores a partir de la columna indicada.
    private boolean contieneDatos_检查行内容(Row fila_行, int desdeColumna_起始列) {
        for (Cell celda_单元格 : fila_行) {
            if (celda_单元格.getColumnIndex() >= desdeColumna_起始列 && !vacia_判断是否为空(celda_单元格)) {
                return true;
            }
        }
        return false;
    }

    // 判断是否为空 | Distingue una celda vacía de una que contiene datos.
    private boolean vacia_判断是否为空(Cell celda_单元格) {
        return celda_单元格 == null || celda_单元格.getCellType() == CellType.BLANK
                || celda_单元格.getCellType() == CellType.STRING && celda_单元格.getStringCellValue().isBlank();
    }

    // 报告文件错误 | Explica el error de formato del fichero.
    private IllegalArgumentException archivoInvalido_报告文件错误(Exception causa_原因) {
        return new IllegalArgumentException("No se pudo leer el archivo. Descarga y rellena la plantilla XLSX.",
                causa_原因);
    }
}
