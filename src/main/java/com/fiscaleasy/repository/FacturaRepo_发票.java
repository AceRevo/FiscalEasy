/*
 * 发票仓库 | Define las consultas de facturas.
 *     1. 按纳税人和日期范围筛选 | Filtra por titular e intervalo de fechas.
 *     2. 为查重找出同类型同号发票 | Localiza coincidencias de tipo y número.
 */

package com.fiscaleasy.repository;

import com.fiscaleasy.model.Factura_发票;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// ┌─ A01e · 一次查询发票与纳税人 | Consultar facturas con su titular ──────────┐
@Repository
public interface FacturaRepo_发票 extends JpaRepository<Factura_发票, Long> {
    // 列表带出纳税人，不加载原件 | Una sola consulta para las facturas y sus titulares, sin los archivos.
    @Query("""
            select f from Factura f join fetch f.contribuyente
            where (:id is null or f.contribuyente.id = :id)
              and (:inicio is null or f.fecha between :inicio and :fin)
            order by f.fecha desc
            """)
    List<Factura_发票> listar_筛选发票(Long id, LocalDate inicio, LocalDate fin);
// └─ A01e · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 季度计算和导出始终限定纳税人 | Los libros de un titular se ordenan de la más antigua a la más reciente.
    @Query("""
            select f from Factura f join fetch f.contribuyente
            where f.contribuyente.id = :id and f.fecha between :inicio and :fin
            order by f.fecha
            """)
    List<Factura_发票> periodo_按期间查询(Long id, LocalDate inicio, LocalDate fin);

    // 查重只读编号和供应商 | Para comparar emisores bastan el ID y el NIF del proveedor.
    interface Identidad_发票标识 {
        Long getId();
        String getNifProveedor();
    }

    @Query("""
            select f.id as id, f.nifProveedor as nifProveedor from Factura f
            where f.contribuyente.id = :id and f.tipo = :tipo and upper(f.numero) = upper(:numero)
            """)
    List<Identidad_发票标识> buscarCoincidencias_按票号查重(Long id, String tipo, String numero);

    // 仅在查看来源时加载文件内容 | Carga el original solo al consultar la procedencia.
    @EntityGraph(attributePaths = {"contribuyente", "documento"})
    Optional<Factura_发票> findWithDocumentoById(Long id);
}
