/*
 * 扫描页识别 | Reconoce el texto de una página escaneada.
 *     1. 按像素上限生成灰度图 | Renderiza una imagen gris con un límite de píxeles.
 *     2. 通过管道调用本机识别程序 | Se comunica con Tesseract mediante tuberías.
 *     3. 限制运行时间并回收进程 | Limita el tiempo y libera el proceso.
 */

package com.fiscaleasy.service.importar;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
final class OcrPdf_扫描识别 {
    private static final int DPI_分辨率 = 250;
    private static final int MAX_PIXELES_像素上限 = 10_000_000;
    private static final int MAX_BYTES_TEXTO_文本字节上限 = 80_000;
    private static final int LIMITE_SEGUNDOS_超时秒数 = 15;

    // 可执行程序 | Nombre o ruta del programa Tesseract.
    private final String ejecutable_可执行程序;

    // 语言包目录 | Directorio que contiene el modelo de idioma.
    private final String tessdata_语言包目录;

    // 识别许可 | Un único permiso limita el OCR a una página simultánea.
    private final Semaphore turno_识别许可 = new Semaphore(1);

    // 选择可用的识别程序和西语模型 | Elige el ejecutable y los datos de idioma para el OCR.
    OcrPdf_扫描识别(@Value("${fiscaleasy.ocr.ejecutable:}") String ejecutable_可执行程序,
                  @Value("${fiscaleasy.ocr.tessdata:}") String tessdata_语言包目录) {
        Path motorLocal_本地引擎 = Path.of(".local", "ocr").toAbsolutePath();
        boolean windows_是否为微软系统 = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
        Path binarioLocal_本地程序 = motorLocal_本地引擎.resolve("bin").resolve(windows_是否为微软系统
                ? "tesseract.exe" : "tesseract");
        Path datosLocales_本地语言包 = motorLocal_本地引擎.resolve("tessdata");
        boolean usarMotorLocal_使用本地引擎 = ejecutable_可执行程序.isBlank()
                && Files.isRegularFile(binarioLocal_本地程序)
                && Files.isRegularFile(datosLocales_本地语言包.resolve("spa.traineddata"));
        String programaEnPath_系统程序 = ejecutable_可执行程序.isBlank() ? "tesseract" : ejecutable_可执行程序;
        this.ejecutable_可执行程序 = usarMotorLocal_使用本地引擎 ? binarioLocal_本地程序.toString()
                : programaEnPath_系统程序;
        this.tessdata_语言包目录 = usarMotorLocal_使用本地引擎 && tessdata_语言包目录.isBlank()
                ? datosLocales_本地语言包.toString() : tessdata_语言包目录;
    }

    // 识别扫描页 | Reserva el motor hasta terminar de procesar la página.
    String reconocer_识别扫描页(PDDocument documento_文档, int indice_索引) {
        if (!turno_识别许可.tryAcquire()) {
            throw new IllegalArgumentException("Hay otro OCR en curso. Vuelve a intentarlo en unos segundos.");
        }
        try {
            return leerImagen_识别图片(renderizar_渲染灰度图(documento_文档, indice_索引));
        } finally {
            // 即使识别失败，也要允许处理下一页 | Libera el permiso aunque falle el reconocimiento.
            turno_识别许可.release();
        }
    }

    /*
     * 渲染灰度图 | Comprueba las dimensiones antes de crear la imagen PNG.
     *     1. 先算像素总数再分配图像内存 | Calcula el número de píxeles antes de reservar memoria.
     *     2. 在内存中把灰度页编码为 PNG | Codifica la página en gris como PNG en memoria.
     */
    private byte[] renderizar_渲染灰度图(PDDocument documento_文档, int indice_索引) {
        PDRectangle pagina_页面 = documento_文档.getPage(indice_索引).getCropBox();
        double ancho_宽度 = Math.ceil(pagina_页面.getWidth() * (DPI_分辨率 / 72.0));
        double alto_高度 = Math.ceil(pagina_页面.getHeight() * (DPI_分辨率 / 72.0));
        if (!(ancho_宽度 > 0 && alto_高度 > 0 && ancho_宽度 * alto_高度 <= MAX_PIXELES_像素上限)) {
            throw new IllegalArgumentException("La página es demasiado grande para el OCR. Usa un escaneo A4 o similar.");
        }

        PDFRenderer renderer_渲染器 = new PDFRenderer(documento_文档);
        renderer_渲染器.setSubsamplingAllowed(true);
        try (ByteArrayOutputStream png_图像数据 = new ByteArrayOutputStream()) {
            BufferedImage imagen_图像 = renderer_渲染器.renderImageWithDPI(indice_索引, DPI_分辨率, ImageType.GRAY);
            try {
                if (!ImageIO.write(imagen_图像, "png", png_图像数据)) {
                    throw new IOException("No hay codificador PNG.");
                }
                return png_图像数据.toByteArray();
            } finally {
                imagen_图像.flush();
            }
        } catch (IOException ex_异常) {
            throw new IllegalArgumentException("No se pudo preparar la página escaneada para el OCR.", ex_异常);
        }
    }

