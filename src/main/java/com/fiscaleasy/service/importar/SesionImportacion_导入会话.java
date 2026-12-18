package com.fiscaleasy.service.importar;

import com.fiscaleasy.service.importar.Importacion_发票导入.BorradorPdf_文档草稿;
import com.fiscaleasy.service.importar.Importacion_发票导入.Vista_导入预览;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

// ┌─ D07b · 会话独立保存预览 | Separar las vistas por sesión ──────────────────┐
/*
 * 每个浏览器会话只有一份预览 | Una sola vista previa por sesión.
 *     1. 新上传或重新复核时废弃旧确认码 | Invalida el código al subir o revisar de nuevo.
 *     2. 同一会话内顺序处理，避免重复提交 | Serializa las operaciones de una misma sesión.
 */
@Service
@SessionScope
public class SesionImportacion_导入会话 {
    private final Importacion_发票导入 importacion;
    private RevisionPdf_文档复核 revision;
    private Previa_预览 pendiente_待确认;

    public record RevisionPdf_文档复核(String id, BorradorPdf_文档草稿 pdf, DatosPdf_复核数据 datos, List<String> errores) {}
    public record Previa_预览(Vista_导入预览 vista, String token, RevisionPdf_文档复核 revision) {}

    public SesionImportacion_导入会话(Importacion_发票导入 importacion) {
        this.importacion = importacion;
    }
// └─ D07b · 结束 Fin ──────────────────────────────────────────────────────────┘

    public synchronized Previa_预览 tabla_预览表格(Long titular, MultipartFile archivo) throws IOException {
        pendiente_待确认 = null;
        revision = null;
        return preparar_生成确认码(importacion.previsualizar_预览表格(titular, archivo));
    }

    public synchronized RevisionPdf_文档复核 pdf_读取文档(Long titular, String tipo,
            MultipartFile archivo, boolean ocr) throws IOException {
        pendiente_待确认 = null;
        revision = null;
        var pdf = importacion.leerPdf_读取文档(titular, tipo, archivo, ocr);
        revision = new RevisionPdf_文档复核(UUID.randomUUID().toString(), pdf, pdf.datos(), List.of());
        return revision;
    }

    public synchronized RevisionPdf_文档复核 revision_读取复核(String id) {
        if (revision == null || (id != null && !revision.id().equals(id))) {
            throw new IllegalArgumentException("La revisión ya no está disponible. Vuelve a subir el PDF.");
        }
        return revision;
    }

    public synchronized Previa_预览 revisar_复核文档(String id, DatosPdf_复核数据 datos) {
        var pdf = revision_读取复核(id).pdf();
        pendiente_待确认 = null;
        var vista = importacion.revisarPdf_校验复核结果(pdf, datos);
        revision = new RevisionPdf_文档复核(id, pdf, datos, vista.filas().get(0).errores());
        return preparar_生成确认码(vista);
    }

    // ┌─ D07d · 签发并消费一次性确认码 | Usar un código una sola vez ──────────────┐
    private Previa_预览 preparar_生成确认码(Vista_导入预览 vista) {
        if (!vista.importable_判断能否导入()) return new Previa_预览(vista, null, revision);
        pendiente_待确认 = new Previa_预览(vista, UUID.randomUUID().toString(), revision);
        return pendiente_待确认;
    }

    // 写入前消费确认码，失败也要重新预览 | Consume el código antes de guardar aunque falle el lote.
    public synchronized int confirmar_确认导入(String token) {
        if (pendiente_待确认 == null || !pendiente_待确认.token().equals(token)) {
            throw new IllegalArgumentException("La previsualización ya no está disponible. Vuelve a subir el archivo.");
        }
        var vista = pendiente_待确认.vista();
        pendiente_待确认 = null;
        try {
            int total = importacion.confirmar_确认导入(vista);
            revision = null;
            return total;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(ex.getMessage() + " No se guardó el lote. Vuelve a previsualizarlo.", ex);
        }
    }
    // └─ D07d · 结束 Fin ──────────────────────────────────────────────────────────┘
}
