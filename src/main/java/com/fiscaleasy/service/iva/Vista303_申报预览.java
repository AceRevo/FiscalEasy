package com.fiscaleasy.service.iva;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.core.io.ClassPathResource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

// 仅绘制适用的栏位，不重算税款 | Borrador de régimen general. Los importes vienen del mismo 303.
public final class Vista303_申报预览 {
    private static final Color TINTA = new Color(0x20271F), VERDE = new Color(0x52742C),
            CLARO = new Color(0xE7EEDA), BORDE = new Color(0x91AB67);
    private final PDPageContentStream lienzo;
    private final PDType0Font fuente;
    private final Aeat_税务导出.Modelo303 datos;
    private final boolean chino;

    // ┌─ D16c · 同一页生成 PDF 和 PNG | Generar ambos formatos desde una página ───┐
    // 从同一页生成网页图和下载文件 | El navegador y la descarga muestran la misma página A4.
    public static byte[] generar_生成(Aeat_税务导出.Modelo303 datos, boolean chino, boolean pdf) throws IOException {
        try (var doc = new PDDocument(); var salida = new ByteArrayOutputStream();
             var entrada = new ClassPathResource("datos/Modelo303.ttf").getInputStream()) {
            var pagina = new PDPage(PDRectangle.A4);
            doc.addPage(pagina);
            try (var lienzo = new PDPageContentStream(doc, pagina)) {
                new Vista303_申报预览(lienzo, PDType0Font.load(doc, entrada, false), datos, chino).dibujar_绘制();
            }
            if (pdf) doc.save(salida);
            else ImageIO.write(new PDFRenderer(doc).renderImageWithDPI(0, 144), "png", salida);
            return salida.toByteArray();
        }
    }
    // └─ D16c · 结束 Fin ──────────────────────────────────────────────────────────┘

    private Vista303_申报预览(PDPageContentStream lienzo, PDType0Font fuente, Aeat_税务导出.Modelo303 datos, boolean chino) {
        this.lienzo = lienzo;
        this.fuente = fuente;
        this.datos = datos;
        this.chino = chino;
    }

    private String t(String es, String zh) { return chino && !zh.isEmpty() ? es + "  " + zh : es; }

    private void dibujar_绘制() throws IOException {
        caja(24, 22, 151, 59, CLARO);
        texto(33, 45, 133, 16, "FiscalEasy");
        texto(33, 67, 133, 10, t("Borrador interno", "内部草稿"));
        caja(181, 22, 303, 59, new Color(0xCDDFAC));
        texto(192, 46, 281, 14, t("Impuesto sobre el Valor Añadido", "增值税"));
        texto(192, 67, 281, 11, t("Autoliquidación trimestral", "季度自行申报"));
        caja(490, 22, 81, 59, CLARO);
        texto(501, 40, 61, 10, t("Modelo", "表格"));
        texto(502, 70, 60, 28, "303");

        seccion(99, 107, t("Identificación (1)", "纳税人信息"));
        caja(297, 100, 110, 20, CLARO);
        texto(306, 114, 94, 9, t("Devengo (2)", "申报期间"));
        texto(417, 114, 144, 10, t("Ejercicio", "年度") + " " + Aeat_税务导出.EJERCICIO_年度 + "     " + t("Período", "季度") + "  " + datos.trimestre() + "T");
        texto(35, 136, 99, 9, t("NIF", "税号"));
        texto(153, 136, 400, 9, t("Apellidos y nombre o razón social", "姓名或企业名称"));
        caja(35, 142, 110, 27, null);
        caja(153, 142, 407, 27, null);
        texto(41, 160, 97, 11, datos.nif());
        texto(159, 160, 395, 11, datos.nombre());
        texto(35, 191, 522, 10, t("Régimen general   /   Operaciones interiores corrientes", "一般税制 · 境内普通业务"));

        seccion(224, 350, t("Liquidación (3)", "税额计算"));
        texto(35, 264, 210, 12, t("IVA devengado", "销项税"));
        texto(253, 264, 99, 9, t("Base imponible", "税基"));
        texto(367, 264, 72, 9, t("Tipo %", "税率"));
        texto(453, 264, 103, 9, t("Cuota", "税额"));
        caja(35, 274, 171, 21, CLARO);
        texto(41, 289, 160, 10, t("Régimen general", "一般税制"));
        for (int fila = 0; fila < 3; fila++) {
            int y = 274 + fila * 27, n = 1 + fila * 3;
            campo(237, y, 117, n, false);
            campo(354, y, 89, n + 1, false);
            campo(443, y, 117, n + 2, false);
        }
        fila(365, 27, "Total cuota devengada", "销项税合计");
        texto(35, 424, 210, 12, t("IVA deducible", "可抵扣进项税"));
        texto(338, 424, 95, 9, t("Base", "税基"));
        texto(455, 424, 102, 9, t("Cuota", "税额"));
        texto(35, 451, 269, 10, t("Operaciones interiores corrientes", "境内日常采购"));
        campo(315, 433, 128, 28, false);
        campo(443, 433, 117, 29, false);
        fila(473, 45, "Total a deducir", "抵扣合计");
        fila(526, 46, "Resultado régimen general  [27] - [45]", "一般税制差额");

        seccion(592, 184, t("Resultado", "申报结果"));
        fila(621, 64, "Suma de resultados", "结果合计");
        texto(35, 671, 250, 10, t("Atribuible a la Administración del Estado", "归属国家税务局"));
        campo(315, 653, 128, 65, false);
        campo(443, 653, 117, 66, false);
        fila(685, 69, "Resultado de la autoliquidación", "本期自行申报结果");
        String tipo = switch (datos.valor(71).signum()) {
            case 1 -> t("A ingresar sin domiciliación", "应缴款，无自动扣款");
            case -1 -> t("A compensar", "留抵下期");
            default -> t("Resultado cero", "差额为零");
        };
        fila(730, 71, "Resultado  /  " + tipo, "");
        texto(24, 801, 547, 10, t("Borrador sin validez para presentar. No enviado a la AEAT.", "仅供核对，未向税务局提交。"));
        texto(24, 819, 547, 9, t("Importes en euros. Solo se muestran las casillas aplicables.", "金额单位为欧元，仅列适用栏位。"));
    }

