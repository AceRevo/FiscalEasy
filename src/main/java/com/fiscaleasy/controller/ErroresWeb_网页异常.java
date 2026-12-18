package com.fiscaleasy.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.NoSuchElementException;

// ┌─ E02a · 网页提示和下载错误 | Avisos web y errores de descarga ─────────────┐
// 网页和下载共用错误规则，REST 接口保留 JSON | La API conserva sus respuestas JSON.
@ControllerAdvice(assignableTypes = {DeclaracionesWeb_申报.class, FacturasWeb_发票.class,
        ContribuyentesWeb_纳税人.class, ImportarWeb_导入.class, DescargasWeb_下载.class})
public class ErroresWeb_网页异常 {

    // 表单提交后把结果带回原页面 | Conserva el mensaje al redirigir el formulario.
    static boolean ejecutar_处理提交(RedirectAttributes flash, String mensaje_提示, Runnable accion_操作) {
        try {
            accion_操作.run();
            flash.addFlashAttribute("mensaje", mensaje_提示);
            return true;
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return false;
        }
    }

    // 下载失败只返回说明，不发送附件 | Un error nunca se entrega como archivo.
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, NoSuchElementException.class})
    public void error_返回错误(RuntimeException ex, HttpServletResponse respuesta) throws IOException {
        HttpStatus estado_状态 = HttpStatus.BAD_REQUEST;
        if (ex instanceof NoSuchElementException) estado_状态 = HttpStatus.NOT_FOUND;
        if (ex instanceof IllegalStateException) estado_状态 = HttpStatus.CONFLICT;
        respuesta.setStatus(estado_状态.value());
        respuesta.setHeader("X-Content-Type-Options", "nosniff");
        respuesta.setHeader("Cache-Control", "no-store");
        respuesta.setContentType("text/plain;charset=UTF-8");
        respuesta.getWriter().write(ex.getMessage());
    }
}
// └─ E02a · 结束 Fin ──────────────────────────────────────────────────────────┘