    /*
     * 识别图片 | Envía la imagen al motor y recoge el texto en UTF-8.
     *     1. 同时发送图片和接收文字 | Envía la imagen y recibe el texto en paralelo.
     *     2. 限制等待时间与返回文本大小 | Limita la espera y el tamaño de la respuesta.
     *     3. 无论成功或失败都回收进程与任务 | Libera el proceso y las tareas incluso si hay un error.
     */
    private String leerImagen_识别图片(byte[] png_图像数据) {
        Process proceso_进程 = iniciarTesseract_启动识别程序();
        // 并行读写两个管道，不把扫描件另存到磁盘 | Drena las dos tuberías en paralelo, sin guardar una copia del escaneo en disco.
        FutureTask<Void> enviar_写入任务 = new FutureTask<>(() -> {
            try (var entrada_输入 = proceso_进程.getOutputStream()) {
                entrada_输入.write(png_图像数据);
            }
            return null;
        });
        FutureTask<byte[]> recibir_读取任务 = new FutureTask<>(() -> {
            try (var salida_输出 = proceso_进程.getInputStream()) {
                // 多读一个字节即可检测截断 | Leer un byte adicional permite detectar si se superó el límite.
                return salida_输出.readNBytes(MAX_BYTES_TEXTO_文本字节上限 + 1);
            }
        });
        try {
            iniciarTarea_启动读写线程("fiscaleasy-ocr-entrada", enviar_写入任务);
            iniciarTarea_启动读写线程("fiscaleasy-ocr-salida", recibir_读取任务);
            if (!proceso_进程.waitFor(LIMITE_SEGUNDOS_超时秒数, TimeUnit.SECONDS)) {
                throw new IllegalArgumentException(
                        "El OCR tardó demasiado. Usa un escaneo más claro o registra los datos manualmente.");
            }
            byte[] salida_输出 = recibir_读取任务.get(1, TimeUnit.SECONDS);
            if (salida_输出.length > MAX_BYTES_TEXTO_文本字节上限) {
                throw new IllegalArgumentException("La página contiene demasiado texto para esta importación.");
            }
            if (proceso_进程.exitValue() != 0) {
                throw new IllegalArgumentException(
                        "No se pudo leer el escaneo con OCR. Comprueba el idioma español de Tesseract.");
            }
            enviar_写入任务.get(1, TimeUnit.SECONDS);
            return new String(salida_输出, StandardCharsets.UTF_8);
        } catch (InterruptedException ex_异常) {
            // 恢复中断标记，方便调用者处理取消 | Restaura la marca de interrupción para que el llamador detecte la cancelación.
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Se interrumpió el OCR. Vuelve a intentarlo.", ex_异常);
        } catch (ExecutionException | TimeoutException ex_异常) {
            throw new IllegalArgumentException("No se pudo obtener el resultado del OCR.", ex_异常);
        } finally {
            if (proceso_进程.isAlive()) {
                proceso_进程.destroyForcibly();
            }
            enviar_写入任务.cancel(true);
            recibir_读取任务.cancel(true);
        }
    }

    // ┌─ D03c · 启动本机西语识别 | Ejecutar Tesseract en español ──────────────────┐
    // 启动识别程序 | Configura el idioma y conecta la entrada y la salida del proceso.
    private Process iniciarTesseract_启动识别程序() {
        try {
            Path ruta_路径 = Path.of(ejecutable_可执行程序);
            String programa_程序 = ruta_路径.getParent() == null ? ejecutable_可执行程序
                    : ruta_路径.toAbsolutePath().toString();
            List<String> comando_命令参数 = new ArrayList<>(List.of(programa_程序, "stdin", "stdout",
                    "-l", "spa", "--oem", "1", "--psm", "6", "--dpi", Integer.toString(DPI_分辨率)));
            ProcessBuilder proceso_进程配置 = new ProcessBuilder().redirectError(ProcessBuilder.Redirect.DISCARD);
            if (!tessdata_语言包目录.isBlank()) {
                // 部分 Windows 原生程序无法处理参数里的中文路径 | Los builds nativos de Windows pueden rechazar rutas Unicode en los argumentos.
                proceso_进程配置.directory(Path.of(tessdata_语言包目录).toFile());
                comando_命令参数.add("--tessdata-dir");
                comando_命令参数.add(".");
            }
            proceso_进程配置.command(comando_命令参数);
            proceso_进程配置.environment().put("OMP_THREAD_LIMIT", "2");
            return proceso_进程配置.start();
        } catch (IOException | InvalidPathException ex_异常) {
            throw new IllegalArgumentException(
                    "El OCR local no está disponible. Configura Tesseract o registra la factura manualmente.", ex_异常);
        }
    }
    // └─ D03c · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 启动读写线程 | Inicia una tarea auxiliar para una de las tuberías.
    private void iniciarTarea_启动读写线程(String nombre_名称, Runnable tarea_任务) {
        Thread hilo_线程 = new Thread(tarea_任务, nombre_名称);
        hilo_线程.setDaemon(true);
        hilo_线程.start();
    }
}