    private void seccion(int y, int alto, String titulo) throws IOException {
        caja(24, y, 547, alto, null);
        caja(34, y - 9, 183, 21, VERDE);
        texto(42, y + 6, 166, 11, titulo, Color.WHITE);
    }

    private void fila(int y, int n, String es, String zh) throws IOException {
        if (n == 71 || n == 46) caja(35, y, 525, 27, CLARO);
        texto(41, y + 18, 395, 11, t(es, zh));
        campo(443, y, 117, n, true);
    }

    private void campo(int x, int y, int ancho, int n, boolean total) throws IOException {
        caja(x, y, ancho, 27, null);
        caja(x, y, 23, 27, CLARO);
        texto(x + 5, y + 18, 16, 10, n < 10 ? "0" + n : "" + n);
        String valor = datos.valor(n).setScale(2).toPlainString().replace('.', ',') + (n == 65 ? " %" : "");
        texto(x + ancho - 6, y + 18, 30 - ancho, total ? 12 : 10, valor);
    }

    private void caja(int x, int y, int ancho, int alto, Color fondo) throws IOException {
        lienzo.addRect(x, PDRectangle.A4.getHeight() - y - alto, ancho, alto);
        if (fondo == null) {
            lienzo.setStrokingColor(BORDE);
            lienzo.setLineWidth(.7f);
            lienzo.stroke();
        } else {
            lienzo.setNonStrokingColor(fondo);
            lienzo.fill();
        }
    }

    // 负宽度表示金额靠右，长名称按格宽缩放 | Un ancho negativo alinea las cifras a la derecha.
    private void texto(int x, int y, int ancho, int tamano, String texto) throws IOException {
        texto(x, y, ancho, tamano, texto, tamano > 11 ? VERDE : TINTA);
    }

    private void texto(int x, int y, int ancho, int tamano, String texto, Color color) throws IOException {
        float largo = fuente.getStringWidth(texto) / 1000;
        float ajuste = Math.min(tamano, Math.abs(ancho) / largo);
        lienzo.beginText();
        lienzo.setNonStrokingColor(color);
        lienzo.setFont(fuente, ajuste);
        lienzo.newLineAtOffset(ancho < 0 ? x - largo * ajuste : x, PDRectangle.A4.getHeight() - y);
        lienzo.showText(texto);
        lienzo.endText();
    }
}
