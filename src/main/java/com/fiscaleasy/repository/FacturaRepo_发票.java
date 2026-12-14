/*
 * 发票仓库 | Define las consultas de facturas.
 *     1. 按纳税人和日期范围筛选 | Filtra por titular e intervalo de fechas.
 *     2. 为查重找出同类型同号发票 | Localiza coincidencias de tipo y número.
 */

package com.fiscaleasy.repository;

import com.fiscaleasy.model.Factura_发票;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
// Spring Data 由 findBy 等方法名生成查询，保留属性拼写。 Spring | Data genera consultas a partir del nombre y sus propiedades.
public interface FacturaRepo_发票 extends JpaRepository<Factura_发票, Long> {
    // 按日期倒序列出发票 | Muestra primero las facturas más recientes.
    List<Factura_发票> findAllByOrderByFechaDesc();

    // 按纳税人查发票，最近的在前 | Ordena las facturas del titular de la más reciente a la más antigua.
    List<Factura_发票> findByContribuyenteIdOrderByFechaDesc(Long contribuyenteId);

    // 按日期区间查全部纳税人的发票 | Filtra las facturas de cualquier titular por fechas.
    List<Factura_发票> findByFechaBetweenOrderByFechaDesc(LocalDate inicio, LocalDate fin);

    // 列出指定期间的发票，最近的在前 | Lista las facturas del periodo en orden descendente.
    List<Factura_发票> findByContribuyenteIdAndFechaBetweenOrderByFechaDesc(
            Long contribuyenteId, LocalDate inicio, LocalDate fin);

    // 按日期正序生成期间明细 | Recupera el detalle del periodo por orden cronológico.
    List<Factura_发票> findByContribuyenteIdAndFechaBetweenOrderByFechaAsc(
            Long contribuyenteId, LocalDate inicio, LocalDate fin);

    // 忽略票号大小写匹配同类发票 | Busca coincidencias de tipo y número sin distinguir mayúsculas.
    List<Factura_发票> findByContribuyenteIdAndTipoAndNumeroIgnoreCase(
            Long contribuyenteId, String tipo, String numero);
}
