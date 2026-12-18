/*
 * 导出 Excel | Genera los archivos Excel de IVA.
 *     1. 账簿按年初至季末的发票生成 | Los libros acumulan las facturas desde enero.
 *     2. 准备包使用已保存的季度快照 | El paquete reproduce el trimestre guardado.
 */

package com.fiscaleasy.service.excel;

import com.fiscaleasy.model.Declaracion_申报草稿;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Facturas_发票服务;
import com.fiscaleasy.service.iva.Preparacion_申报快照;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class Exportar_表格导出 {

    private static final String[] COLUMNAS_列名 = {
            "Fecha", "Número", "Contraparte", "Descripción",
            "Base Imponible (€)", "Tipo IVA (%)", "Cuota IVA (€)", "Cuota Deducible (€)", "Total (€)"
    };

    private final Facturas_发票服务 facturas_发票服务;
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;

    public Exportar_表格导出(Facturas_发票服务 facturas_发票服务,
            Contribuyentes_纳税人服务 contribuyentes_纳税人服务) {
        this.facturas_发票服务 = facturas_发票服务;
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
    }

    // ┌─ D15b · 从一月累计的账簿 | Acumular los libros desde enero ────────────────┐
    // 内部账簿和 AEAT 使用同一期间 | Ambos libros parten del mismo acumulado anual.
    public List<Factura_发票> acumuladas_累计发票(Long titular_纳税人, int ejercicio_年度, int trimestre_季度) {
        contribuyentes_纳税人服务.exigir_查找纳税人(titular_纳税人);
        var lista_列表 = facturas_发票服务.obtenerAcumuladasHastaTrimestre_查询年内累计(titular_纳税人, ejercicio_年度, trimestre_季度);
        facturas_发票服务.comprobarDeduccionesConfirmadas_检查抵扣确认(lista_列表);
        return lista_列表;
    }

    /*
     * 导出增值税账簿 | Genera las hojas de expedidas y recibidas hasta el trimestre indicado.
     *     1. 校验从年初到所选季末的全部发票 | Revisa las facturas desde enero hasta el cierre elegido.
     *     2. 分别写入开出和收到的发票 | Escribe por separado las ventas y las compras.
     *     3. 把工作簿转换为下载内容 | Convierte el libro en bytes para la descarga.
     */
    public byte[] exportarLibrosIva_导出增值税账簿(Long contribuyenteId_纳税人编号,
            int ejercicio_年度, int trimestre_季度) {
        var facturas_发票列表 = acumuladas_累计发票(contribuyenteId_纳税人编号, ejercicio_年度, trimestre_季度);

        try (var libro_工作簿 = new Libro_工作簿()) {
            Sheet expedidas_销票表 = libro_工作簿.hoja_创建工作表("EXPEDIDAS", COLUMNAS_列名);
            Sheet recibidas_收票表 = libro_工作簿.hoja_创建工作表("RECIBIDAS", COLUMNAS_列名);
            for (Factura_发票 f_发票 : facturas_发票列表) {
                Sheet hoja_工作表 = f_发票.esExpedida_是否为销票() ? expedidas_销票表 : recibidas_收票表;
                libro_工作簿.fila_写入数据行(hoja_工作表, f_发票.getFecha(), f_发票.getNumero(),
                        f_发票.getContraparte(), f_发票.getDescripcion(),
                        f_发票.getBaseImponible(), f_发票.getTipoIva(), f_发票.getCuotaIva(),
                        f_发票.getCuotaDeducible(), f_发票.getTotal());
            }
            for (int i = 0; i < COLUMNAS_列名.length; i++) {
                expedidas_销票表.autoSizeColumn(i);
                recibidas_收票表.autoSizeColumn(i);
            }
            return libro_工作簿.contenido_导出字节();
        } catch (IOException ex_异常) {
            throw new IllegalStateException("No se pudo generar el archivo Excel.", ex_异常);
        }
    }
    // └─ D15b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ D15a · 季度准备包的四张表 | Preparar las cuatro hojas del trimestre ──────┐
    /*
     * 生成准备包 | Escribe las cuatro hojas del borrador en un único libro.
     *     1. 读取已保存的历史数据 | Usa la copia almacenada con el borrador.
     *     2. 把同一份计算依据分到四个工作表 | Distribuye el cálculo y sus justificantes entre cuatro hojas.
     */
    public byte[] generar_生成准备包(Preparacion_申报快照.Guardada_历史快照 guardada_已保存数据) {
        try (var libro_工作簿 = new Libro_工作簿()) {
            resumen_写入季度汇总(libro_工作簿, guardada_已保存数据);
            detalle_写入发票明细(libro_工作簿, guardada_已保存数据.datos());
            incidencias_写入异常清单(libro_工作簿, guardada_已保存数据.datos());
            reglas_写入规则说明(libro_工作簿, guardada_已保存数据.datos().regla());
            return libro_工作簿.contenido_导出字节();
        } catch (IOException ex_异常) {
            throw new IllegalStateException("No se pudo generar el paquete de preparación.", ex_异常);
        }
    }
    // └─ D15a · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 写入季度汇总 | Presenta el titular, el periodo y los totales guardados.
    private void resumen_写入季度汇总(Libro_工作簿 libro_工作簿,
            Preparacion_申报快照.Guardada_历史快照 guardada_已保存数据) {
        Preparacion_申报快照 datos_快照数据 = guardada_已保存数据.datos();
        Declaracion_申报草稿 borrador_草稿 = guardada_已保存数据.borrador();
        Sheet hoja_工作表 = libro_工作簿.hoja_创建工作表("Resumen", "Borrador interno", "Preparación trimestral de IVA");
        libro_工作簿.fila_写入数据行(hoja_工作表, "Contribuyente", datos_快照数据.titular());
        libro_工作簿.fila_写入数据行(hoja_工作表, "NIF", datos_快照数据.nif());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Periodo", datos_快照数据.inicio() + " / " + datos_快照数据.fin());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Versión de reglas", datos_快照数据.regla().version());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Vigencia",
                guardada_已保存数据.desactualizada() ? "Desactualizado · copia histórica" : "Datos vigentes");
        libro_工作簿.fila_写入数据行(hoja_工作表, "IVA devengado (€)", borrador_草稿.getIvaDevengado());
        libro_工作簿.fila_写入数据行(hoja_工作表, "IVA deducible (€)", borrador_草稿.getIvaDeducible());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Resultado (€)", borrador_草稿.getResultado());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Estado del borrador", borrador_草稿.getEstado());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Facturas incluidas", datos_快照数据.facturas().size());
        libro_工作簿.fila_写入数据行(hoja_工作表, "Avisos al calcular", datos_快照数据.incidencias().size());
        hoja_工作表.setColumnWidth(0, 29 * 256);
        hoja_工作表.setColumnWidth(1, 44 * 256);
    }

    // 写入发票明细 | Escribe una fila por factura con sus datos de procedencia.
    private void detalle_写入发票明细(Libro_工作簿 libro_工作簿, Preparacion_申报快照 datos_快照数据) {
        Sheet hoja_工作表 = libro_工作簿.hoja_创建工作表("Facturas", "Fecha", "Factura",
                "Tipo", "Contraparte", "ID proveedor", "Base (€)", "IVA (%)",
                "Cuota IVA (€)", "% deducible", "IVA devengado (€)", "IVA deducible (€)",
                "Deducción confirmada", "Original", "SHA-256", "Ubicación en el original", "Descripción");
        var multilinea_多行样式 = hoja_工作表.getWorkbook().createCellStyle();
        multilinea_多行样式.setWrapText(true);
        for (Preparacion_申报快照.Linea_发票明细 factura_明细行 : datos_快照数据.facturas()) {
            Preparacion_申报快照.Original_原件 original_原件 = factura_明细行.original();
            Row fila_行 = libro_工作簿.fila_写入数据行(hoja_工作表, factura_明细行.fecha(),
                    factura_明细行.numero(), factura_明细行.tipo(),
                    factura_明细行.contraparte(), factura_明细行.nifProveedor(),
                            factura_明细行.base(), factura_明细行.tasa(), factura_明细行.cuota(),
                    factura_明细行.porcentaje(), factura_明细行.devengado(), factura_明细行.deducible(),
                    factura_明细行.confirmada() ? "Sí" : "—",
                    original_原件 == null ? null : original_原件.archivo(),
                            original_原件 == null ? null : original_原件.sha256(),
                    original_原件 == null ? null : original_原件.ubicacion(), factura_明细行.descripcion());
            // 按来源文本的行数调整行高 | Ajusta la altura para que se pueda leer la procedencia completa.
            if (original_原件 != null) {
                fila_行.getCell(14).setCellStyle(multilinea_多行样式);
                long lineas_行列表 = original_原件.ubicacion().lines().mapToLong(linea_行内容 -> Math.max(1,
                        (linea_行内容.length() + 52) / 53)).sum();
                fila_行.setHeightInPoints(Math.max(1, lineas_行列表) * hoja_工作表.getDefaultRowHeightInPoints());
            }
        }
        hoja_工作表.setColumnWidth(3, 32 * 256);
        hoja_工作表.setColumnWidth(13, 69 * 256);
        hoja_工作表.setColumnWidth(14, 55 * 256);
        hoja_工作表.setColumnWidth(15, 30 * 256);
        hoja_工作表.createFreezePane(2, 1);
    }

    // 写入异常清单 | Lista los avisos detectados al calcular.
    private void incidencias_写入异常清单(Libro_工作簿 libro_工作簿, Preparacion_申报快照 datos_快照数据) {
        Sheet hoja_工作表 = libro_工作簿.hoja_创建工作表("Incidencias", "Factura / periodo", "Aviso y acción");
        for (Preparacion_申报快照.Incidencia_核对项 incidencia_异常项 : datos_快照数据.incidencias()) {
            libro_工作簿.fila_写入数据行(hoja_工作表, incidencia_异常项.factura(), incidencia_异常项.detalle());
        }
        if (datos_快照数据.incidencias().isEmpty()) {
            libro_工作簿.fila_写入数据行(hoja_工作表, "Trimestre", "Sin avisos en el momento del cálculo.");
        }
        hoja_工作表.setColumnWidth(1, 76 * 256);
    }

    // 写入规则说明 | Conserva la versión y los criterios usados en el trimestre.
    private void reglas_写入规则说明(Libro_工作簿 libro_工作簿,
            Preparacion_申报快照.Regla_计算规则 regla_规则) {
        Sheet hoja_工作表 = libro_工作簿.hoja_创建工作表("Reglas", "Versión", "Concepto", "Criterio aplicado");
        libro_工作簿.fila_写入数据行(hoja_工作表, regla_规则.version(), "Alcance", regla_规则.alcance());
        libro_工作簿.fila_写入数据行(hoja_工作表, regla_规则.version(), "Cuota IVA", regla_规则.cuota());
        libro_工作簿.fila_写入数据行(hoja_工作表, regla_规则.version(), "Deducción", regla_规则.deduccion());
        libro_工作簿.fila_写入数据行(hoja_工作表, regla_规则.version(), "Resultado", regla_规则.resultado());
        libro_工作簿.fila_写入数据行(hoja_工作表, regla_规则.version(), "Redondeo", regla_规则.redondeo());
        hoja_工作表.setColumnWidth(2, 100 * 256);
    }
}
