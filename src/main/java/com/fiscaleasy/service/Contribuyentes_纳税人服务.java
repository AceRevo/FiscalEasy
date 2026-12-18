/*
 * 纳税人服务 | Aplica las reglas de alta y edición.
 *     1. 统一并校验税号 | Normaliza y valida el NIF.
 *     2. 避免不同纳税人共用同一税号 | Evita asignar el mismo NIF a dos titulares.
 */

package com.fiscaleasy.service;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.repository.ContribuyenteRepo_纳税人;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class Contribuyentes_纳税人服务 {

    private static final Pattern PATRON_NIF_税号格式 = Pattern.compile(
            "^[0-9XYZ][0-9]{7}[A-Z]$|^[ABCDEFGHJNPQRSUVW][0-9]{7}[0-9A-Z]$");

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

    // ┌─ D01 · 校验税号末位 | Verificar el carácter de control del NIF ────────────┐
    // 登记和导出使用相同校验 | Valida el formato y el control tanto en el alta como al exportar.
    public static String validarNif_校验税号(String nif_税号) {
        String valor_值 = nif_税号 == null ? "" : nif_税号.trim().toUpperCase(java.util.Locale.ROOT);
        if (!PATRON_NIF_税号格式.matcher(valor_值).matches()) {
            throw new IllegalArgumentException("Formato de NIF no válido (ej: 12345678Z o B12345674).");
        }
        if (valor_值.charAt(8) != control_计算校验字符(valor_值)) {
            throw new IllegalArgumentException("El carácter de control del NIF no es válido.");
        }
        return valor_值;
    }

    private static char control_计算校验字符(String nif) {
        char inicial_首位 = nif.charAt(0);
        int prefijo_前缀 = "XYZ".indexOf(inicial_首位);
        // NIE 的 X、Y、Z 对应 0、1、2，再按 DNI 取余 | Sustituye el prefijo del NIE y aplica el módulo 23.
        if (Character.isDigit(inicial_首位) || prefijo_前缀 >= 0) {
            String numero_号码 = prefijo_前缀 < 0 ? nif.substring(0, 8) : prefijo_前缀 + nif.substring(1, 8);
            return "TRWAGMYFPDXBNJZSQVHLCKE".charAt(Integer.parseInt(numero_号码) % 23);
        }
        // 机构税号的奇数位乘二后按位求和 | Duplica los dígitos impares y suma sus cifras.
        int suma_合计 = 0;
        for (int i = 1; i <= 7; i++) {
            int cifra_数字 = nif.charAt(i) - '0';
            if (i % 2 == 1) cifra_数字 *= 2;
            suma_合计 += cifra_数字 / 10 + cifra_数字 % 10;
        }
        int control_校验位 = (10 - suma_合计 % 10) % 10;
        return ("NPQRSW".indexOf(inicial_首位) >= 0 ? "JABCDEFGHI" : "0123456789").charAt(control_校验位);
    }
    // └─ D01 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 外国供应商保留原有标识规则 | Solo se aplica el control español a identificadores con forma de NIF.
    public static String validarProveedor_校验供应商(String tipo, String identificador) {
        String nif = Factura_发票.normalizarProveedor_统一供应商税号(tipo, identificador);
        if (nif != null && (PATRON_NIF_税号格式.matcher(nif).matches() || nif.startsWith("ES"))) {
            return validarNif_校验税号(nif);
        }
        return nif;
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
