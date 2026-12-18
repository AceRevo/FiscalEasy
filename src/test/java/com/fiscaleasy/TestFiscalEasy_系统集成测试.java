/*
 * 系统集成测试 | Comprueba los flujos principales de FiscalEasy.
 *     1. 验证季度边界、金额和抵扣 | Prueba periodos, importes y deducciones.
 *     2. 核对页面、草稿、下载和写入方式 | Verifica vistas, borradores, descargas y métodos HTTP.
 */

package com.fiscaleasy;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.Declaracion_申报草稿;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.Facturas_发票服务;
import com.fiscaleasy.service.excel.Exportar_表格导出;
import com.fiscaleasy.service.iva.ResumenIva_税率汇总;
import jakarta.persistence.EntityManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TestFiscalEasy_系统集成测试 {

    // 模拟客户端 | Simula peticiones sin abrir un puerto de red.
    @Autowired
    private MockMvc mockMvc_模拟客户端;

    // 纳税人服务 | Consulta y mantiene los titulares.
    @Autowired
    private Contribuyentes_纳税人服务 contribuyentes_纳税人服务;

    // 发票服务 | Valida y calcula las facturas.
    @Autowired
    private Facturas_发票服务 facturas_发票服务;

    // 申报服务 | Calcula y revisa los borradores.
    @Autowired
    private Declaraciones_申报服务 declaraciones_申报服务;

    // 账簿服务 | Genera los libros acumulados.
    @Autowired
    private Exportar_表格导出 excel_表格导出;

    @Autowired private EntityManager em;

    // 覆盖 DNI、三种 NIE 前缀和机构的两种校验位 | Control de personas y entidades.
    @Test
    void nif_检查税号校验字符() throws Exception {
        for (String nif : List.of("12345678Z", "X1234567L", "Y1234567X", "Z1234567R",
                "B12345674", "P1234567D", "Q0000000J", "W1234567D")) {
            assertThat(Contribuyentes_纳税人服务.validarNif_校验税号(" " + nif.toLowerCase(java.util.Locale.ROOT)))
                    .isEqualTo(nif);
        }
        for (String nif : List.of("12345678A", "X1234567A", "Y1234567L", "Z1234567X",
                "B12345675", "B1234567D", "P12345674", "Q0000000A")) {
            assertThatThrownBy(() -> Contribuyentes_纳税人服务.validarNif_校验税号(nif))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("control");
        }
        assertThat(Contribuyentes_纳税人服务.validarProveedor_校验供应商("RECIBIDA", "DE-123456789"))
                .isEqualTo("DE123456789");
        mockMvc_模拟客户端.perform(post("/contribuyentes/guardar").param("nif", "12345678A")
                        .param("nombre", "Prueba").param("actividad", "Venta"))
                .andExpect(redirectedUrl("/contribuyentes")).andExpect(flash().attribute("error", containsString("control")));
        assertThat(contribuyentes_纳税人服务.obtenerTodos_查询全部()).isEmpty();
    }

    // ┌─ P05 · 统计列表查询次数 | Contar las consultas del listado ────────────────┐
    // 每次清空一级缓存再访问纳税人姓名 | Verifica cada filtro sin aprovechar la caché de JPA.
    @Test
    void listado_每种筛选只查询一次() {
        var a = nuevoTitular_创建测试纳税人();
        var b = contribuyentes_纳税人服务.guardar_保存纳税人(new Contribuyente_纳税人("B12345674", "Empresa", "Venta", null));
        guardarExpedida_保存测试销票(a, "A1", LocalDate.of(2026, 2, 1));
        guardarExpedida_保存测试销票(b, "B1", LocalDate.of(2026, 2, 2));
        em.flush();
        var stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        boolean anterior = stats.isStatisticsEnabled();
        stats.setStatisticsEnabled(true);
        try {
            for (Long id : new Long[]{null, a.getId()}) {
                for (Integer ejercicio : new Integer[]{null, 2026}) {
                    em.clear();
                    long antes = stats.getPrepareStatementCount();
                    var filas = facturas_发票服务.filtrar_按条件筛选(id, ejercicio, ejercicio == null ? null : 1);
                    assertThat(filas).hasSize(id == null ? 2 : 1)
                            .allSatisfy(f -> assertThat(f.getContribuyente().getNombre()).isNotBlank());
                    assertThat(stats.getPrepareStatementCount() - antes).isOne();
                }
            }
        } finally {
            stats.setStatisticsEnabled(anterior);
        }
    }
    // └─ P05 · 结束 Fin ───────────────────────────────────────────────────────────┘

    @Test
    void descargas_缺失文件返回404() throws Exception {
        for (String ruta : List.of("/facturas/documento", "/facturas/original", "/facturas/origen",
                "/declaraciones/preparacion", "/declaraciones/preparacion/xlsx", "/declaraciones/preparacion/303.pdf")) {
            mockMvc_模拟客户端.perform(get(ruta).param("id", "-1"))
                    .andExpect(status().isNotFound()).andExpect(header().doesNotExist("Content-Disposition"));
        }
    }

    // 核对官方字段位置及累计范围 | Comprueba posiciones del 303, columnas del libro y vigencia.
    @Test
    void aeat_核对季度与年内累计() throws Exception {
        var c = nuevoTitular_创建测试纳税人();
        var enero = guardarExpedida_保存测试销票(c, "0001", LocalDate.of(2026, 1, 2));
        var venta = guardarExpedida_保存测试销票(c, "0002", LocalDate.of(2026, 4, 2));
        var compra = facturas_发票服务.guardar_保存发票(new Factura_发票(c, "RECIBIDA", "R1",
                LocalDate.of(2026, 4, 3), "Proveedor", new BigDecimal("25"), BigDecimal.valueOf(21),
                BigDecimal.valueOf(50), null));
        String id = declaraciones_申报服务.calcularYGuardar_计算并保存(c.getId(), 2026, 2).getId().toString();
        var modelo = post("/declaraciones/aeat").param("id", id).param("formato", "303").param("nifED", "12345678Z");
        mockMvc_模拟客户端.perform(modelo).andExpect(status().isBadRequest());
        mockMvc_模拟客户端.perform(post("/declaraciones/aeat").param("id", id).param("formato", "303")
                        .param("nifED", "12345678A").param("conforme", "si"))
                .andExpect(status().isBadRequest()).andExpect(content().string(containsString("control")))
                .andExpect(header().doesNotExist("Content-Disposition"));
        // ┌─ P06 · 核对文件长度与栏位 | Comprobar la longitud y las posiciones ────────┐
        byte[] bytes = mockMvc_模拟客户端.perform(modelo.param("conforme", "si")).andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString("202623456789D_2T.303")))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse().getContentAsByteArray();
        String fichero = new String(bytes, StandardCharsets.ISO_8859_1);
        assertThat(fichero).hasSize(3767).startsWith("<T303020262T0000><AUX>").endsWith("</T303020262T0000>");
        String p1 = fichero.substring(328, 1909);
        assertThat(p1).startsWith("<T30301000> I23456789D").endsWith("</T30301000>");
        assertThat(p1.substring(325, 364)).isEqualTo("000000000000100000210000000000000002100");
        assertThat(p1.substring(712, 746)).isEqualTo("0000000000000250000000000000000263");
        assertThat(p1.substring(483, 488)).isEqualTo("00175");
        assertThat(p1.substring(522, 527)).isEqualTo("00050");
        assertThat(p1.substring(600, 605)).isEqualTo("00140");
        assertThat(p1.substring(639, 644)).isEqualTo("00520");
        assertThat(p1.substring(695, 712)).isEqualTo("00000000000002100");
        assertThat(p1.substring(1001, 1035)).isEqualTo("0000000000000026300000000000001837");
        String p3 = fichero.substring(1909);
        assertThat(p3.substring(215, 220)).isEqualTo("10000");
        for (int inicio : List.of(198, 220, 339, 407)) {
            assertThat(p3.substring(inicio, inicio + 17)).isEqualTo("00000000000001837");
        }
        // └─ P06 · 结束 Fin ───────────────────────────────────────────────────────────┘

        mockMvc_模拟客户端.perform(get("/declaraciones/preparacion").param("id", id))
                .andExpect(content().string(containsString("303.png?id=" + id)))
                .andExpect(content().string(containsString("303.pdf?id=" + id)))
                .andExpect(content().string(containsString("Descargar Modelo 303")));
        String es = leerPdf_读取草稿(id, "es");
        assertThat(es).contains("23456789D", "21,00", "2,63", "18,37", "No enviado a la AEAT")
                .doesNotMatch("(?s).*\\p{IsHan}.*");
        assertThat(leerPdf_读取草稿(id, "zh")).contains("IVA devengado", "销项税", "18,37", "未向税务局提交");
        byte[] imagen = mockMvc_模拟客户端.perform(get("/declaraciones/preparacion/303.png").param("id", id))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse().getContentAsByteArray();
        assertThat(javax.imageio.ImageIO.read(new ByteArrayInputStream(imagen)).getWidth()).isGreaterThan(1000);

        var libros = post("/declaraciones/aeat").param("id", id).param("formato", "xlsx").param("conforme", "si")
                .param("iae", "A036533").param("nif_" + enero.getId(), "12345678Z")
                .param("nif_" + venta.getId(), "12345678Z").param("nif_" + compra.getId(), "B12345674");
        mockMvc_模拟客户端.perform(libros).andExpect(status().isBadRequest());
        byte[] xlsx = mockMvc_模拟客户端.perform(libros.param("fecha_" + compra.getId(), "2026-04-04"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            var ventas = libro.getSheet("EXPEDIDAS");
            var compras = libro.getSheet("RECIBIDAS");
            assertThat(ventas.getRow(2).getLastCellNum()).isEqualTo((short) 36);
            assertThat(compras.getRow(2).getLastCellNum()).isEqualTo((short) 42);
            assertThat(ventas.getRow(3).getCell(11).getStringCellValue()).isEqualTo("0001");
            assertThat(ventas.getRow(4).getCell(1).getStringCellValue()).isEqualTo("2T");
            assertThat(compras.getRow(3).getCell(12).getLocalDateTimeCellValue().toLocalDate()).isEqualTo("2026-04-04");
            assertThat(compras.getRow(3).getCell(29).getNumericCellValue()).isEqualTo(2.63);
        }
        // 早期未确认收票只拦截累计账簿 | Una compra pendiente anterior solo bloquea el acumulado.
        facturas_发票服务.guardar_保存发票(new Factura_发票(c, "RECIBIDA", "P1", LocalDate.of(2026, 1, 3),
                "Proveedor", BigDecimal.TEN, BigDecimal.TEN, null));
        mockMvc_模拟客户端.perform(libros).andExpect(status().isConflict());
        mockMvc_模拟客户端.perform(modelo).andExpect(status().isOk());
        guardarExpedida_保存测试销票(c, "0003", LocalDate.of(2026, 4, 5));
        mockMvc_模拟客户端.perform(modelo).andExpect(status().isConflict());
        for (String formato : List.of("pdf", "png")) {
            mockMvc_模拟客户端.perform(get("/declaraciones/preparacion/303." + formato).param("id", id))
                    .andExpect(status().isConflict()).andExpect(header().doesNotExist("Content-Disposition"));
        }
        mockMvc_模拟客户端.perform(libros).andExpect(status().isConflict());
        guardarExpedida_保存测试销票(c, "2025-01", LocalDate.of(2025, 1, 1));
        var anterior = declaraciones_申报服务.calcularYGuardar_计算并保存(c.getId(), 2025, 1);
        mockMvc_模拟客户端.perform(get("/declaraciones/preparacion/303.pdf").param("id", anterior.getId().toString()))
                .andExpect(status().isConflict());
        mockMvc_模拟客户端.perform(post("/declaraciones/aeat").param("id", anterior.getId().toString())
                .param("formato", "303").param("nifED", "12345678Z").param("conforme", "si"))
                .andExpect(status().isConflict()).andExpect(header().doesNotExist("Content-Disposition"));
    }

    // 低税率按栏汇总 | Las filas 01–06 conservan las bases y cuotas de los tipos reducidos.
    @Test
    void aeat_核对多档税率() throws Exception {
        var c = nuevoTitular_创建测试纳税人();
        int numero = 0;
        for (int tipo : List.of(4, 10, 4)) {
            facturas_发票服务.guardar_保存发票(new Factura_发票(c, "EXPEDIDA", "V" + ++numero,
                    LocalDate.of(2026, 2, 1), "Cliente", BigDecimal.TEN, BigDecimal.valueOf(tipo), null));
        }
        var d = declaraciones_申报服务.calcularYGuardar_计算并保存(c.getId(), 2026, 1);
        String id = d.getId().toString();
        assertThat(leerPdf_读取草稿(id, "es")).contains("20,00", "0,80", "1,00", "1,80");
        String datos = mockMvc_模拟客户端.perform(post("/declaraciones/aeat").param("id", id).param("formato", "303")
                        .param("conforme", "si").param("nifED", "12345678Z")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.ISO_8859_1);
        assertThat(datos.substring(328 + 208, 328 + 247)).isEqualTo("000000000000020000040000000000000000080");
        assertThat(datos.substring(328 + 286, 328 + 325)).isEqualTo("000000000000010000100000000000000000100");
    }

    // 读取实际下载的内容 | Comprueba el documento entregado por el controlador.
    private String leerPdf_读取草稿(String id, String idioma) throws Exception {
        byte[] pdf = mockMvc_模拟客户端.perform(get("/declaraciones/preparacion/303.pdf")
                        .param("id", id).param("idioma", idioma)).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf")).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString("borrador.pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isOne();
            return new PDFTextStripper().getText(doc);
        }
    }

    // 年末负数留抵、零抵扣与零结果 | Distingue saldo a compensar, deducción cero y resultado cero.
    @Test
    void aeat_留抵与零结果() throws Exception {
        var c = nuevoTitular_创建测试纳税人();
        for (int porcentaje : List.of(0, 100)) {
            facturas_发票服务.guardar_保存发票(new Factura_发票(c, "RECIBIDA", "R" + porcentaje,
                    LocalDate.of(2026, 10, 2), "Proveedor", BigDecimal.valueOf(100), BigDecimal.valueOf(21),
                    BigDecimal.valueOf(porcentaje), null));
            var d = declaraciones_申报服务.calcularYGuardar_计算并保存(c.getId(), 2026, 4);
            String texto = mockMvc_模拟客户端.perform(post("/declaraciones/aeat").param("id", d.getId().toString())
                    .param("formato", "303").param("conforme", "si").param("nifED", "12345678Z"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.ISO_8859_1);
            assertThat(leerPdf_读取草稿(d.getId().toString(), "zh")).contains(porcentaje == 0 ? "差额为零" : "留抵下期")
                    .contains(porcentaje == 0 ? "0,00" : "-21,00");
            assertThat(texto.charAt(328 + 12)).isEqualTo(porcentaje == 0 ? 'N' : 'C');
            assertThat(texto.substring(328 + 127, 328 + 130)).isEqualTo("200");
            assertThat(texto.substring(328 + 712, 328 + 729)).isEqualTo(porcentaje == 0 ? "0".repeat(17) : "00000000000010000");
            assertThat(texto.substring(1909 + 407, 1909 + 424)).isEqualTo(porcentaje == 0 ? "0".repeat(17) : "N0000000000002100");
        }
    }

    // 拒绝无效发票 | Comprueba que ni el tipo erróneo ni la contraparte vacía llegan al libro.
    @Test
    void rechazaFacturasInvalidas_拒绝无效发票() throws Exception {
        String titular_纳税人编号 = nuevoTitular_创建测试纳税人().getId().toString();
        for (String tipo_类型 : List.of("OTRO", "EXPEDIDA")) {
            mockMvc_模拟客户端.perform(post("/facturas/guardar").param("contribuyenteId", titular_纳税人编号)
                            .param("tipo", tipo_类型).param("numero", "MAL").param("fecha", "2026-03-10")
                            .param("contraparte", tipo_类型.equals("OTRO") ? "Cliente" : "   ")
                            .param("baseImponible", "100").param("tipoIva", "21"))
                    .andExpect(flash().attributeExists("error"));
        }
        assertThat(facturas_发票服务.obtenerTodas_查询全部()).isEmpty();
    }

    // 拦截残缺快照 | Impide ver, exportar o revisar un detalle dañado.
    @Test
    void rechazaDetalleIncompleto_拦截残缺快照() throws Exception {
        Contribuyente_纳税人 titular_纳税人 = nuevoTitular_创建测试纳税人();
        guardarExpedida_保存测试销票(titular_纳税人, "DET-1", LocalDate.of(2026, 3, 10));
        Declaracion_申报草稿 d_申报草稿 = declaraciones_申报服务.calcularYGuardar_计算并保存(
                titular_纳税人.getId(), 2026, 1);
        String id_编号 = d_申报草稿.getId().toString();
        String sinNumero_缺票号样例 = d_申报草稿.getPreparacion().replace("\"DET-1\"", "null");
        for (String detalle_明细 : List.of("{}", "null", "{mal", sinNumero_缺票号样例)) {
            d_申报草稿.setPreparacion(detalle_明细);
            mockMvc_模拟客户端.perform(get("/declaraciones/preparacion").param("id",
                    id_编号)).andExpect(status().isConflict());
            mockMvc_模拟客户端.perform(get("/declaraciones/preparacion/xlsx").param("id",
                    id_编号)).andExpect(status().isConflict());
            mockMvc_模拟客户端.perform(post("/declaraciones/revisar").param("id",
                    id_编号)).andExpect(flash().attributeExists("error"));
            assertThat(d_申报草稿.getEstado()).isEqualTo(Declaracion_申报草稿.ESTADO_BORRADOR_草稿状态);
        }
    }

    // ┌─ P07 · 改票号后保留旧快照 | Conservar el detalle original ─────────────────┐
    /*
     * 检测等额修改 | Cambia un número sin alterar la cuota y comprueba el historial.
     *     1. 修改票号但不改变金额 | Cambia el número sin variar el importe.
     *     2. 核对复核被拒绝且旧快照仍然可以导出 | Comprueba el rechazo de la revisión y la exportación del detalle anterior.
     */
    @Test
    void detectaCambiosConIgualTotal_检测等额修改() throws Exception {
        Contribuyente_纳税人 titular_纳税人 = nuevoTitular_创建测试纳税人();
        Factura_发票 venta_销票 = guardarExpedida_保存测试销票(titular_纳税人, "SNAP-01", LocalDate.of(2026, 3, 10));
        Declaracion_申报草稿 borrador_草稿 = declaraciones_申报服务.calcularYGuardar_计算并保存(
                titular_纳税人.getId(), 2026, 1);
        String id_编号 = borrador_草稿.getId().toString();
        mockMvc_模拟客户端.perform(get("/declaraciones/preparacion").param("id", id_编号))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SNAP-01")))
                .andExpect(content().string(containsString("IVA-INTERNO-1")));
        venta_销票.setNumero("SNAP-EDITADA");
        facturas_发票服务.guardar_保存发票(venta_销票);
        mockMvc_模拟客户端.perform(post("/declaraciones/revisar").param("id", id_编号))
                .andExpect(flash().attributeExists("error"));
        mockMvc_模拟客户端.perform(get("/declaraciones/preparacion").param("id", id_编号))
                .andExpect(content().string(containsString("Desactualizado")))
                .andExpect(content().string(containsString("SNAP-01")));
        byte[] contenido_内容 = mockMvc_模拟客户端.perform(get("/declaraciones/preparacion/xlsx").param("id", id_编号))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook libro_工作簿 = new XSSFWorkbook(new ByteArrayInputStream(contenido_内容))) {
            assertThat(libro_工作簿.getSheet("Resumen").getRow(0).getCell(
                    0).getStringCellValue()).isEqualTo("Borrador interno");
            assertThat(libro_工作簿.getSheet("Facturas").getRow(1).getCell(1).getStringCellValue()).isEqualTo("SNAP-01");
            assertThat(libro_工作簿.getSheet("Resumen").getRow(8).getCell(1).getNumericCellValue()).isEqualTo(21.00);
            assertThat(libro_工作簿.getSheet("Incidencias").getRow(1).getCell(
                    1).getStringCellValue()).contains("original");
            assertThat(libro_工作簿.getSheet("Reglas").getRow(1).getCell(0).getStringCellValue())
                    .isEqualTo("IVA-INTERNO-1");
        }
    }
    // └─ P07 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 验证期间边界 | Distingue el cierre de un ejercicio y el cambio de trimestre.
    @Test
    void limitesDelPeriodo_验证期间边界() {
        Contribuyente_纳税人 titular_纳税人 = nuevoTitular_创建测试纳税人();
        Factura_发票 diciembre_十二月发票 = guardarExpedida_保存测试销票(titular_纳税人,
                "DIC", LocalDate.of(2025, 12, 31));
        Factura_发票 enero_一月发票 = guardarExpedida_保存测试销票(titular_纳税人, "ENE", LocalDate.of(2026, 1, 1));
        Factura_发票 marzo_三月发票 = guardarExpedida_保存测试销票(titular_纳税人, "MAR", LocalDate.of(2026, 3, 31));
        Factura_发票 abril_四月发票 = guardarExpedida_保存测试销票(titular_纳税人, "ABR", LocalDate.of(2026, 4, 1));

        assertThat(facturas_发票服务.filtrar_按条件筛选(null, 2026,
                null)).containsExactly(abril_四月发票, marzo_三月发票, enero_一月发票);
        assertThat(facturas_发票服务.filtrar_按条件筛选(titular_纳税人.getId(), 2025,
                null)).containsExactly(diciembre_十二月发票);
        assertThat(facturas_发票服务.obtenerPorTrimestre_查询本季度(titular_纳税人.getId(),
                2026, 1)).containsExactly(enero_一月发票, marzo_三月发票);
        assertThat(facturas_发票服务.obtenerPorTrimestre_查询本季度(titular_纳税人.getId(),
                2025, 4)).containsExactly(diciembre_十二月发票);
        assertThat(facturas_发票服务.obtenerAcumuladasHastaTrimestre_查询年内累计(titular_纳税人.getId(), 2026, 2))
                .containsExactly(enero_一月发票, marzo_三月发票, abril_四月发票);
    }

    // 拒绝错误期间 | Verifica las fechas fuera de los límites permitidos.
    @Test
    void rechazaPeriodosInvalidos_拒绝错误期间() {
        Contribuyente_纳税人 titular_纳税人 = nuevoTitular_创建测试纳税人();
        Long titularId_纳税人编号 = titular_纳税人.getId();

        assertThatThrownBy(() -> facturas_发票服务.filtrar_按条件筛选(titularId_纳税人编号, 999, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ejercicio");
        assertThatThrownBy(() -> declaraciones_申报服务.calcularYGuardar_计算并保存(titularId_纳税人编号, 10000, 4))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ejercicio");
        assertThatThrownBy(() -> declaraciones_申报服务.obtenerDesglosePorTipoIva_按税率汇总(
                titularId_纳税人编号, 2026, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("trimestre");
        assertThatThrownBy(() -> excel_表格导出.exportarLibrosIva_导出增值税账簿(titularId_纳税人编号, 2026, 5))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("trimestre");
        assertThat(declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(titularId_纳税人编号)).isEmpty();
    }

    // 提示且不写入 | Comprueba los avisos cuando faltan el titular o el periodo correcto.
    @Test
    void avisaSinCrearBorrador_提示且不写入() throws Exception {
        String titular_纳税人编号 = nuevoTitular_创建测试纳税人().getId().toString();

        mockMvc_模拟客户端.perform(get("/facturas").param("ejercicio", "999"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("error"));
        mockMvc_模拟客户端.perform(get("/declaraciones").param("trimestre", "5"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("error"))
                .andExpect(model().attributeDoesNotExist("desglose"));
        mockMvc_模拟客户端.perform(post("/declaraciones/calcular").param("contribuyenteId", titular_纳税人编号)
                        .param("ejercicio", "10000").param("trimestre", "1"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        mockMvc_模拟客户端.perform(get("/declaraciones/exportar").param("contribuyenteId", titular_纳税人编号)
                        .param("ejercicio", "2026").param("trimestre", "0"))
                .andExpect(status().isBadRequest()).andExpect(header().doesNotExist("Content-Disposition"));
        mockMvc_模拟客户端.perform(get("/declaraciones/exportar").param("contribuyenteId", Long.toString(Long.MAX_VALUE))
                        .param("ejercicio", "2026").param("trimestre", "1"))
                .andExpect(status().isBadRequest()).andExpect(header().doesNotExist("Content-Disposition"));
        assertThat(declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(Long.valueOf(
                titular_纳税人编号))).isEmpty();
    }

    // 空季度不生成草稿 | Impide guardar un trimestre sin facturas.
    @Test
    void trimestreVacio_空季度不生成草稿() {
        Long titularId_纳税人编号 = nuevoTitular_创建测试纳税人().getId();
        assertThatThrownBy(() -> declaraciones_申报服务.calcularYGuardar_计算并保存(titularId_纳税人编号, 2026, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("facturas");
        assertThat(declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(titularId_纳税人编号)).isEmpty();
    }

    // 确认与舍入 | Verifica el bloqueo inicial, el redondeo y el resultado negativo.
    @Test
    void deduccionYRedondeo_确认与舍入() throws Exception {
        Long titularId_纳税人编号 = nuevoTitular_创建测试纳税人().getId();
        String titular_纳税人编号 = titularId_纳税人编号.toString();
        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人编号))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));

        Factura_发票 pendiente_待确认项 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(
                titularId_纳税人编号).get(0);
        assertThat(pendiente_待确认项.getCuotaDeducible()).isEqualByComparingTo("0.00");
        mockMvc_模拟客户端.perform(get("/declaraciones").param("contribuyenteId", titular_纳税人编号)
                        .param("ejercicio", "2026").param("trimestre", "1"))
                .andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("desglose"))
                .andExpect(content().string(containsString(pendiente_待确认项.getNumero())));
        mockMvc_模拟客户端.perform(post("/declaraciones/calcular").param("contribuyenteId", titular_纳税人编号)
                        .param("ejercicio", "2026").param("trimestre", "1"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        mockMvc_模拟客户端.perform(get("/declaraciones/exportar").param("contribuyenteId", titular_纳税人编号)
                        .param("ejercicio", "2026").param("trimestre", "2"))
                .andExpect(status().isConflict()).andExpect(header().doesNotExist("Content-Disposition"));
        assertThat(declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(titularId_纳税人编号)).isEmpty();

        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人编号).param("id",
                pendiente_待确认项.getId().toString())
                        .param("deduccionConfirmada", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人编号).param("id",
                pendiente_待确认项.getId().toString())
                        .param("porcentajeDeducible", "50").param("deduccionConfirmada", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));
        Declaracion_申报草稿 borrador_草稿 = declaraciones_申报服务.calcularYGuardar_计算并保存(
                titularId_纳税人编号, 2026, 1);
        assertThat(borrador_草稿.getIvaDeducible()).isEqualByComparingTo("10.51");
        assertThat(borrador_草稿.getResultado()).isEqualByComparingTo("-10.51");
        mockMvc_模拟客户端.perform(get("/declaraciones/exportar").param("contribuyenteId", titular_纳税人编号)
                        .param("ejercicio", "2026").param("trimestre", "2"))
                .andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"));
    }

    // 区分零和未确认 | Distingue un cero confirmado de una propuesta sin confirmar.
    @Test
    void ceroConfirmado_区分零和未确认() throws Exception {
        Long titularId_纳税人编号 = nuevoTitular_创建测试纳税人().getId();
        String titular_纳税人编号 = titularId_纳税人编号.toString();
        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人编号).param("porcentajeDeducible",
                "100"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));
        Long facturaId_发票编号 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(
                titularId_纳税人编号).get(0).getId();

        assertThatThrownBy(() -> declaraciones_申报服务.calcularYGuardar_计算并保存(titularId_纳税人编号, 2026, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("PENDIENTE-1");
        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人编号).param("id",
                facturaId_发票编号.toString())
                        .param("porcentajeDeducible", "0").param("deduccionConfirmada", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));

        assertThat(declaraciones_申报服务.calcularYGuardar_计算并保存(titularId_纳税人编号, 2026, 1).getResultado())
                .isEqualByComparingTo("0.00");
    }

    // 拦截过期草稿 | Rechaza una revisión si las facturas han cambiado.
    @Test
    void bloqueaRevisionObsoleta_拦截过期草稿() throws Exception {
        Contribuyente_纳税人 titular_纳税人 = nuevoTitular_创建测试纳税人();
        guardarExpedida_保存测试销票(titular_纳税人, "VENTA-1", LocalDate.of(2026, 3, 1));
        Declaracion_申报草稿 borrador_草稿 = declaraciones_申报服务.calcularYGuardar_计算并保存(
                titular_纳税人.getId(), 2026, 1);
        String declaracionId_申报编号 = borrador_草稿.getId().toString();

        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人.getId().toString()))
                .andExpect(flash().attributeExists("mensaje"));

        mockMvc_模拟客户端.perform(post("/declaraciones/revisar").param("id", declaracionId_申报编号))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertThat(borrador_草稿.getEstado()).isEqualTo(Declaracion_申报草稿.ESTADO_BORRADOR_草稿状态);
        assertThat(borrador_草稿.getResultado()).isEqualByComparingTo("21.00");

        Factura_发票 recibida_收票 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(
                titular_纳税人.getId()).get(0);
        mockMvc_模拟客户端.perform(formularioRecibida_构造收票表单(titular_纳税人.getId().toString()).param("id",
                recibida_收票.getId().toString())
                        .param("porcentajeDeducible", "50").param("deduccionConfirmada", "true"))
                .andExpect(flash().attributeExists("mensaje"));

        mockMvc_模拟客户端.perform(post("/declaraciones/revisar").param("id", declaracionId_申报编号))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertThat(borrador_草稿.getEstado()).isEqualTo(Declaracion_申报草稿.ESTADO_BORRADOR_草稿状态);
        assertThat(borrador_草稿.getResultado()).isEqualByComparingTo("21.00");
    }

    // 创建测试纳税人 | Da de alta un titular para el caso de prueba.
    private Contribuyente_纳税人 nuevoTitular_创建测试纳税人() {
        return contribuyentes_纳税人服务.guardar_保存纳税人(new Contribuyente_纳税人("23456789D",
                "Titular de pruebas", "Diseño", null));
    }

    // 保存测试销票 | Prepara una venta de importe conocido.
    private Factura_发票 guardarExpedida_保存测试销票(Contribuyente_纳税人 titular_纳税人,
            String numero_票号, LocalDate fecha_日期) {
        return facturas_发票服务.guardar_保存发票(new Factura_发票(titular_纳税人,
                Factura_发票.TIPO_EXPEDIDA_开具类型, numero_票号, fecha_日期,
                "Cliente", new BigDecimal("100.00"), new BigDecimal("21"), null));
    }

    // 构造收票表单 | Prepara la petición para comprobar la deducción.
    private MockHttpServletRequestBuilder formularioRecibida_构造收票表单(String contribuyenteId_纳税人编号) {
        return post("/facturas/guardar").param("contribuyenteId", contribuyenteId_纳税人编号)
                .param("tipo", Factura_发票.TIPO_RECIBIDA_收到类型).param("numero", "PENDIENTE-1")
                .param("fecha", "2026-03-31").param("contraparte", "Proveedor de pruebas")
                .param("baseImponible", "100.05").param("tipoIva", "21");
    }

    // 验证业务与导出 | Recorre los servicios desde el alta hasta la descarga.
    @Test
    void serviciosYExportacion_验证业务与导出() throws Exception {
        // 1. 登记、编辑和校验纳税人 | 1. Alta, edición y validaciones de contribuyente.
        assertThatThrownBy(() -> contribuyentes_纳税人服务.guardar_保存纳税人(
                new Contribuyente_纳税人("MAL", "Error", "Test", null)))
                .isInstanceOf(IllegalArgumentException.class);

        Contribuyente_纳税人 titular_纳税人 = contribuyentes_纳税人服务.guardar_保存纳税人(
                new Contribuyente_纳税人("B99887762", "Empresa Test S.L.", "Consultoría", " ", "test@empresa.es"));
        assertThat(titular_纳税人.getRegimenFiscal()).isEqualTo(Contribuyente_纳税人.REGIMEN_GENERAL_一般税制);

        titular_纳税人.setActividad("Consultoría IT");
        contribuyentes_纳税人服务.guardar_保存纳税人(titular_纳税人);
        assertThat(contribuyentes_纳税人服务.obtenerPorId_按编号查询(titular_纳税人.getId()))
                .get().extracting(Contribuyente_纳税人::getActividad).isEqualTo("Consultoría IT");

        assertThatThrownBy(() -> contribuyentes_纳税人服务.guardar_保存纳税人(
                new Contribuyente_纳税人("b99887762", "Duplicada", "Otra", null)))
                .isInstanceOf(IllegalArgumentException.class);

        // 2. 检查发票的错误输入 | 2. Validaciones de factura.
        assertThatThrownBy(() -> facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_EXPEDIDA_开具类型, " ", LocalDate.of(2026, 10, 10),
                "Cliente", new BigDecimal("100"), new BigDecimal("21"), null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_EXPEDIDA_开具类型, "F-ERR", LocalDate.of(2026, 10, 10),
                "Cliente", BigDecimal.ZERO, new BigDecimal("21"), null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_EXPEDIDA_开具类型, "F-ERR", LocalDate.of(2026, 10, 10),
                "Cliente", new BigDecimal("100"), new BigDecimal("15"), null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_RECIBIDA_收到类型, "R-ERR", LocalDate.of(2026, 10, 10),
                "Prov", new BigDecimal("100"), new BigDecimal("21"), new BigDecimal("150"), null)))
                .isInstanceOf(IllegalArgumentException.class);

        // 3. 开票、收票、部分抵扣、筛选与查重 | 3. Facturas expedidas, recibidas con % deducible, filtro trimestral y anti-duplicados.
        Factura_发票 expedida21_税率21销票 = facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_EXPEDIDA_开具类型, "F-001", LocalDate.of(2026, 10, 10),
                "Cliente A", new BigDecimal("1000.00"), new BigDecimal("21"), "Servicio Q4"));

        Factura_发票 expedida10_税率10销票 = facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_EXPEDIDA_开具类型, "F-002", LocalDate.of(2026, 2, 10),
                "Cliente B", new BigDecimal("500.00"), new BigDecimal("10"), "Servicio Q1"));

        Factura_发票 recibida50_半额抵扣收票 = facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_RECIBIDA_收到类型, "R-001", LocalDate.of(2026, 10, 15),
                "Proveedor B", new BigDecimal("400.00"), new BigDecimal("21"), new BigDecimal("50"), "Gasto 50% Q4"));

        assertThat(expedida21_税率21销票.getCuotaIva()).isEqualByComparingTo("210.00");
        assertThat(expedida21_税率21销票.getCuotaDeducible()).isEqualByComparingTo("0.00");
        assertThat(recibida50_半额抵扣收票.getCuotaIva()).isEqualByComparingTo("84.00");
        assertThat(recibida50_半额抵扣收票.getCuotaDeducible()).isEqualByComparingTo("42.00");
        assertThat(recibida50_半额抵扣收票.getTotal()).isEqualByComparingTo("484.00");

        recibida50_半额抵扣收票.setDescripcion("Gasto 50% actualizado");
        facturas_发票服务.guardar_保存发票(recibida50_半额抵扣收票);

        assertThatThrownBy(() -> facturas_发票服务.guardar_保存发票(new Factura_发票(
                titular_纳税人, Factura_发票.TIPO_EXPEDIDA_开具类型, "f-001", LocalDate.of(2026, 10, 20),
                "Otro cliente", new BigDecimal("100.00"), new BigDecimal("21"), null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(facturas_发票服务.filtrar_按条件筛选(titular_纳税人.getId(), 2026, 4)).hasSize(2);
        assertThat(facturas_发票服务.filtrar_按条件筛选(null, 2026, 1)).contains(expedida10_税率10销票);
        assertThat(facturas_发票服务.filtrar_按条件筛选(titular_纳税人.getId(), null, null)).hasSize(3);
        assertThat(facturas_发票服务.filtrar_按条件筛选(null, null, null)).hasSize(3);

        // 4. 按税率汇总并生成 303 草稿 | 4. Desglose por tipo de IVA y declaración Modelo 303.
        List<ResumenIva_税率汇总> desgloseQ4_第四季明细 =
                declaraciones_申报服务.obtenerDesglosePorTipoIva_按税率汇总(titular_纳税人.getId(), 2026, 4);
        assertThat(desgloseQ4_第四季明细).hasSize(3);
        ResumenIva_税率汇总 linea21_税率明细 = desgloseQ4_第四季明细.get(2);
        assertThat(linea21_税率明细.tipoIva()).isEqualTo(21);
        assertThat(linea21_税率明细.ivaDevengado()).isEqualByComparingTo("210.00");
        assertThat(linea21_税率明细.ivaDeducible()).isEqualByComparingTo("42.00");

        Declaracion_申报草稿 declaracion_申报记录 = declaraciones_申报服务.calcularYGuardar_计算并保存(
                titular_纳税人.getId(), 2026, 4);
        assertThat(declaracion_申报记录.getModelo()).isEqualTo(Declaracion_申报草稿.MODELO_303_表单编号);
        assertThat(declaracion_申报记录.getIvaDevengado()).isEqualByComparingTo("210.00");
        assertThat(declaracion_申报记录.getIvaDeducible()).isEqualByComparingTo("42.00");
        assertThat(declaracion_申报记录.getResultado()).isEqualByComparingTo("168.00");
        assertThat(declaracion_申报记录.getEstado()).isEqualTo(Declaracion_申报草稿.ESTADO_BORRADOR_草稿状态);

        declaraciones_申报服务.marcarRevisada_标为已复核(declaracion_申报记录.getId());
        assertThat(declaraciones_申报服务.obtenerPorId_按编号查询(declaracion_申报记录.getId()))
                .get().extracting(Declaracion_申报草稿::getEstado).isEqualTo(
                        Declaracion_申报草稿.ESTADO_REVISADA_已复核状态);

        // 5. 导出截至第四季度的累计账簿 | 5. Exportación Excel acumulada hasta Q4.
        byte[] xlsx_表格数据 = excel_表格导出.exportarLibrosIva_导出增值税账簿(titular_纳税人.getId(), 2026, 4);
        try (XSSFWorkbook workbook_工作簿 = new XSSFWorkbook(new ByteArrayInputStream(xlsx_表格数据))) {
            assertThat(workbook_工作簿.getSheet("EXPEDIDAS")).isNotNull();
            assertThat(workbook_工作簿.getSheet("RECIBIDAS")).isNotNull();
            assertThat(workbook_工作簿.getSheet("EXPEDIDAS").getPhysicalNumberOfRows()).isEqualTo(3);
            assertThat(workbook_工作簿.getSheet("RECIBIDAS").getPhysicalNumberOfRows()).isEqualTo(2);
            assertThat(workbook_工作簿.getSheet("RECIBIDAS").getRow(1).getCell(7).getNumericCellValue()).isEqualTo(42.0);
        }

        // 6. 按依赖顺序清理样例 | 6. Eliminaciones limpias.
        declaraciones_申报服务.eliminar_删除记录(declaracion_申报记录.getId());
        facturas_发票服务.eliminar_删除发票(expedida10_税率10销票.getId());
        assertThat(declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人.getId())).isEmpty();
    }

    /*
     * 验证表单与请求方式 | Comprueba consultas, cambios, borrados y descargas por HTTP.
     *     1. 通过表单新增和编辑测试记录 | Crea y edita los registros de prueba mediante formularios.
     *     2. 验证 GET 不能复核或删除 | Comprueba que GET no permite revisar ni borrar.
     *     3. 用 POST 完成复核及清理 | Revisa y elimina mediante POST.
     */
    @Test
    void formulariosYMetodos_验证表单与请求方式() throws Exception {
        mockMvc_模拟客户端.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/contribuyentes"));

        mockMvc_模拟客户端.perform(post("/contribuyentes/guardar")
                        .param("nif", "INVALIDO")
                        .param("nombre", "Error")
                        .param("actividad", "Pruebas"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        mockMvc_模拟客户端.perform(post("/contribuyentes/guardar")
                        .param("nif", "12345678Z")
                        .param("nombre", "Ana Web")
                        .param("actividad", "Diseño")
                        .param("email", "ana@web.es"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("mensaje"));

        Contribuyente_纳税人 c_纳税人 = contribuyentes_纳税人服务.obtenerTodos_查询全部().get(0);

        mockMvc_模拟客户端.perform(get("/contribuyentes"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("contribuyentes"));

        mockMvc_模拟客户端.perform(get("/contribuyentes/editar").param("id", c_纳税人.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("contribuyenteEditar"));

        mockMvc_模拟客户端.perform(post("/contribuyentes/guardar")
                        .param("id", c_纳税人.getId().toString())
                        .param("nif", c_纳税人.getNif())
                        .param("nombre", "Ana Web Actualizada")
                        .param("actividad", "Diseño Web"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("mensaje"));

        mockMvc_模拟客户端.perform(post("/facturas/guardar")
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("tipo", Factura_发票.TIPO_EXPEDIDA_开具类型)
                        .param("numero", "WEB-001")
                        .param("fecha", "2026-10-12")
                        .param("contraparte", "Cliente Web")
                        .param("baseImponible", "200.00")
                        .param("tipoIva", "21")
                        .param("descripcion", "Web"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("mensaje"));

        mockMvc_模拟客户端.perform(post("/facturas/guardar")
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("tipo", Factura_发票.TIPO_EXPEDIDA_开具类型)
                        .param("numero", "WEB-001")
                        .param("fecha", "2026-10-12")
                        .param("contraparte", "Cliente Web")
                        .param("baseImponible", "200.00")
                        .param("tipoIva", "21"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        Factura_发票 f_发票 = facturas_发票服务.obtenerTodas_查询全部().get(0);

        mockMvc_模拟客户端.perform(get("/facturas")
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("ejercicio", "2026")
                        .param("trimestre", "4"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("facturas"));

        mockMvc_模拟客户端.perform(get("/facturas/editar").param("id", f_发票.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("facturaEditar"));

        mockMvc_模拟客户端.perform(post("/facturas/guardar")
                        .param("id", f_发票.getId().toString())
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("tipo", Factura_发票.TIPO_EXPEDIDA_开具类型)
                        .param("numero", "WEB-001")
                        .param("fecha", "2026-10-12")
                        .param("contraparte", "Cliente Web Mod")
                        .param("baseImponible", "300.00")
                        .param("tipoIva", "21"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("mensaje"));

        mockMvc_模拟客户端.perform(post("/declaraciones/calcular")
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("ejercicio", "2026")
                        .param("trimestre", "4"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("mensaje"));

        mockMvc_模拟客户端.perform(get("/declaraciones")
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("ejercicio", "2026")
                        .param("trimestre", "4"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("desglose", "declaraciones"))
                .andExpect(model().attribute("totalResultado", new BigDecimal("63.00")));

        Declaracion_申报草稿 d_申报草稿 = declaraciones_申报服务.obtenerTodas_查询全部().get(0);

        // 这四个 GET 都应返回 405，不能改变业务数据 | Las cuatro consultas deben devolver 405 sin modificar los registros.
        mockMvc_模拟客户端.perform(get("/declaraciones/revisar").param("id", d_申报草稿.getId().toString()))
                .andExpect(status().isMethodNotAllowed());
        mockMvc_模拟客户端.perform(get("/declaraciones/eliminar").param("id", d_申报草稿.getId().toString()))
                .andExpect(status().isMethodNotAllowed());
        mockMvc_模拟客户端.perform(get("/facturas/eliminar").param("id", f_发票.getId().toString()))
                .andExpect(status().isMethodNotAllowed());
        mockMvc_模拟客户端.perform(get("/contribuyentes/eliminar").param("id", c_纳税人.getId().toString()))
                .andExpect(status().isMethodNotAllowed());
        assertThat(d_申报草稿.getEstado()).isEqualTo(Declaracion_申报草稿.ESTADO_BORRADOR_草稿状态);

        mockMvc_模拟客户端.perform(post("/declaraciones/revisar").param("id", d_申报草稿.getId().toString()))
                .andExpect(flash().attributeExists("mensaje"));
        assertThat(d_申报草稿.getEstado()).isEqualTo(Declaracion_申报草稿.ESTADO_REVISADA_已复核状态);

        mockMvc_模拟客户端.perform(get("/declaraciones/exportar")
                        .param("contribuyenteId", c_纳税人.getId().toString())
                        .param("ejercicio", "2026")
                        .param("trimestre", "4"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

        mockMvc_模拟客户端.perform(post("/declaraciones/eliminar").param("id", d_申报草稿.getId().toString()))
                .andExpect(status().is3xxRedirection());
        mockMvc_模拟客户端.perform(post("/facturas/eliminar").param("id", f_发票.getId().toString()))
                .andExpect(status().is3xxRedirection());
        mockMvc_模拟客户端.perform(post("/contribuyentes/eliminar").param("id", c_纳税人.getId().toString()))
                .andExpect(status().is3xxRedirection());
    }
}
