/*
 * 原件仓库 | Accede a los documentos importados.
 *     1. 下载时按编号查找原件 | Busca el original por identificador para descargarlo.
 *     2. 汇总时只查所需的元数据 | Para el resumen consulta solo los metadatos necesarios.
 */

package com.fiscaleasy.repository;

import com.fiscaleasy.model.DocumentoImportado_导入原件;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

// 通过查询投影按需获取字段 | La proyección permite seleccionar los campos necesarios.
public interface OriginalRepo_原件 extends JpaRepository<DocumentoImportado_导入原件, Long> {
    // 查询原件摘要 | Recupera identificador, nombre y huella sin cargar el contenido binario.
    @Query("select d.id as id, d.nombre as nombre, d.sha256 as sha256 from DocumentoImportado d where d.id in :ids")
    List<Metadatos_原件元数据> buscarMetadatos_查询原件摘要(Collection<Long> ids);

    // 原件元数据 | Proyección que evita cargar los bytes del original.
    interface Metadatos_原件元数据 {
        // 访问方法对应查询中指定的别名 | Cada método corresponde a un alias de la consulta.
        Long getId();
        String getNombre();
        String getSha256();
    }
}
