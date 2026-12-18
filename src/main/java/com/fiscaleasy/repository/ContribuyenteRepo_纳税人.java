/*
 * 纳税人仓库 | Consulta los titulares mediante Spring Data.
 *     1. 按税号查找记录 | Busca por NIF.
 *     2. 并发保存前锁定同一纳税人 | Bloquea al titular antes de escrituras concurrentes.
 */

package com.fiscaleasy.repository;

import com.fiscaleasy.model.Contribuyente_纳税人;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
// Spring Data 由 findBy 等方法名生成查询，保留属性拼写。 Spring | Data genera consultas a partir del nombre y sus propiedades.
public interface ContribuyenteRepo_纳税人 extends JpaRepository<Contribuyente_纳税人, Long> {
    // 按税号查找 | Busca un titular por su NIF.
    Optional<Contribuyente_纳税人> findByNif(String nif);

    // ┌─ D08a · 同一纳税人的写入锁 | Bloqueo de escritura por titular ─────────────┐
    // 锁定纳税人 | Serializa las escrituras de facturas de un mismo titular.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Contribuyente c where c.id = :id")
    Optional<Contribuyente_纳税人> bloquearParaGuardarFacturas_锁定纳税人(@Param("id") Long id);
    // └─ D08a · 结束 Fin ──────────────────────────────────────────────────────────┘
}
