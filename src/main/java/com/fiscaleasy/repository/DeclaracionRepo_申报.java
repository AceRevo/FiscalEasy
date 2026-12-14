/*
 * 申报仓库 | Recupera las declaraciones guardadas.
 *     1. 按编号倒序列出全部草稿 | Ordena los borradores por identificador descendente.
 *     2. 按纳税人和期间查询 | Consulta por titular y periodo.
 */

package com.fiscaleasy.repository;

import com.fiscaleasy.model.Declaracion_申报草稿;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
// Spring Data 由 findBy 等方法名生成查询，保留属性拼写。 Spring | Data genera consultas a partir del nombre y sus propiedades.
public interface DeclaracionRepo_申报 extends JpaRepository<Declaracion_申报草稿, Long> {
    // 按编号从新到旧排列 | Ordena por identificador descendente.
    List<Declaracion_申报草稿> findAllByOrderByIdDesc();

    // 先按年度再按季度倒序 | Ordena los periodos del titular del más reciente al más antiguo.
    List<Declaracion_申报草稿> findByContribuyenteIdOrderByEjercicioDescTrimestreDesc(Long contribuyenteId);
}
