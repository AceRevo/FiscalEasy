/*
 * 表格导入测试 | Comprueba las importaciones de hojas de cálculo.
 *     1. 生成有效和异常的模板 | Genera plantillas válidas y erróneas.
 *     2. 验证查重、会话和事务边界 | Verifica duplicados, sesiones y transacciones.
 */

package com.fiscaleasy;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.Facturas_发票服务;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TestImportacionFacturas_表格导入测试 {
    private static final String RUTA_路径 = "/facturas/importar";
    private static final String[] CABECERAS_表头 = {
            "tipo", "numero", "fecha", "contraparte", "base_imponible", "tipo_iva", "descripcion"
    };

    // 模拟客户端 | Simula peticiones sin abrir un puerto de red.
    @Autowired private MockMvc mvc_模拟客户端;
    @Autowired private Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    @Autowired private Facturas_发票服务 facturas_发票服务;
    @Autowired private Declaraciones_申报服务 declaraciones_申报服务;

    // 校验位错误时不能取得确认码 | No autoriza la importación de un NIF español inválido.
    @Test
    void proveedor_拦截错误校验位() throws Exception {
        Long titular = titular_创建测试纳税人();
        previsualizar_请求表格预览(titular, new MockHttpSession(), xlsx_生成表格样例(
                new Object[]{"RECIBIDA", "R-1", "2026-03-31", "Proveedor", 100, 21, null, "ES-B12345675"}))
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("carácter de control")));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular)).isEmpty();
    }

    // 区分供应商并溯源 | Conserva el original y permite números iguales de distintos emisores.
    @Test
    void origenYProveedor_区分供应商并溯源() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        byte[] archivo_文件 = xlsx_生成表格样例(
                new Object[]{"RECIBIDA", "SERIE-01", "2026-03-31", "Proveedor Uno", 100, 21, null, "ES-B11111119"},
                new Object[]{"RECIBIDA", "SERIE-01", "2026-03-30", "Proveedor Dos", 50, 21, null, "ESB22222228"});
        String confirmacion_确认结果 = token_读取确认码(previsualizar_请求表格预览(titular_纳税人编号,
                sesion_会话, archivo_文件)
                .andExpect(model().attributeExists("token")).andReturn());
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", confirmacion_确认结果))
                .andExpect(flash().attributeExists("mensaje"));

        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).hasSize(
                2).allMatch(Factura_发票::isDeduccionPendiente);
        Factura_发票 primera_第一项 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号).get(0);
        String huella_指纹 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(archivo_文件));
        mvc_模拟客户端.perform(get("/facturas/origen").param("id", primera_第一项.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(huella_指纹)))
                .andExpect(content().string(containsString("Facturas · fila 2")));
        mvc_模拟客户端.perform(get("/facturas/original").param("id", primera_第一项.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().bytes(archivo_文件));
        mvc_模拟客户端.perform(get("/facturas/documento").param("id", primera_第一项.getDocumento().getId().toString()))
                .andExpect(status().isOk()).andExpect(content().bytes(archivo_文件))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, xlsx_生成表格样例(
                new Object[]{"RECIBIDA", "serie-01", "2026-03-31", "Otro nombre", 100, 21, null, "b11111119"}))
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("Ya existe en FiscalEasy")));
    }

    // 核对模板下载 | Comprueba la hoja y sus cabeceras.
    @Test
    void descargaPlantilla_核对模板下载() throws Exception {
        byte[] bytes_字节数组 = mvc_模拟客户端.perform(get(RUTA_路径 + "/plantilla"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".xlsx")))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook libro_工作簿 = new XSSFWorkbook(new ByteArrayInputStream(bytes_字节数组))) {
            Sheet hoja_工作表 = libro_工作簿.getSheetAt(0);
            assertThat(hoja_工作表.getSheetName()).isEqualTo("Facturas");
            assertThat(hoja_工作表.getPhysicalNumberOfRows()).isEqualTo(1);
            assertThat(hoja_工作表.getRow(0).getCell(7).getStringCellValue()).isEqualTo("nif_proveedor");
            assertThat(hoja_工作表.getColumnStyle(1).getDataFormatString()).isEqualTo("@");
            for (int i = 0; i < CABECERAS_表头.length; i++) {
                assertThat(hoja_工作表.getRow(0).getCell(i).getStringCellValue()).isEqualTo(CABECERAS_表头[i]);
            }
        }
    }

    /*
     * 会话内确认 | Protege el lote de otra sesión y deja la compra pendiente.
     *     1. 先预览，再用另一会话尝试确认 | Genera la vista e intenta confirmarla desde otra sesión.
     *     2. 返回原会话确认后检查抵扣状态 | Vuelve a la sesión original y comprueba la deducción tras confirmar.
     */
    @Test
    void confirmacionPorSesion_会话内确认() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        MvcResult vista_预览 = previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, xlsx_生成表格样例(
                new Object[]{"EXPEDIDA", "00123", "2026-03-31", "Cliente", 100, 21, null},
                new Object[]{"RECIBIDA", "ENT-1", LocalDate.of(2026, 3, 30), "Proveedor", "50,00", 21, null}))
                .andExpect(status().isOk()).andExpect(model().attributeExists("token"))
                .andExpect(content().string(containsString("00123"))).andReturn();
        String token_确认码 = token_读取确认码(vista_预览);
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();

        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(new MockHttpSession()).param("token", token_确认码))
                .andExpect(flash().attributeExists("error"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();

        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(redirectedUrl("/facturas")).andExpect(flash().attributeExists("mensaje"));
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(flash().attributeExists("error"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号))
                .extracting(Factura_发票::getNumero)
                .containsExactly("00123", "ENT-1");
        Factura_发票 recibida_收票 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号).get(1);
        assertThat(recibida_收票.getCuotaIva()).isEqualByComparingTo("10.50");
        assertThat(recibida_收票.getCuotaDeducible()).isEqualByComparingTo("0.00");
        assertThat(recibida_收票.isDeduccionPendiente()).isTrue();
        assertThatThrownBy(() -> declaraciones_申报服务.calcularYGuardar_计算并保存(titular_纳税人编号, 2026, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ENT-1");
    }

    // 检查缺项与重复 | Marca las celdas vacías y los números repetidos.
    @Test
    void faltantesYDuplicados_检查缺项与重复() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        Contribuyente_纳税人 contribuyente_纳税人 = contribuyentes_纳税人服务.obtenerPorId_按编号查询(
                titular_纳税人编号).orElseThrow();
        facturas_发票服务.guardar_保存发票(new Factura_发票(contribuyente_纳税人,
                Factura_发票.TIPO_EXPEDIDA_开具类型, "BASE-1",
                LocalDate.of(2026, 3, 1), "Cliente", new BigDecimal("100"), new BigDecimal("21"), null));
        MockHttpSession sesion_会话 = new MockHttpSession();

        previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, xlsx_生成表格样例(
                new Object[]{"EXPEDIDA", " base-1 ", "2026-03-31", null, 100, 21, null},
                new Object[]{"RECIBIDA", "LOTE-1", "2026-03-31", "Proveedor", 50, 21, null},
                new Object[]{"RECIBIDA", "lote-1", "2026-03-31", "Proveedor", 50, 21, null}))
                .andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("contraparte")))
                .andExpect(content().string(containsString("Ya existe en FiscalEasy")))
                .andExpect(content().string(containsString("Número repetido en el archivo")));
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", "inventado"))
                .andExpect(flash().attributeExists("error"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号))
                .extracting(Factura_发票::getNumero)
                .containsExactly("BASE-1");
    }

    // 作废旧预览 | Impide confirmar el lote previo tras una nueva carga errónea.
    @Test
    void invalidaVistaAnterior_作废旧预览() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        String anterior_原记录 = token_读取确认码(previsualizar_请求表格预览(titular_纳税人编号,
                sesion_会话, xlsx_生成表格样例(venta_构造销票行("ANTES")))
                .andExpect(model().attributeExists("token")).andReturn());
        previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, new byte[]{1, 2, 3})
                .andExpect(status().isOk()).andExpect(model().attributeExists("error"))
                .andExpect(model().attributeDoesNotExist("token"));
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", anterior_原记录))
                .andExpect(flash().attributeExists("error"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
    }

    // 拦截公式和坏日期 | Comprueba que la vista previa identifica ambos errores.
    @Test
    void formulasYFechas_拦截公式和坏日期() throws Exception {
        previsualizar_请求表格预览(titular_创建测试纳税人(), new MockHttpSession(), xlsx_生成表格样例(
                new Object[]{"EXPEDIDA", "MAL", "2026-02-31", "Cliente", "=1+2", 21, null}))
                .andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("fecha")))
                .andExpect(content().string(containsString("fórmulas")));
    }

    // 核对模板限制 | Prueba cabeceras incorrectas y exceso de filas.
    @Test
    void limitesDePlantilla_核对模板限制() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        byte[] cabeceraIncorrecta_错误表头;
        try (XSSFWorkbook libro_工作簿 = new XSSFWorkbook(new ByteArrayInputStream(
                xlsx_生成表格样例(venta_构造销票行("A"))));
             ByteArrayOutputStream salida_输出 = new ByteArrayOutputStream()) {
            libro_工作簿.getSheetAt(0).getRow(0).getCell(1).setCellValue("número");
            libro_工作簿.write(salida_输出);
            cabeceraIncorrecta_错误表头 = salida_输出.toByteArray();
        }
        previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, cabeceraIncorrecta_错误表头)
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("cabeceras")));

        Object[][] demasiadasFilas_超行样例 = new Object[201][];
        for (int i = 0; i < demasiadasFilas_超行样例.length; i++) {
            demasiadasFilas_超行样例[i] = venta_构造销票行("A-" + i);
        }
        previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, xlsx_生成表格样例(demasiadasFilas_超行样例))
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("200 filas")));
        previsualizar_请求表格预览(titular_纳税人编号, sesion_会话, new byte[1024 * 1024 + 1])
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("1 MB")));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
    }

    // ┌─ P04 · 并发导入与回滚 | Probar dos importaciones simultáneas ──────────────┐
    /*
     * 并发确认不重复 | Comprueba que un conflicto no deja un lote a medias.
     *     1. 让两个任务同时提交有重复项的批次 | Lanza dos confirmaciones con facturas coincidentes.
     *     2. 核对成功批次和失败回滚 | Comprueba el lote aceptado y la reversión del otro.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void confirmacionConcurrente_并发确认不重复() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession primera_第一项 = new MockHttpSession();
        MockHttpSession segunda_第二项 = new MockHttpSession();
        ExecutorService hilos_线程池 = Executors.newFixedThreadPool(2);
        try {
            String token1_确认码一 = token_读取确认码(previsualizar_请求表格预览(titular_纳税人编号,
                    primera_第一项, xlsx_生成表格样例(venta_构造销票行("SOLO-A"), venta_构造销票行("COMUN")))
                    .andReturn());
            String token2_确认码二 = token_读取确认码(previsualizar_请求表格预览(titular_纳税人编号,
                    segunda_第二项, xlsx_生成表格样例(venta_构造销票行("SOLO-B"), venta_构造销票行("comun")))
                    .andReturn());
            CountDownLatch inicio_开始日 = new CountDownLatch(1);
            var resultado1_结果一 = hilos_线程池.submit(() -> confirmarTras_同步执行确认(inicio_开始日,
                    primera_第一项, token1_确认码一));
            var resultado2_结果二 = hilos_线程池.submit(() -> confirmarTras_同步执行确认(inicio_开始日,
                    segunda_第二项, token2_确认码二));
            inicio_开始日.countDown();
            boolean guardoPrimera_首次成功 = resultado1_结果一.get(20, TimeUnit.SECONDS);
            boolean guardoSegunda_再次成功 = resultado2_结果二.get(20, TimeUnit.SECONDS);
            assertThat(guardoPrimera_首次成功).isNotEqualTo(guardoSegunda_再次成功);
            assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(
                    titular_纳税人编号)).extracting(Factura_发票::getNumero)
                    .containsExactlyInAnyOrder(guardoPrimera_首次成功 ? new String[]{"SOLO-A", "COMUN"}
                            : new String[]{"SOLO-B", "comun"});
        } finally {
            hilos_线程池.shutdownNow();
            hilos_线程池.awaitTermination(5, TimeUnit.SECONDS);
            contribuyentes_纳税人服务.eliminar_删除记录(titular_纳税人编号);
        }
    }
    // └─ P04 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 同步执行确认 | Espera la señal antes de intentar guardar el lote.
    private boolean confirmarTras_同步执行确认(CountDownLatch inicio_开始日,
            MockHttpSession sesion_会话, String token_确认码) throws Exception {
        inicio_开始日.await();
        return mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(status().is3xxRedirection()).andReturn().getFlashMap().containsKey("mensaje");
    }

    // 创建测试纳税人 | Prepara el titular de la importación.
    private Long titular_创建测试纳税人() {
        return contribuyentes_纳税人服务.guardar_保存纳税人(new Contribuyente_纳税人("23456789D",
                "Titular importación", "Diseño", null)).getId();
    }

    // 预览不写入，自动模式按票据日期打开草稿，重复提交也只存一张 | Solo el botón automático guarda.
    @Test
    void automatico_自动入账与查重() throws Exception {
        Long titular = titular_创建测试纳税人();
        byte[] datos = xlsx_生成表格样例(venta_构造销票行("AUTO-1"));
        var archivo = new MockMultipartFile("archivo", "prueba.xlsx", null, datos);
        mvc_模拟客户端.perform(multipart(RUTA_路径 + "/procesar").file(archivo).param("contribuyenteId", titular.toString()))
                .andExpect(model().attributeExists("token"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular)).isEmpty();
        mvc_模拟客户端.perform(multipart(RUTA_路径 + "/procesar").file(archivo).param("contribuyenteId", titular.toString())
                .param("automatico", "true")).andExpect(redirectedUrlPattern("/declaraciones/preparacion?id=*"));
        mvc_模拟客户端.perform(multipart(RUTA_路径 + "/procesar").file(archivo).param("contribuyenteId", titular.toString())
                .param("automatico", "true")).andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("Ya existe en FiscalEasy")));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular)).hasSize(1);
        var borradores = declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(titular);
        assertThat(borradores).hasSize(1);
        assertThat(borradores.get(0).getTrimestre()).isEqualTo(1);
        assertThat(borradores.get(0).getResultado()).isEqualByComparingTo("21.00");
    }

    // 跨季时保留预览 | Un lote de dos trimestres necesita revisión.
    @Test
    void periodos_跨季预览() throws Exception {
        Long titular = titular_创建测试纳税人();
        var otra = venta_构造销票行("SEGUNDA");
        otra[2] = "2026-04-01";
        mvc_模拟客户端.perform(multipart(RUTA_路径 + "/procesar")
                .file(new MockMultipartFile("archivo", "prueba.xlsx", null,
                        xlsx_生成表格样例(venta_构造销票行("PRIMERA"), otra)))
                .param("contribuyenteId", titular.toString()).param("automatico", "true"))
                .andExpect(model().attributeExists("variosTrimestres", "token"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular)).isEmpty();
    }

    // 请求表格预览 | Envía el archivo en la sesión de prueba.
    private ResultActions previsualizar_请求表格预览(Long titular_纳税人编号,
            MockHttpSession sesion_会话, byte[] archivo_文件) throws Exception {
        return mvc_模拟客户端.perform(multipart(RUTA_路径 + "/previsualizar")
                .file(new MockMultipartFile("archivo", "facturas.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", archivo_文件))
                .session(sesion_会话).param("contribuyenteId", titular_纳税人编号.toString()));
    }

    // 读取确认码 | Obtiene el código que autoriza la confirmación de la vista.
    private String token_读取确认码(MvcResult vista_预览) {
        assertThat(vista_预览.getModelAndView()).isNotNull();
        return (String) vista_预览.getModelAndView().getModel().get("token");
    }

    // 构造销票行 | Prepara los valores de una factura expedida.
    private Object[] venta_构造销票行(String numero_票号) {
        return new Object[]{"EXPEDIDA", numero_票号, "2026-03-31", "Cliente", 100, 21, null};
    }

    // 生成表格样例 | Crea en memoria un libro con las filas del caso.
    private byte[] xlsx_生成表格样例(Object[]... filas_行列表) throws Exception {
        try (XSSFWorkbook libro_工作簿 = new XSSFWorkbook(); ByteArrayOutputStream salida_输出 =
                new ByteArrayOutputStream()) {
            Sheet hoja_工作表 = libro_工作簿.createSheet("Facturas");
            Row cabecera_表头 = hoja_工作表.createRow(0);
            for (int i = 0; i < CABECERAS_表头.length; i++) {
                cabecera_表头.createCell(i).setCellValue(CABECERAS_表头[i]);
            }
            if (java.util.Arrays.stream(filas_行列表).anyMatch(fila_行 -> fila_行.length > CABECERAS_表头.length)) {
                cabecera_表头.createCell(CABECERAS_表头.length).setCellValue("nif_proveedor");
            }
            var estiloFecha_日期样式 = libro_工作簿.createCellStyle();
            estiloFecha_日期样式.setDataFormat(libro_工作簿.createDataFormat().getFormat("yyyy-mm-dd"));
            for (int i = 0; i < filas_行列表.length; i++) {
                Row fila_行 = hoja_工作表.createRow(i + 1);
                for (int j = 0; j < filas_行列表[i].length; j++) {
                    if (filas_行列表[i][j] instanceof Number numero_数值) {
                        fila_行.createCell(j).setCellValue(numero_数值.doubleValue());
                    } else if (filas_行列表[i][j] instanceof LocalDate fecha_日期) {
                        var celda_单元格 = fila_行.createCell(j);
                        celda_单元格.setCellValue(fecha_日期);
                        celda_单元格.setCellStyle(estiloFecha_日期样式);
                    } else if (filas_行列表[i][j] instanceof String texto_文本) {
                        if (texto_文本.startsWith("=")) {
                            fila_行.createCell(j).setCellFormula(texto_文本.substring(1));
                        } else {
                            fila_行.createCell(j).setCellValue(texto_文本);
                        }
                    }
                }
            }
            libro_工作簿.write(salida_输出);
            return salida_输出.toByteArray();
        }
    }
}
