/*
 * 纳税人服务 | Aplica las reglas de alta y edición.
 *     1. 统一并校验税号 | Normaliza y valida el NIF.
 *     2. 避免不同纳税人共用同一税号 | Evita asignar el mismo NIF a dos titulares.
 */

package com.fiscaleasy.service;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.repository.ContribuyenteRepo_纳税人;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class Contribuyentes_纳税人服务 {

    private static final Pattern PATRON_NIF_税号格式 = Pattern.compile(
            "^[0-9XYZ][0-9]{7}[A-Z]$|^[ABCDEFGHJNPQRSUVW][0-9]{7}[0-9A-J]$");

    private final ContribuyenteRepo_纳税人 titularesRepo_纳税人仓库;

    public Contribuyentes_纳税人服务(ContribuyenteRepo_纳税人 titularesRepo_纳税人仓库) {
        this.titularesRepo_纳税人仓库 = titularesRepo_纳税人仓库;
    }

    // 查询全部 | Devuelve todos los contribuyentes.
    public List<Contribuyente_纳税人> obtenerTodos_查询全部() {
        return titularesRepo_纳税人仓库.findAll();
    }

    // 按编号查询 | Devuelve un valor opcional cuando el identificador puede no existir.
    public Optional<Contribuyente_纳税人> obtenerPorId_按编号查询(Long id_编号) {
        return titularesRepo_纳税人仓库.findById(id_编号);
    }

    // 表单、导入和报表统一校验纳税人 | Los formularios, las importaciones y los informes exigen un titular válido.
    public Contribuyente_纳税人 exigir_查找纳税人(Long id_编号) {
        return obtenerPorId_按编号查询(id_编号)
                .orElseThrow(() -> new IllegalArgumentException("Contribuyente no encontrado."));
    }

    // 同一事务中先锁定纳税人，再保存或复核 | Bloquea al titular dentro de la transacción de escritura.
    Contribuyente_纳税人 bloquear_锁定纳税人(Long id_编号) {
        return titularesRepo_纳税人仓库.bloquearParaGuardarFacturas_锁定纳税人(id_编号)
                .orElseThrow(() -> new IllegalArgumentException("Contribuyente no encontrado."));
    }

    // 导出也按相同格式核对税号 | Comparte el formato de NIF con las exportaciones.
    public static String validarNif_校验税号(String nif_税号) {
        String valor_值 = nif_税号 == null ? "" : nif_税号.trim().toUpperCase(java.util.Locale.ROOT);
        if (!PATRON_NIF_税号格式.matcher(valor_值).matches()) {
            throw new IllegalArgumentException("Formato de NIF no válido (ej: 12345678Z o B12345674).");
        }
        return valor_值;
    }

    /*
     * 保存纳税人 | Normaliza el NIF y comprueba que pertenezca a un único titular.
     *     1. 去除税号两端空格并转成大写 | Recorta el NIF y lo pasa a mayúsculas.
     *     2. 未选税制时使用一般税制 | Aplica el régimen general si no se ha indicado otro.
     *     3. 编辑时排除记录自身再判断重复 | Excluye la propia ficha al comprobar duplicados.
     */
    public Contribuyente_纳税人 guardar_保存纳税人(Contribuyente_纳税人 contribuyente_纳税人) {
        String nifNormalizado_标准税号 = validarNif_校验税号(contribuyente_纳税人.getNif());
        contribuyente_纳税人.setNif(nifNormalizado_标准税号);

        if (contribuyente_纳税人.getRegimenFiscal() == null || contribuyente_纳税人.getRegimenFiscal().isBlank()) {
            contribuyente_纳税人.setRegimenFiscal(Contribuyente_纳税人.REGIMEN_GENERAL_一般税制);
        }

        Optional<Contribuyente_纳税人> existente_已有记录 = titularesRepo_纳税人仓库.findByNif(
                nifNormalizado_标准税号);
        if (existente_已有记录.isPresent() && !existente_已有记录.get().getId().equals(contribuyente_纳税人.getId())) {
            throw new IllegalArgumentException("Ya existe un contribuyente con ese NIF.");
        }
        return titularesRepo_纳税人仓库.save(contribuyente_纳税人);
    }

    // 删除记录 | Elimina el registro identificado por su clave.
    public void eliminar_删除记录(Long id_编号) {
        titularesRepo_纳税人仓库.deleteById(id_编号);
    }
}
