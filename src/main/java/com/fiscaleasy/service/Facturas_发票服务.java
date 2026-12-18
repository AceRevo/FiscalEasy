/*
 * 发票服务 | Aplica las reglas de facturación.
 *     1. 按期间和纳税人查询 | Filtra por periodo y titular.
 *     2. 校验字段并计算金额 | Valida los campos y calcula los importes.
 *     3. 在同一事务中查重和保存 | Comprueba duplicados y guarda en la misma transacción.
 */

package com.fiscaleasy.service;

import com.fiscaleasy.model.Contribuyente_纳税人;
import com.fiscaleasy.model.DocumentoImportado_导入原件;
import com.fiscaleasy.model.Factura_发票;
import com.fiscaleasy.repository.FacturaRepo_发票;
import com.fiscaleasy.repository.OriginalRepo_原件;
import com.fiscaleasy.service.iva.DeduccionPendiente_抵扣待确认;
import com.fiscaleasy.service.iva.Periodo_纳税期间;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class Facturas_发票服务 {

    private static final BigDecimal CIEN_百分基数 = new BigDecimal("100");
    private static final BigDecimal CERO_零 = new BigDecimal("0.00");
    private static final BigDecimal MAXIMO_IMPORTE_金额上限 = new BigDecimal("9999999999.99");

    private final FacturaRepo_发票 facturasRepo_发票仓库;
    private final OriginalRepo_原件 documentos_原件仓库;
    private final Contribuyentes_纳税人服务 contribuyentes_纳税人服务;

    public Facturas_发票服务(FacturaRepo_发票 facturasRepo_发票仓库, OriginalRepo_原件 documentos_原件仓库,
            Contribuyentes_纳税人服务 contribuyentes_纳税人服务) {
        this.documentos_原件仓库 = documentos_原件仓库;
        this.facturasRepo_发票仓库 = facturasRepo_发票仓库;
        this.contribuyentes_纳税人服务 = contribuyentes_纳税人服务;
    }

    // 查询全部 | Devuelve los registros en el orden usado por la lista.
    public List<Factura_发票> obtenerTodas_查询全部() {
        return filtrar_按条件筛选(null, null, null);
    }

    // 按纳税人查询 | Limita los resultados al titular elegido.
    public List<Factura_发票> obtenerPorContribuyente_按纳税人查询(Long contribuyenteId_纳税人编号) {
        return contribuyenteId_纳税人编号 == null ? List.of() : filtrar_按条件筛选(contribuyenteId_纳税人编号, null, null);
    }

    // 按条件筛选 | Elige la consulta según el titular y las fechas disponibles.
    public List<Factura_发票> filtrar_按条件筛选(Long contribuyenteId_纳税人编号,
            Integer ejercicio_年度, Integer trimestre_季度) {
        if (ejercicio_年度 == null && trimestre_季度 == null) {
            return facturasRepo_发票仓库.listar_筛选发票(contribuyenteId_纳税人编号, null, null);
        }
        int ano_年份 = ejercicio_年度 != null ? ejercicio_年度 : Periodo_纳税期间.hoy_获取当地日期().getYear();
        Periodo_纳税期间 periodo_期间 = trimestre_季度 == null
                ? Periodo_纳税期间.ejercicio_确定年度范围(ano_年份)
                : Periodo_纳税期间.trimestre_确定季度范围(ano_年份, trimestre_季度);
        return facturasRepo_发票仓库.listar_筛选发票(contribuyenteId_纳税人编号, periodo_期间.inicio(), periodo_期间.fin());
    }

    // 查询本季度 | Incluye la primera y la última fecha del trimestre.
    public List<Factura_发票> obtenerPorTrimestre_查询本季度(Long contribuyenteId_纳税人编号,
            int ejercicio_年度, int trimestre_季度) {
        Periodo_纳税期间 periodo_期间 = Periodo_纳税期间.trimestre_确定季度范围(ejercicio_年度,
                trimestre_季度);
        return facturasRepo_发票仓库.periodo_按期间查询(
                contribuyenteId_纳税人编号, periodo_期间.inicio(), periodo_期间.fin());
    }

    // 查询年内累计 | Acumula desde el primer día del año hasta el cierre del trimestre.
    public List<Factura_发票> obtenerAcumuladasHastaTrimestre_查询年内累计(Long contribuyenteId_纳税人编号,
            int ejercicio_年度, int trimestre_季度) {
        Periodo_纳税期间 periodo_期间 = Periodo_纳税期间.trimestre_确定季度范围(ejercicio_年度,
                trimestre_季度);
        return facturasRepo_发票仓库.periodo_按期间查询(
                contribuyenteId_纳税人编号, LocalDate.of(ejercicio_年度, 1, 1), periodo_期间.fin());
    }

    // ┌─ D09b · 找出待确认的发票 | Localizar las compras pendientes ───────────────┐
    // 检查抵扣确认 | Reúne las facturas pendientes para que el usuario pueda revisarlas.
    public void comprobarDeduccionesConfirmadas_检查抵扣确认(List<Factura_发票> facturas_发票列表) {
        var pendientes_待确认列表 = facturas_发票列表.stream().filter(Factura_发票::isDeduccionPendiente)
                .map(f_发票 -> new DeduccionPendiente_抵扣待确认.FacturaPendiente_待确认发票(
                        f_发票.getId(), f_发票.getNumero())).toList();
        if (!pendientes_待确认列表.isEmpty()) {
            throw new DeduccionPendiente_抵扣待确认(pendientes_待确认列表);
        }
    }
    // └─ D09b · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 按编号查询 | Devuelve un valor opcional cuando el identificador puede no existir.
    public Optional<Factura_发票> obtenerPorId_按编号查询(Long id_编号) {
        return facturasRepo_发票仓库.findById(id_编号);
    }

    // 来源页与下载共用查询 | La vista de origen y su descarga comparten esta consulta.
    public Factura_发票 facturaConOriginal_查找带原件的发票(Long id) {
        return facturasRepo_发票仓库.findWithDocumentoById(id).filter(f -> f.getDocumento() != null)
                .orElseThrow(() -> new NoSuchElementException("Documento no encontrado."));
    }

    public DocumentoImportado_导入原件 documento_查询原件(Long id) {
        return documentos_原件仓库.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Documento no encontrado."));
    }

    /*
     * 保存发票 | Conserva el origen de una factura importada al editarla.
     *     1. 保存前锁定所属纳税人 | Bloquea al titular antes del guardado.
     *     2. 编辑导入发票时保留原件和来源 | Conserva el documento y el origen al editar una importación.
     *     3. 复用批量保存的校验与查重步骤 | Comparte la validación y el control de duplicados con los lotes.
     */
    @Transactional
    public Factura_发票 guardar_保存发票(Factura_发票 factura_发票) {
        return guardar_保存发票(factura_发票.getContribuyente().getId(), factura_发票);
    }

    // ┌─ A01c · 保存时锁定纳税人 | Bloquear al titular al guardar ─────────────────┐
    @Transactional
    public Factura_发票 guardar_保存发票(Long titularId_纳税人编号, Factura_发票 factura_发票) {
        factura_发票.setContribuyente(contribuyentes_纳税人服务.bloquear_锁定纳税人(titularId_纳税人编号));
        if (factura_发票.getId() != null) {
            Factura_发票 anterior_原记录 = facturasRepo_发票仓库.findById(factura_发票.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Factura no encontrada."));
            if (anterior_原记录.getDocumento() != null
                    && !anterior_原记录.getContribuyente().getId().equals(titularId_纳税人编号)) {
                throw new IllegalArgumentException(
                        "La factura importada debe conservar el contribuyente de su original.");
            }
            // 编辑时只补回未提交的值，抵扣仍需主动确认 | Conserva los datos omitidos sin confirmar la deducción.
            if (factura_发票.getNifProveedor() == null) {
                factura_发票.setNifProveedor(anterior_原记录.getNifProveedor());
            }
            if (factura_发票.getPorcentajeDeducible() == null && !factura_发票.isDeduccionConfirmada()) {
                factura_发票.setPorcentajeDeducible(anterior_原记录.getPorcentajeDeducible());
            }
            factura_发票.vincularOriginal_关联原件(anterior_原记录.getDocumento(), anterior_原记录.getOrigen());
        }
        return guardarConTitularBloqueado_锁内查重保存(factura_发票);
    }
    // └─ A01c · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 批量保存 | Guarda todas las facturas del lote en una transacción.
    @Transactional
    public void guardarLote_批量保存(Long contribuyenteId_纳税人编号, List<Factura_发票> facturas_发票列表) {
        Contribuyente_纳税人 titular_纳税人 = contribuyentes_纳税人服务.bloquear_锁定纳税人(contribuyenteId_纳税人编号);
        for (Factura_发票 factura_发票 : facturas_发票列表) {
            factura_发票.setContribuyente(titular_纳税人);
            guardarConTitularBloqueado_锁内查重保存(factura_发票);
        }
    }

    // ┌─ A01d · 查重后写入数据库 | Guardar tras comprobar duplicados ──────────────┐
    // 锁内查重保存 | Comprueba la identidad de la factura antes de escribir en la base.
    private Factura_发票 guardarConTitularBloqueado_锁内查重保存(Factura_发票 factura_发票) {
        prepararParaGuardar_校验并计算(factura_发票);
        if (estaDuplicada_判断是否重复(factura_发票.getContribuyente().getId(), factura_发票)) {
            throw new IllegalArgumentException("Ya existe una factura " + factura_发票.getTipo()
                    + " con el número " + factura_发票.getNumero() + " para este contribuyente.");
        }
        return facturasRepo_发票仓库.save(factura_发票);
    }
    // └─ A01d · 结束 Fin ──────────────────────────────────────────────────────────┘

    // ┌─ A03 · 共用校验与计算规则 | Compartir la validación y el cálculo ──────────┐
    /*
     * 校验并计算 | Valida y calcula importes en memoria sin llamar al repositorio.
     *     1. 校验必要字段和金额 | Comprueba los campos obligatorios y los importes.
     *     2. 确定抵扣比例，再计算税额 | Resuelve el porcentaje de deducción y calcula las cuotas.
     *     3. 统一票号和供应商标识 | Normaliza el número y la identificación del proveedor.
     */
    public void prepararParaGuardar_校验并计算(Factura_发票 factura_发票) {
        String numeroLimpio_整理后票号 = validarDatosBasicos_校验基本字段(factura_发票);
        BigDecimal porcentajeDeducible_抵扣比例 = resolverPorcentajeDeducible_确定抵扣比例(factura_发票);
        calcularImportes_计算发票金额(factura_发票, porcentajeDeducible_抵扣比例);
        factura_发票.setNumero(numeroLimpio_整理后票号);
        factura_发票.setNifProveedor(Contribuyentes_纳税人服务.validarProveedor_校验供应商(
                factura_发票.getTipo(), factura_发票.getNifProveedor()));
    }
    // └─ A03 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // 判断是否重复 | Comprueba si ya existe otra factura del mismo emisor con ese número.
    public boolean estaDuplicada_判断是否重复(Long contribuyenteId_纳税人编号, Factura_发票 factura_发票) {
        // 先按号码筛选，再排除自己并对照开票方 | Filtra por número, excluye la propia factura y compara el emisor.
        return facturasRepo_发票仓库.buscarCoincidencias_按票号查重(
                contribuyenteId_纳税人编号, factura_发票.getTipo(), factura_发票.getNumero()).stream()
                .anyMatch(otra_另一项 -> !otra_另一项.getId().equals(factura_发票.getId())
                        && Factura_发票.mismoEmisor_比较开票方(otra_另一项.getNifProveedor(),
                                factura_发票.getNifProveedor()));
    }

    // 删除发票 | Coordina la baja con las demás escrituras del titular.
    @Transactional
    public void eliminar_删除发票(Long id_编号) {
        facturasRepo_发票仓库.findById(id_编号).ifPresent(factura_发票 -> {
            contribuyentes_纳税人服务.bloquear_锁定纳税人(factura_发票.getContribuyente().getId());
            facturasRepo_发票仓库.delete(factura_发票);
        });
    }

    // ┌─ E01 · 拦截无效字段和税率 | Rechazar datos y tipos no válidos ─────────────┐
    // 校验基本字段 | Verifica el tipo, la identificación, la fecha, la contraparte y los importes.
    private String validarDatosBasicos_校验基本字段(Factura_发票 factura_发票) {
        if (!Factura_发票.TIPO_EXPEDIDA_开具类型.equals(factura_发票.getTipo())
                && !Factura_发票.TIPO_RECIBIDA_收到类型.equals(factura_发票.getTipo())) {
            throw new IllegalArgumentException("El tipo debe ser EXPEDIDA o RECIBIDA.");
        }
        if (factura_发票.getNumero() == null || factura_发票.getNumero().isBlank()
                || factura_发票.getNumero().length() > 40) {
            throw new IllegalArgumentException("Indica un número de factura de hasta 40 caracteres.");
        }
        if (factura_发票.getFecha() == null) {
            throw new IllegalArgumentException("La fecha es obligatoria.");
        }
        String contraparte_交易方 = factura_发票.getContraparte();
        if (contraparte_交易方 == null || contraparte_交易方.isBlank() || contraparte_交易方.length() > 120) {
            throw new IllegalArgumentException("Indica un cliente o proveedor de hasta 120 caracteres.");
        }
        if (factura_发票.getBaseImponible() == null || factura_发票.getBaseImponible().signum() <= 0) {
            throw new IllegalArgumentException("La base imponible debe ser mayor que cero.");
        }
        if (!factura_发票.tieneIvaAdmitido_检查税率()) {
            throw new IllegalArgumentException("El tipo de IVA debe ser 4%, 10% o 21%.");
        }
        return factura_发票.getNumero().trim();
    }
    // └─ E01 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // ┌─ D12 · 逐票算税并舍入 | Calcular y redondear cada cuota ───────────────────┐
    /*
     * 计算发票金额 | Redondea la cuota de cada factura antes de calcular la deducción.
     *     1. 将计税基础和税率保留两位小数 | Ajusta la base y el tipo a dos decimales.
     *     2. 税额等于计税基础乘税率再除以一百 | Multiplica la base por el tipo y divide entre cien.
     *     3. 未确认的收票暂不计入可抵扣额 | Asigna cero a la cuota deducible pendiente de confirmación.
     */
    private void calcularImportes_计算发票金额(Factura_发票 factura_发票, BigDecimal porcentajeDeducible_抵扣比例) {
        BigDecimal base_计税基础 = factura_发票.getBaseImponible().setScale(2, RoundingMode.HALF_UP);
        BigDecimal tipoIva_增值税率 = factura_发票.getTipoIva().setScale(2, RoundingMode.HALF_UP);
        BigDecimal cuota_税额 = base_计税基础.multiply(tipoIva_增值税率).divide(CIEN_百分基数, 2, RoundingMode.HALF_UP);
        BigDecimal total_合计 = base_计税基础.add(cuota_税额);
        if (base_计税基础.signum() <= 0 || total_合计.compareTo(MAXIMO_IMPORTE_金额上限) > 0) {
            throw new IllegalArgumentException("La base o el total de la factura está fuera del rango admitido.");
        }

        // 待确认时暂记零，不能据此推断用户已选择零抵扣 | Un importe provisional de cero no equivale a confirmar una deducción del cero por ciento.
        BigDecimal cuotaDeducible_可抵扣税额 = factura_发票.isDeduccionPendiente() ? CERO_零
                : cuota_税额.multiply(porcentajeDeducible_抵扣比例).divide(CIEN_百分基数, 2, RoundingMode.HALF_UP);

        factura_发票.setBaseImponible(base_计税基础);
        factura_发票.setTipoIva(tipoIva_增值税率);
        factura_发票.setCuotaIva(cuota_税额);
        factura_发票.setPorcentajeDeducible(porcentajeDeducible_抵扣比例);
        factura_发票.setCuotaDeducible(cuotaDeducible_可抵扣税额);
        if (factura_发票.esExpedida_是否为销票()) {
            factura_发票.setDeduccionConfirmada(false);
        }
        factura_发票.setTotal(total_合计);
    }
    // └─ D12 · 结束 Fin ───────────────────────────────────────────────────────────┘

    // ┌─ D10b · 区分空值和零 | Distinguir un dato vacío de un cero ────────────────┐
    /*
     * 确定抵扣比例 | Distingue la ausencia de porcentaje de una deducción confirmada del cero por ciento.
     *     1. 销票不产生进项抵扣 | Las ventas no generan una deducción de compras.
     *     2. 区分未填写、明确为零和已确认 | Distingue la ausencia de dato, el cero y la confirmación.
     *     3. 检查比例在零到一百之间 | Comprueba que el porcentaje esté entre cero y cien.
     */
    private BigDecimal resolverPorcentajeDeducible_确定抵扣比例(Factura_发票 factura_发票) {
        if (factura_发票.esExpedida_是否为销票()) {
            return CERO_零;
        }
        BigDecimal porcentaje_百分比 = factura_发票.getPorcentajeDeducible();
        if (porcentaje_百分比 == null) {
            if (factura_发票.isDeduccionConfirmada()) {
                throw new IllegalArgumentException("Indica el porcentaje deducible que quieres confirmar.");
            }
            return CERO_零;
        }
        if (porcentaje_百分比.signum() < 0 || porcentaje_百分比.compareTo(CIEN_百分基数) > 0) {
            throw new IllegalArgumentException("El porcentaje deducible debe estar entre 0% y 100%.");
        }
        return porcentaje_百分比.setScale(2, RoundingMode.HALF_UP);
    }
    // └─ D10b · 结束 Fin ──────────────────────────────────────────────────────────┘
}
