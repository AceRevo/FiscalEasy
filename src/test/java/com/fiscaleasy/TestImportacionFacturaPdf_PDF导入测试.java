/*
 * PDF导入测试 | Comprueba la revisión de facturas PDF.
 *     1. 构造文字页和扫描页 | Genera páginas con texto y páginas escaneadas.
 *     2. 验证来源、人工修正和确认 | Comprueba la procedencia, la corrección y la confirmación.
 */

package com.fiscaleasy;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.service.Contribuyentes_纳税人服务;
import com.fiscaleasy.service.Declaraciones_申报服务;
import com.fiscaleasy.service.Facturas_发票服务;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TestImportacionFacturaPdf_PDF导入测试 {
    private static final String RUTA_路径 = "/facturas/importar";

    // 模拟客户端 | Simula peticiones sin abrir un puerto de red.
    @Autowired private MockMvc mvc_模拟客户端;
    @Autowired private Contribuyentes_纳税人服务 contribuyentes_纳税人服务;
    @Autowired private Facturas_发票服务 facturas_发票服务;
    @Autowired private Declaraciones_申报服务 declaraciones_申报服务;

    // 确认后才写入 | Comprueba que la extracción sola no registra una factura.
    @Test
    void revisionAntesDeGuardar_确认后才写入() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号,
                sesion_会话, pdf_生成单页文档(1, false,
                        "FACTURA", "Número de factura: PDF-001", "Fecha de emisión: 31/03/2026",
                        "Proveedor: Taller de pruebas", "Base imponible: 1.250,50 EUR", "IVA: 21%",
                        "Descripción: Servicio de prueba"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PDF-001")))
                .andExpect(content().string(containsString("31/03/2026")))
                .andExpect(content().string(containsString("Taller de pruebas")))
                .andExpect(content().string(containsString("1.250,50")))
                .andExpect(content().string(containsString("21%")))
                .andExpect(model().attributeDoesNotExist("token"))
                .andReturn(), "revision");
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();

        String token_确认码 = atributo_获取页面属性(revisar_提交复核字段(sesion_会话,
                revision_复核码, "PDF-001", "31/03/2026", "1.250,50")
                .andExpect(model().attributeExists("token")).andReturn(), "token");
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(redirectedUrl("/facturas")).andExpect(flash().attributeExists("mensaje"));
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(flash().attributeExists("error"));

        Factura_发票 recibida_收票 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号).get(0);
        assertThat(recibida_收票.getNumero()).isEqualTo("PDF-001");
        assertThat(recibida_收票.getFecha()).isEqualTo(LocalDate.of(2026, 3, 31));
        assertThat(recibida_收票.getBaseImponible()).isEqualByComparingTo("1250.50");
        assertThat(recibida_收票.getCuotaIva()).isEqualByComparingTo("262.61");
        assertThat(recibida_收票.isDeduccionPendiente()).isTrue();
        assertThatThrownBy(() -> declaraciones_申报服务.calcularYGuardar_计算并保存(titular_纳税人编号, 2026, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("PDF-001");
    }

    // 修正后再查重 | Vuelve a buscar coincidencias tras editar la propuesta.
    @Test
    void correccionYDuplicados_修正后再查重() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        Contribuyente_纳税人 contribuyente_纳税人 = contribuyentes_纳税人服务.obtenerPorId_按编号查询(
                titular_纳税人编号).orElseThrow();
        facturas_发票服务.guardar_保存发票(new Factura_发票(contribuyente_纳税人,
                Factura_发票.TIPO_RECIBIDA_收到类型, "BASE-PDF",
                LocalDate.of(2026, 3, 1), "Taller de pruebas", new BigDecimal("100"), new BigDecimal("21"), null));
        MockHttpSession sesion_会话 = new MockHttpSession();
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号,
                sesion_会话, pdf_生成单页文档(1, false, "Factura nº: PDF-02",
                        "Proveedor: Taller de pruebas", "Base imponible: 35,00", "Base imponible: 95,00", "Tipo IVA: 21%"))
                .andExpect(content().string(containsString("fecha")))
                .andExpect(content().string(containsString("varios valores")))
                .andExpect(model().attributeDoesNotExist("token")).andReturn(), "revision");

        revisar_提交复核字段(sesion_会话, revision_复核码, "PDF-02", "31/02/2026", "1.250")
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("fecha")))
                .andExpect(content().string(containsString("separador de miles")));
        revisar_提交复核字段(sesion_会话, revision_复核码, "base-pdf", "31/03/2026", "35,00")
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("Ya existe en FiscalEasy")));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号))
                .extracting(Factura_发票::getNumero)
                .containsExactly("BASE-PDF");
    }

    // 拒绝无效文档 | Prueba documentos vacíos, protegidos, dañados y demasiado largos.
    @Test
    void rechazaPdfInvalido_拒绝无效文档() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        subir_上传测试文件(titular_纳税人编号, sesion_会话, pdf_生成单页文档(1, false))
                .andExpect(model().attributeExists("error"))
                .andExpect(content().string(containsString("texto extraíble")));
        subir_上传测试文件(titular_纳税人编号, sesion_会话, pdf_生成单页文档(6, false, "Factura: PDF-MULTI"))
                .andExpect(model().attributeExists("error"))
                .andExpect(content().string(containsString("hasta 5 páginas")));
        subir_上传测试文件(titular_纳税人编号, sesion_会话, pdf_生成单页文档(1, true, "Factura: PDF-CIFRADO"))
                .andExpect(model().attributeExists("error"))
                .andExpect(content().string(containsString("protegido")));
        subir_上传测试文件(titular_纳税人编号, sesion_会话,
                "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII))
                .andExpect(model().attributeExists("error"))
                .andExpect(model().attributeDoesNotExist("revision", "token"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
    }

    // 保留字段页码 | Sigue cada campo desde la propuesta hasta la confirmación.
    @Test
    void origenPorPagina_保留字段页码() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        byte[] archivo_文件 = pdfPorPaginas_生成多页文档(false,
                new String[]{"Factura: PDF-VARIAS", "Proveedor: Taller de pruebas", "Concepto: Servicio de prueba"},
                new String[]{},
                new String[]{"Factura: PDF-VARIAS", "Fecha: 31/03/2026", "Base imponible: 25,00", "IVA: 21%"});
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号, sesion_会话, archivo_文件)
                .andExpect(content().string(campoConOrigen_核对字段来源("numeroPdf",
                        "PDF-VARIAS", "Página 1 (texto), página 3 (texto)")))
                .andExpect(content().string(campoConOrigen_核对字段来源("basePdf", "25,00", "Página 3 (texto)")))
                .andExpect(model().attributeDoesNotExist("token")).andReturn(), "revision");
        revisar_提交复核字段(sesion_会话, revision_复核码, "PDF-VARIAS", "31/03/2026", "25,00")
                .andExpect(model().attributeExists("token"))
                .andExpect(content().string(celdaConOrigen_核对单元格来源("PDF-VARIAS",
                        "Página 1 (texto), página 3 (texto)")))
                .andExpect(content().string(celdaConOrigen_核对单元格来源("25.00", "Página 3 (texto)")));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
    }

    // 处理跨页冲突 | Exige revisar los valores incompatibles y marca el cambio manual.
    @Test
    void conflictoEntrePaginas_处理跨页冲突() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        byte[] archivo_文件 = pdfPorPaginas_生成多页文档(false,
                new String[]{"Factura: PDF-CONFLICTO", "Proveedor: Taller de pruebas", "Base imponible: 40"},
                new String[]{"Fecha: 31/03/2026", "Base imponible: 55", "IVA: 21%"});
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号, sesion_会话, archivo_文件)
                .andExpect(content().string(matchesPattern("(?s).*<input id=\"basePdf\"[^>]*value=\"\"[^>]*>.*")))
                .andExpect(content().string(containsString("varios valores en las páginas 1, 2")))
                .andExpect(model().attributeDoesNotExist("token")).andReturn(), "revision");
        revisar_提交复核字段(sesion_会话, revision_复核码, "PDF-CONFLICTO", "31/03/2026", "55")
                .andExpect(model().attributeExists("token"))
                .andExpect(content().string(celdaConOrigen_核对单元格来源("55", "Introducido manualmente")));
        mvc_模拟客户端.perform(get(RUTA_路径 + "/editar-pdf").session(sesion_会话))
                .andExpect(content().string(campoConOrigen_核对字段来源("basePdf", "55", "Introducido manualmente")));
    }

    // 避免猜测税率 | Descarta sugerencias con varios porcentajes en una línea.
    @Test
    void porcentajesAmbiguos_避免猜测税率() throws Exception {
        subir_上传测试文件(titular_创建测试纳税人(), new MockHttpSession(), pdf_生成单页文档(1,
                false, "Factura nº: PDF-MIXTO", "IVA: 4% y 21%"))
                .andExpect(model().attributeExists("revision"))
                .andExpect(content().string(containsString("tipo de IVA: rellena el dato")))
                .andExpect(model().attributeDoesNotExist("token"));
    }

    // 确认扫描票 | Verifica el OCR real y la confirmación posterior.
    @Test
    @EnabledIfEnvironmentVariable(named = "FISCALEASY_OCR_EJECUTABLE", matches = ".+")
    void confirmacionDeEscaneo_确认扫描票() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        byte[] escaneo_扫描页 = pdfEscaneado_生成扫描样例(false);
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号, sesion_会话, escaneo_扫描页)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OCR")))
                .andExpect(content().string(containsString("SCAN-204")))
                .andExpect(content().string(containsString("31/03/2026")))
                .andExpect(content().string(containsString("25,00")))
                .andExpect(model().attributeDoesNotExist("token")).andReturn(), "revision");
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
        String token_确认码 = atributo_获取页面属性(revisar_提交复核字段(sesion_会话,
                revision_复核码, "SCAN-204", "31/03/2026", "25,00")
                .andExpect(model().attributeExists("token")).andReturn(), "token");
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(redirectedUrl("/facturas")).andExpect(flash().attributeExists("mensaje"));

        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号))
                .singleElement().satisfies(recibida_收票 -> {
            assertThat(recibida_收票.getNumero()).isEqualTo("SCAN-204");
            assertThat(recibida_收票.getCuotaIva()).isEqualByComparingTo("5.25");
            assertThat(recibida_收票.isDeduccionPendiente()).isTrue();
        });
        assertThatThrownBy(() -> declaraciones_申报服务.calcularYGuardar_计算并保存(titular_纳税人编号, 2026, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("SCAN-204");

        String duplicada_重复项 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号,
                sesion_会话, escaneo_扫描页).andReturn(), "revision");
        revisar_提交复核字段(sesion_会话, duplicada_重复项, "SCAN-204", "31/03/2026", "25,00")
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("Ya existe en FiscalEasy")));
    }

    // ┌─ P03 · 混合 PDF 的来源页 | Verificar texto y OCR en un PDF ────────────────┐
    /*
     * 合并文字页与扫描页 | Comprueba la página y el método de cada dato.
     *     1. 生成同时包含文字页和图片页的样例 | Crea una factura con una página de texto y otra de imagen.
     *     2. 逐项核对页码和读取方式 | Comprueba la página y el método de cada campo.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FISCALEASY_OCR_EJECUTABLE", matches = ".+")
    void pdfMixto_合并文字页与扫描页() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        byte[] archivo_文件 = pdfEscaneado_生成扫描样例(false, new String[]{"Factura: PDF-TEXTO-OCR",
                "Fecha: 31/03/2026", "Proveedor: Taller de pruebas"},
                "Base imponible: 25,00 EUR", "IVA: 21%", "Concepto: Servicio de prueba");
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号, sesion_会话, archivo_文件)
                .andExpect(content().string(campoConOrigen_核对字段来源("numeroPdf",
                        "PDF-TEXTO-OCR", "Página 1 (texto)")))
                .andExpect(content().string(campoConOrigen_核对字段来源("basePdf", "25,00 EUR", "Página 2 (OCR)")))
                .andExpect(model().attributeDoesNotExist("token")).andReturn(), "revision");
        String token_确认码 = atributo_获取页面属性(revisar_提交复核字段(sesion_会话,
                revision_复核码, "PDF-TEXTO-OCR", "31/03/2026", "25,00 EUR")
                .andExpect(content().string(celdaConOrigen_核对单元格来源("25.00", "Página 2 (OCR)")))
                .andExpect(model().attributeExists("token")).andReturn(), "token");
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").session(sesion_会话).param("token", token_确认码))
                .andExpect(redirectedUrl("/facturas")).andExpect(flash().attributeExists("mensaje"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号))
                .singleElement().satisfies(recibida_收票 -> {
            assertThat(recibida_收票.getNumero()).isEqualTo("PDF-TEXTO-OCR");
            assertThat(recibida_收票.getCuotaIva()).isEqualByComparingTo("5.25");
            assertThat(recibida_收票.isDeduccionPendiente()).isTrue();
        });
        String facturaId_发票编号 = facturas_发票服务.obtenerPorContribuyente_按纳税人查询(
                titular_纳税人编号).get(0).getId().toString();
        mvc_模拟客户端.perform(get("/facturas/origen").param("id", facturaId_发票编号))
                .andExpect(content().string(containsString("numero · Página 1 (texto)")))
                .andExpect(content().string(containsString("baseImponible · Página 2 (OCR)")));
        mvc_模拟客户端.perform(get("/facturas/original").param("id", facturaId_发票编号))
                .andExpect(status().isOk()).andExpect(content().bytes(archivo_文件));
        String duplicada_重复项 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号,
                sesion_会话, archivo_文件).andReturn(), "revision");
        revisar_提交复核字段(sesion_会话, duplicada_重复项, "PDF-TEXTO-OCR", "31/03/2026", "25,00 EUR")
                .andExpect(model().attributeDoesNotExist("token"))
                .andExpect(content().string(containsString("Ya existe en FiscalEasy")));
    }
    // └─ P03 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 强制识别 | Recupera campos cuando la capa de texto está incompleta.
    @Test
    @EnabledIfEnvironmentVariable(named = "FISCALEASY_OCR_EJECUTABLE", matches = ".+")
    void ocrForzado_强制识别() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        mvc_模拟客户端.perform(multipart(RUTA_路径 + "/previsualizar-pdf")
                        .file(new MockMultipartFile("archivo", "mixto.pdf", "application/pdf",
                                pdfEscaneado_生成扫描样例(true)))
                        .param("contribuyenteId", titular_纳税人编号.toString())
                        .param("tipo", "RECIBIDA").param("usarOcr", "true"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("revision"))
                .andExpect(content().string(containsString("SCAN-204")))
                .andExpect(model().attributeDoesNotExist("token"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
    }

    /*
     * 隔离并更新复核 | Comprueba que una nueva revisión invalida la anterior en la misma sesión.
     *     1. 用同一份文档生成两次复核 | Revisa dos veces el mismo documento.
     *     2. 确认只有本次会话的最新预览有效 | Verifica que solo vale la última vista de la sesión.
     */
    @Test
    void revisionPorSesion_隔离并更新复核() throws Exception {
        Long titular_纳税人编号 = titular_创建测试纳税人();
        MockHttpSession sesion_会话 = new MockHttpSession();
        String revision_复核码 = atributo_获取页面属性(subir_上传测试文件(titular_纳税人编号,
                sesion_会话, pdf_生成单页文档(1, false, "Factura nº: PDF-EDIT",
                        "Proveedor: Taller de pruebas", "Fecha: 2026-03-31", "Base imponible: 50", "IVA: 21%"))
                .andReturn(), "revision");
        revisar_提交复核字段(new MockHttpSession(), revision_复核码, "PDF-EDIT", "2026-03-31", "50")
                .andExpect(redirectedUrl(RUTA_路径)).andExpect(flash().attributeExists("error"));
        String primero_第一个 = atributo_获取页面属性(revisar_提交复核字段(sesion_会话,
                revision_复核码, "PDF-EDIT", "2026-03-31", "50")
                .andReturn(), "token");
        mvc_模拟客户端.perform(get(RUTA_路径 + "/editar-pdf").session(sesion_会话))
                .andExpect(status().isOk()).andExpect(model().attribute("revision", revision_复核码));
        String actual_当前值 = atributo_获取页面属性(revisar_提交复核字段(sesion_会话,
                revision_复核码, "PDF-EDIT", "2026-03-31", "75")
                .andReturn(), "token");
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").param("token", primero_第一个).session(sesion_会话))
                .andExpect(flash().attributeExists("error"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号)).isEmpty();
        mvc_模拟客户端.perform(post(RUTA_路径 + "/confirmar").param("token", actual_当前值).session(sesion_会话))
                .andExpect(flash().attributeExists("mensaje"));
        assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular_纳税人编号).get(
                0).getBaseImponible()).isEqualByComparingTo("75");
    }

    // 上传测试文件 | Envía el PDF como formulario multipart.
    private ResultActions subir_上传测试文件(Long titular_纳税人编号, MockHttpSession sesion_会话,
            byte[] archivo_文件) throws Exception {
        return mvc_模拟客户端.perform(multipart(RUTA_路径 + "/previsualizar-pdf")
                .file(new MockMultipartFile("archivo", "muestra.pdf", "application/pdf", archivo_文件))
                .param("contribuyenteId", titular_纳税人编号.toString()).param("tipo", "RECIBIDA").session(sesion_会话));
    }

    // 提交复核字段 | Reproduce la corrección manual en la sesión indicada.
    private ResultActions revisar_提交复核字段(MockHttpSession sesion_会话, String revision_复核码,
            String numero_票号, String fecha_日期, String base_计税基础)
            throws Exception {
        return mvc_模拟客户端.perform(post(RUTA_路径 + "/revisar-pdf").session(sesion_会话).param("revision",
                revision_复核码)
                .param("numero", numero_票号).param("fecha", fecha_日期).param("contraparte", "Taller de pruebas")
                .param("baseImponible", base_计税基础).param("tipoIva", "21%").param("descripcion",
                        "Servicio de prueba"));
    }

    // 获取页面属性 | Recupera el atributo esperado en la respuesta.
    private String atributo_获取页面属性(MvcResult resultado_结果, String nombre_名称) {
        assertThat(resultado_结果.getModelAndView()).isNotNull();
        String valor_值 = (String) resultado_结果.getModelAndView().getModel().get(nombre_名称);
        assertThat(valor_值).isNotBlank();
        return valor_值;
    }

    // 核对字段来源 | Verifica el valor y su origen en el formulario.
    private org.hamcrest.Matcher<String> campoConOrigen_核对字段来源(String id_编号,
            String valor_值, String origen_来源) {
        return matchesPattern("(?s).*<input id=\"" + id_编号 + "\"[^>]*value=\"" + Pattern.quote(valor_值)
                + "\"[^>]*>\\s*<small[^>]*>" + Pattern.quote(origen_来源) + "</small>.*");
    }

    // 核对单元格来源 | Comprueba la procedencia junto al dato de la tabla.
    private org.hamcrest.Matcher<String> celdaConOrigen_核对单元格来源(String valor_值, String origen_来源) {
        return matchesPattern("(?s).*<td[^>]*>\\s*<span[^>]*>" + Pattern.quote(valor_值)
                + "</span>\\s*<small[^>]*>" + Pattern.quote(origen_来源) + "</small>\\s*</td>.*");
    }

    // 创建测试纳税人 | Prepara el titular de la importación.
    private Long titular_创建测试纳税人() {
        return contribuyentes_纳税人服务.guardar_保存纳税人(new Contribuyente_纳税人("23456789D",
                "Titular PDF", "Diseño", null)).getId();
    }

    // 缺项先核对，收票仍须确认抵扣 | Revisar omisiones y no deducir una compra por defecto.
    @Test
    void automatico_自动导入与抵扣() throws Exception {
        Long titular = titular_创建测试纳税人();
        for (boolean completa : new boolean[]{false, true}) {
            byte[] pdf = pdf_生成单页文档(1, false, "Número de factura: AUTO-PDF", "Fecha de emisión: 03/11/2026",
                    "Proveedor: Papel Aula", "Base imponible: 25,00 EUR", completa ? "IVA: 21%" : "Sin cuota");
            var resultado = mvc_模拟客户端.perform(multipart(RUTA_路径 + "/procesar")
                    .file(new MockMultipartFile("archivo", "prueba.pdf", "application/pdf", pdf))
                    .param("contribuyenteId", titular.toString()).param("tipo", "RECIBIDA").param("automatico", "true"));
            if (!completa) {
                resultado.andExpect(model().attributeExists("revision")).andExpect(model().attributeDoesNotExist("token"));
                assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular)).isEmpty();
            } else {
                resultado.andExpect(redirectedUrlPattern("/facturas/editar?id=*"));
                assertThat(facturas_发票服务.obtenerPorContribuyente_按纳税人查询(titular))
                        .singleElement().matches(f -> f.isDeduccionPendiente());
                assertThat(declaraciones_申报服务.obtenerPorContribuyente_按纳税人查询(titular)).isEmpty();
            }
        }
    }

    // 生成单页文档 | Prepara una factura de prueba en PDF.
    private byte[] pdf_生成单页文档(int paginas_页面列表, boolean protegido_加密文件,
            String... lineas_行列表) throws IOException {
        String[][] contenido_内容 = new String[paginas_页面列表][0];
        contenido_内容[0] = lineas_行列表;
        return pdfPorPaginas_生成多页文档(protegido_加密文件, contenido_内容);
    }

    // 生成多页文档 | Construye un PDF con el texto de cada página.
    private byte[] pdfPorPaginas_生成多页文档(boolean protegido_加密文件,
            String[]... paginas_页面列表) throws IOException {
        try (PDDocument documento_文档 = new PDDocument(); ByteArrayOutputStream salida_输出 =
                new ByteArrayOutputStream()) {
            for (String[] lineas_行列表 : paginas_页面列表) {
                agregarPaginaDeTexto_添加文字页(documento_文档, lineas_行列表);
            }
            if (protegido_加密文件) {
                documento_文档.protect(new StandardProtectionPolicy("propietario", "usuario", new AccessPermission()));
            }
            documento_文档.save(salida_输出);
            return salida_输出.toByteArray();
        }
    }

    // 添加文字页 | Escribe las líneas con una fuente incluida en PDFBox.
    private void agregarPaginaDeTexto_添加文字页(PDDocument documento_文档, String[] lineas_行列表) throws IOException {
        PDPage pagina_页面 = new PDPage();
        documento_文档.addPage(pagina_页面);
        if (lineas_行列表.length == 0) {
            return;
        }
        try (PDPageContentStream contenido_内容 = new PDPageContentStream(documento_文档, pagina_页面)) {
            contenido_内容.beginText();
            contenido_内容.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
            contenido_内容.setLeading(18);
            contenido_内容.newLineAtOffset(50, 735);
            for (String linea_行内容 : lineas_行列表) {
                contenido_内容.showText(linea_行内容);
                contenido_内容.newLine();
            }
            contenido_内容.endText();
        }
    }

    // 生成扫描样例 | Crea una factura con una página de imagen.
    private byte[] pdfEscaneado_生成扫描样例(boolean conCapaIncompleta_文字层不全) throws IOException {
        return pdfEscaneado_生成扫描样例(conCapaIncompleta_文字层不全, new String[0], "Factura: SCAN-204",
                "Fecha: 31/03/2026", "Proveedor: Taller de pruebas",
                "Base imponible: 25,00 EUR", "IVA: 21%", "Concepto: Servicio de prueba");
    }

    // 生成扫描样例 | Dibuja la factura y permite añadir una capa de texto.
    private byte[] pdfEscaneado_生成扫描样例(boolean conCapaIncompleta_文字层不全,
            String[] paginaDeTexto_文字页, String... lineas_行列表) throws IOException {
        BufferedImage imagen_图像 = new BufferedImage(1224, 1584, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D dibujo_绘图对象 = imagen_图像.createGraphics();
        try {
            dibujo_绘图对象.setColor(Color.WHITE);
            dibujo_绘图对象.fillRect(0, 0, imagen_图像.getWidth(), imagen_图像.getHeight());
            dibujo_绘图对象.setColor(Color.BLACK);
            dibujo_绘图对象.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            dibujo_绘图对象.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 36));
            for (int i = 0; i < lineas_行列表.length; i++) {
                dibujo_绘图对象.drawString(lineas_行列表[i], 100, 220 + i * 70);
            }
        } finally {
            dibujo_绘图对象.dispose();
        }
        try (PDDocument documento_文档 = new PDDocument(); ByteArrayOutputStream salida_输出 =
                new ByteArrayOutputStream()) {
            if (paginaDeTexto_文字页.length > 0) {
                agregarPaginaDeTexto_添加文字页(documento_文档, paginaDeTexto_文字页);
            }
            PDPage pagina_页面 = new PDPage();
            documento_文档.addPage(pagina_页面);
            try (PDPageContentStream contenido_内容 = new PDPageContentStream(documento_文档, pagina_页面)) {
                contenido_内容.drawImage(LosslessFactory.createFromImage(documento_文档, imagen_图像), 0, 0, 612, 792);
                if (conCapaIncompleta_文字层不全) {
                    contenido_内容.beginText();
                    contenido_内容.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    contenido_内容.newLineAtOffset(45, 50);
                    contenido_内容.showText("Archivo digitalizado");
                    contenido_内容.endText();
                }
            }
            documento_文档.save(salida_输出);
            return salida_输出.toByteArray();
        }
    }
}
