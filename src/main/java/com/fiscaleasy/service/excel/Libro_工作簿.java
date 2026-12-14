/*
 * 工作簿封装 | Construye hojas de cálculo con Apache POI.
 *     1. 在同一工作簿中复用样式 | Reutiliza estilos dentro del mismo libro.
 *     2. 按值的类型写入单元格 | Escribe cada celda según su tipo.
 *     3. 导出字节并释放资源 | Genera los bytes y libera los recursos.
 */

package com.fiscaleasy.service.excel;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;

// 每次下载创建独立工作簿，样式不能跨工作簿共用 | Un libro por descarga. Los estilos de POI solo se pueden usar en el libro que los creó.
public final class Libro_工作簿 implements AutoCloseable {
    private final XSSFWorkbook libro_工作簿 = new XSSFWorkbook();
    private final CellStyle cabecera_表头 = libro_工作簿.createCellStyle();
    private final CellStyle decimal_小数格式 = formato_创建单元格格式("#,##0.00");

    // 初始化当前工作簿的表头样式 | Prepara el estilo de las cabeceras de este libro.
    public Libro_工作簿() {
        var negrita_粗体 = libro_工作簿.createFont();
        negrita_粗体.setBold(true);
        cabecera_表头.setFont(negrita_粗体);
    }

    // 创建单元格格式 | Crea un estilo perteneciente a este libro.
    public CellStyle formato_创建单元格格式(String patron_匹配规则) {
        var estilo_样式 = libro_工作簿.createCellStyle();
        estilo_样式.setDataFormat(libro_工作簿.createDataFormat().getFormat(patron_匹配规则));
        return estilo_样式;
    }

    // 创建工作表 | Crea la hoja y escribe los títulos de columna.
    public Sheet hoja_创建工作表(String nombre_名称, String... titulos_列标题) {
        Sheet hoja_工作表 = libro_工作簿.createSheet(nombre_名称);
        hoja_工作表.setDefaultColumnWidth(22);
        Row fila_行 = hoja_工作表.createRow(0);
        for (int i = 0; i < titulos_列标题.length; i++) {
            var celda_单元格 = fila_行.createCell(i);
            celda_单元格.setCellValue(titulos_列标题[i]);
            celda_单元格.setCellStyle(cabecera_表头);
        }
        hoja_工作表.createFreezePane(0, 1);
        return hoja_工作表;
    }

    // 写入数据行 | Elige el tipo de celda según el valor de cada columna.
    public Row fila_写入数据行(Sheet hoja_工作表, Object... valores_候选值) {
        Row fila_行 = hoja_工作表.createRow(hoja_工作表.getLastRowNum() + 1);
        for (int i = 0; i < valores_候选值.length; i++) {
            var celda_单元格 = fila_行.createCell(i);
            if (valores_候选值[i] instanceof BigDecimal importe_金额) {
                celda_单元格.setCellValue(importe_金额.doubleValue());
                celda_单元格.setCellStyle(decimal_小数格式);
            } else if (valores_候选值[i] != null) {
                celda_单元格.setCellValue(valores_候选值[i].toString());
            }
        }
        return fila_行;
    }

    // 导出字节 | Convierte el libro en bytes para la descarga.
    public byte[] contenido_导出字节() throws IOException {
        var salida_输出 = new ByteArrayOutputStream();
        libro_工作簿.write(salida_输出);
        return salida_输出.toByteArray();
    }

    // 关闭工作簿 | Libera los recursos de POI al salir del bloque try.
    @Override
    public void close() throws IOException {
        libro_工作簿.close();
    }
}
