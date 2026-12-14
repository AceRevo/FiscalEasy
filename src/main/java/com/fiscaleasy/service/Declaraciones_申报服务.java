/*
 * 申报服务 | Calcula y revisa el borrador trimestral.
 *     1. 核对期间内的发票与抵扣 | Comprueba las facturas y sus deducciones.
 *     2. 按税率合计并保存明细 | Suma por tipo y conserva el detalle.
 *     3. 复核前对比当前数据和快照 | Compara los registros actuales con la copia antes de revisarla.
 */

package com.fiscaleasy.service;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.Declaracion_申报草稿;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.repository.ContribuyenteRepo_纳税人;
import com.fiscaleasy.repository.DeclaracionRepo_申报;
import com.fiscaleasy.repository.OriginalRepo_原件;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import com.fiscaleasy.service.iva.Preparacion_申报快照;
import com.fiscaleasy.service.iva.ResumenIva_税率汇总;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class Declaraciones_申报服务 {

    private static final BigDecimal CERO_零 = BigDecimal.ZERO.setScale(2);

    private final DeclaracionRepo_申报 borradoresRepo_申报仓库;
    private final ContribuyenteRepo_纳税人 titularesRepo_纳税人仓库;
    private final Facturas_发票服务 facturas_发票服务;
    private final OriginalRepo_原件 documentos_原件仓库;

    // 转换器 | Convierte objetos Java y texto JSON con Jackson.
    private final ObjectMapper json_转换器;

    public Declaraciones_申报服务(DeclaracionRepo_申报 borradoresRepo_申报仓库,
            ContribuyenteRepo_纳税人 titularesRepo_纳税人仓库,
            Facturas_发票服务 facturas_发票服务, OriginalRepo_原件 documentos_原件仓库,
            ObjectMapper json_转换器) {
        this.borradoresRepo_申报仓库 = borradoresRepo_申报仓库;
        this.titularesRepo_纳税人仓库 = titularesRepo_纳税人仓库;
        this.facturas_发票服务 = facturas_发票服务;
        this.documentos_原件仓库 = documentos_原件仓库;
        this.json_转换器 = json_转换器;
    }

    // 查询全部 | Devuelve los registros en el orden usado por la lista.
    public List<Declaracion_申报草稿> obtenerTodas_查询全部() {
        return borradoresRepo_申报仓库.findAllByOrderByIdDesc();
    }

    // 按纳税人查询 | Limita los resultados al titular elegido.
    public List<Declaracion_申报草稿> obtenerPorContribuyente_按纳税人查询(Long contribuyenteId_纳税人编号) {
        return borradoresRepo_申报仓库.findByContribuyenteIdOrderByEjercicioDescTrimestreDesc(
                contribuyenteId_纳税人编号);
    }

    // 按编号查询 | Devuelve un valor opcional cuando el identificador puede no existir.
    public Optional<Declaracion_申报草稿> obtenerPorId_按编号查询(Long id_编号) {
        return borradoresRepo_申报仓库.findById(id_编号);
    }

    // 按税率汇总 | Calcula las filas del trimestre sin crear otro borrador.
    public List<ResumenIva_税率汇总> obtenerDesglosePorTipoIva_按税率汇总(Long contribuyenteId_纳税人编号,
            int ejercicio_年度, int trimestre_季度) {
        buscarContribuyente_查找纳税人(contribuyenteId_纳税人编号);
        return desglosar_按税率分类(facturasValidas_核对季度发票(contribuyenteId_纳税人编号,
                ejercicio_年度, trimestre_季度));
    }

    // 核对季度发票 | Rechaza un trimestre vacío o con deducciones sin confirmar.
    private List<Factura_发票> facturasValidas_核对季度发票(Long contribuyenteId_纳税人编号,
            int ejercicio_年度, int trimestre_季度) {
        List<Factura_发票> facturas_发票列表 = facturas_发票服务.obtenerPorTrimestre_查询本季度(
                contribuyenteId_纳税人编号, ejercicio_年度, trimestre_季度);
        if (facturas_发票列表.isEmpty()) {
            throw new IllegalStateException("No hay facturas registradas para este trimestre.");
        }
        facturas_发票服务.comprobarDeduccionesConfirmadas_检查抵扣确认(facturas_发票列表);
        return facturas_发票列表;
    }

    /*
     * 按税率分类 | Acumula bases y cuotas por tipo de IVA.
     *     1. 为每种支持的税率重置小计 | Reinicia los acumuladores para cada tipo admitido.
     *     2. 销票累计税额，收票累计可抵扣额 | Suma la cuota de las ventas y la deducible de las compras.
     */
    private List<ResumenIva_税率汇总> desglosar_按税率分类(List<Factura_发票> facturas_发票列表) {
        List<ResumenIva_税率汇总> desglose_税率明细 = new ArrayList<>();

        for (int tipo_类型 : Factura_发票.TIPOS_IVA_可用税率) {
            BigDecimal tasa_税率 = BigDecimal.valueOf(tipo_类型);
            BigDecimal baseExp_销售税基 = CERO_零;
            BigDecimal ivaDev_销项税 = CERO_零;
            BigDecimal baseRec_采购税基 = CERO_零;
            BigDecimal ivaDed_可抵扣额 = CERO_零;

            for (Factura_发票 f_发票 : facturas_发票列表) {
                if (f_发票.getTipoIva().compareTo(tasa_税率) != 0) {
                    continue;
                }
                if (f_发票.esExpedida_是否为销票()) {
                    baseExp_销售税基 = baseExp_销售税基.add(f_发票.getBaseImponible());
                    ivaDev_销项税 = ivaDev_销项税.add(f_发票.getCuotaIva());
                } else if (f_发票.esRecibida_是否为收票()) {
                    baseRec_采购税基 = baseRec_采购税基.add(f_发票.getBaseImponible());
                    ivaDed_可抵扣额 = ivaDed_可抵扣额.add(f_发票.getCuotaDeducible());
                }
            }
            desglose_税率明细.add(new ResumenIva_税率汇总(tipo_类型, baseExp_销售税基,
                    ivaDev_销项税, baseRec_采购税基, ivaDed_可抵扣额));
        }
        return desglose_税率明细;
    }

    /*
     * 计算并保存 | Genera un borrador y conserva los datos usados en el cálculo.
     *     1. 锁定纳税人并校验期间发票 | Bloquea al titular y comprueba las facturas del periodo.
     *     2. 按税率合计并生成逐票明细 | Suma las cuotas por tipo y detalla cada factura.
     *     3. 把规则和明细转换为 JSON | Convierte las reglas y el detalle en JSON.
     *     4. 将汇总与快照保存在同一条草稿中 | Guarda el resumen y la copia en el mismo borrador.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Declaracion_申报草稿 calcularYGuardar_计算并保存(Long contribuyenteId_纳税人编号,
            int ejercicio_年度, int trimestre_季度) {
        Contribuyente_纳税人 contribuyente_纳税人 = bloquearContribuyente_锁定纳税人(contribuyenteId_纳税人编号);
        List<Factura_发票> facturas_发票列表 = facturasValidas_核对季度发票(contribuyenteId_纳税人编号,
                ejercicio_年度, trimestre_季度);
        for (Factura_发票 factura_发票 : facturas_发票列表) {
            if ((!factura_发票.esExpedida_是否为销票() && !factura_发票.esRecibida_是否为收票())
                    || !factura_发票.tieneIvaAdmitido_检查税率()) {
                throw new IllegalStateException("Revisa la factura " + factura_发票.getNumero()
                        + ": está fuera del alcance del borrador interno.");
            }
        }
        var totales_合计 = ResumenIva_税率汇总.totalizar_计算合计(desglosar_按税率分类(facturas_发票列表));
        Periodo_纳税期间 periodo_期间 = Periodo_纳税期间.trimestre_确定季度范围(ejercicio_年度,
                trimestre_季度);
        List<Preparacion_申报快照.Linea_发票明细> lineas_行列表 = detallar_生成逐票明细(facturas_发票列表);
        Declaracion_申报草稿 declaracion_申报记录 = new Declaracion_申报草稿(contribuyente_纳税人,
                ejercicio_年度, trimestre_季度, Declaracion_申报草稿.MODELO_303_表单编号,
                totales_合计.devengado(), totales_合计.deducible(), totales_合计.resultado_计算税额差(),
                Declaracion_申报草稿.ESTADO_BORRADOR_草稿状态, Periodo_纳税期间.hoy_获取当地日期());
        Preparacion_申报快照 preparacion_申报快照 = new Preparacion_申报快照(contribuyente_纳税人.getNombre(),
                contribuyente_纳税人.getNif(),
                periodo_期间.inicio(), periodo_期间.fin(), Preparacion_申报快照.REGLA_VIGENTE_现行规则, lineas_行列表,
                Preparacion_申报快照.comprobar_收集核对提示(lineas_行列表, totales_合计.resultado_计算税额差()));
        try {
            // 保存当时的输入，让历史草稿可以独立复核 | Conserva los datos de entonces para poder revisar el cálculo más adelante.
            declaracion_申报记录.setPreparacion(json_转换器.writeValueAsString(preparacion_申报快照));
        } catch (JsonProcessingException ex_异常) {
            throw new IllegalStateException("No se pudo guardar el detalle del borrador.", ex_异常);
        }
        return borradoresRepo_申报仓库.save(declaracion_申报记录);
    }

    /*
     * 生成逐票明细 | Ordena las facturas y enlaza los metadatos de sus originales.
     *     1. 收集不重复的原件编号 | Reúne los identificadores de documento sin repetirlos.
     *     2. 一次查询取回原件元数据 | Carga sus metadatos en una consulta.
     *     3. 按日期和编号稳定排序 | Ordena por fecha y por identificador para poder comparar.
     */
    private List<Preparacion_申报快照.Linea_发票明细> detallar_生成逐票明细(List<Factura_发票> facturas_发票列表) {
        List<Long> ids_编号列表 = facturas_发票列表.stream().filter(factura_发票 -> factura_发票.getDocumento() != null)
                .map(factura_发票 -> factura_发票.getDocumento().getId()).distinct().toList();
        Map<Long, OriginalRepo_原件.Metadatos_原件元数据> originales_原件索引 =
                ids_编号列表.isEmpty() ? Map.of()
                : documentos_原件仓库.buscarMetadatos_查询原件摘要(ids_编号列表).stream().collect(Collectors.toMap(
                        OriginalRepo_原件.Metadatos_原件元数据::getId, Function.identity()));
        return facturas_发票列表.stream().sorted(Comparator.comparing(Factura_发票::getFecha)
                .thenComparing(Factura_发票::getId))
                .map(factura_发票 -> Preparacion_申报快照.Linea_发票明细.de_生成明细行(factura_发票,
                        factura_发票.getDocumento() == null ? null
                        : originales_原件索引.get(factura_发票.getDocumento().getId())))
                .toList();
    }

    // 获取申报快照 | Recupera la copia guardada e indica si ha cambiado la información.
    @Transactional(readOnly = true)
    public Preparacion_申报快照.Guardada_历史快照 obtenerPreparacion_获取申报快照(Long id_编号) {
        Declaracion_申报草稿 borrador_草稿 = buscarBorrador_查找草稿(id_编号);
        Preparacion_申报快照 datos_快照数据 = leerPreparacion_解析申报快照(borrador_草稿);
        return new Preparacion_申报快照.Guardada_历史快照(borrador_草稿, datos_快照数据,
                desactualizada_判断数据变动(borrador_草稿, datos_快照数据));
    }

    /*
     * 解析申报快照 | Distingue un borrador antiguo de una copia dañada o incompleta.
     *     1. 区分没有快照的旧记录 | Detecta los borradores antiguos sin detalle.
     *     2. 解析 JSON 后再校验内部字段 | Comprueba los campos internos después de leer el JSON.
     */
    private Preparacion_申报快照 leerPreparacion_解析申报快照(Declaracion_申报草稿 borrador_草稿) {
        if (borrador_草稿.getPreparacion() == null) {
            throw new IllegalStateException(
                    "Este borrador anterior no tiene detalle guardado. Calcula un nuevo borrador.");
        }
        try {
            Preparacion_申报快照 datos_快照数据 = json_转换器.readValue(borrador_草稿.getPreparacion(),
                    Preparacion_申报快照.class);
            // 语法正确的空对象也可能缺字段 | Un objeto JSON válido puede carecer de campos obligatorios.
            if (datos_快照数据 == null || !datos_快照数据.completa_检查快照完整性()) {
                throw new IllegalStateException("El detalle del borrador está incompleto. Calcula un nuevo borrador.");
            }
            return datos_快照数据;
        } catch (JsonProcessingException ex_异常) {
            throw new IllegalStateException("No se pudo leer el detalle del borrador.", ex_异常);
        }
    }

    // 判断数据变动 | Compara reglas, titular y facturas aunque el importe final coincida.
    private boolean desactualizada_判断数据变动(Declaracion_申报草稿 borrador_草稿,
            Preparacion_申报快照 datos_快照数据) {
        Contribuyente_纳税人 titular_纳税人 = borrador_草稿.getContribuyente();
        List<Factura_发票> actuales_当前记录 = facturas_发票服务.obtenerPorTrimestre_查询本季度(
                titular_纳税人.getId(), borrador_草稿.getEjercicio(), borrador_草稿.getTrimestre());
        // 只比较合计会漏掉金额相同的替换发票 | Comparar solo el total ocultaría una sustitución de igual importe.
        return !datos_快照数据.regla().equals(Preparacion_申报快照.REGLA_VIGENTE_现行规则)
                || !datos_快照数据.titular().equals(titular_纳税人.getNombre())
                        || !datos_快照数据.nif().equals(titular_纳税人.getNif())
                || !datos_快照数据.facturas().equals(detallar_生成逐票明细(actuales_当前记录));
    }

    // 查找纳税人 | Exige un titular válido antes de consultar el desglose.
    private Contribuyente_纳税人 buscarContribuyente_查找纳税人(Long contribuyenteId_纳税人编号) {
        return titularesRepo_纳税人仓库.findById(contribuyenteId_纳税人编号)
                .orElseThrow(() -> new IllegalArgumentException("Contribuyente no encontrado."));
    }

    // 锁定纳税人 | Coordina el cálculo con las escrituras del mismo titular.
    private Contribuyente_纳税人 bloquearContribuyente_锁定纳税人(Long contribuyenteId_纳税人编号) {
        return titularesRepo_纳税人仓库.bloquearParaGuardarFacturas_锁定纳税人(contribuyenteId_纳税人编号)
                .orElseThrow(() -> new IllegalArgumentException("Contribuyente no encontrado."));
    }

    // 查找草稿 | Informa si la declaración solicitada ya no existe.
    private Declaracion_申报草稿 buscarBorrador_查找草稿(Long id_编号) {
        return borradoresRepo_申报仓库.findById(id_编号)
                .orElseThrow(() -> new IllegalArgumentException("Borrador no encontrado."));
    }

    /*
     * 标为已复核 | Marca el borrador como revisado solo si sigue vigente.
     *     1. 在锁内重新比较历史数据和当前发票 | Vuelve a comparar los datos históricos y actuales bajo bloqueo.
     *     2. 数据未变时才保存复核状态 | Guarda la revisión solo si los datos siguen vigentes.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void marcarRevisada_标为已复核(Long id_编号) {
        Declaracion_申报草稿 declaracion_申报记录 = buscarBorrador_查找草稿(id_编号);
        bloquearContribuyente_锁定纳税人(declaracion_申报记录.getContribuyente().getId());
        if (desactualizada_判断数据变动(declaracion_申报记录, leerPreparacion_解析申报快照(declaracion_申报记录))) {
            throw new IllegalStateException("Los datos del borrador han cambiado. Calcula un nuevo borrador.");
        }
        declaracion_申报记录.setEstado(Declaracion_申报草稿.ESTADO_REVISADA_已复核状态);
        borradoresRepo_申报仓库.save(declaracion_申报记录);
    }

    // 删除记录 | Elimina el registro identificado por su clave.
    public void eliminar_删除记录(Long id_编号) {
        borradoresRepo_申报仓库.deleteById(id_编号);
    }
}
