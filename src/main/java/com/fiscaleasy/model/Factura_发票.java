/*
 * 发票 | Representa una factura expedida o recibida.
 *     1. 区分计税基础、税额和含税总额 | Distingue la base, la cuota y el total.
 *     2. 记录抵扣比例和确认状态 | Conserva el porcentaje y la confirmación.
 *     3. 保留导入时的来源 | Enlaza la factura con su origen.
 */

package com.fiscaleasy.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// 映射到发票表 | Esta clase representa la tabla "factura" en la base de datos.
@Entity(name = "Factura")
@Table(name = "factura")
public class Factura_发票 {

    public static final String TIPO_EXPEDIDA_开具类型 = "EXPEDIDA";
    public static final String TIPO_RECIBIDA_收到类型 = "RECIBIDA";
    public static final List<Integer> TIPOS_IVA_可用税率 = List.of(4, 10, 21);

    private static final Pattern NIF_CON_PREFIJO_ES_西班牙税号格式 = Pattern.compile(
            "ES(?:[A-Z][0-9]{7}[A-Z0-9]|[0-9]{8}[A-Z])");

    // 编号 | Clave primaria generada por la base de datos.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 纳税人 | Titular al que pertenece este registro.
    @ManyToOne
    @JoinColumn(name = "contribuyente_id", nullable = false)
    private Contribuyente_纳税人 contribuyente;

    // 类型 | Indica si la factura es de venta o de compra.
    @Column(nullable = false, length = 20)
    private String tipo; // 开出或收到的发票 | EXPEDIDA o RECIBIDA.

    // 票号 | Número del emisor, incluidos los ceros iniciales.
    @Column(nullable = false, length = 40)
    private String numero;

    // 日期 | Día utilizado para seleccionar el periodo.
    @Column(nullable = false)
    private LocalDate fecha;

    // 交易方 | Cliente de la venta o proveedor de la compra.
    @Column(nullable = false, length = 120)
    private String contraparte;

    // 计税基础 | Importe antes de sumar el IVA.
    @Column(name = "base_imponible", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseImponible;

    // 增值税率 | Porcentaje de IVA aplicado a la base.
    @Column(name = "tipo_iva", nullable = false, precision = 5, scale = 2)
    private BigDecimal tipoIva;

    // 增值税额 | Importe de IVA de la factura.
    @Column(name = "cuota_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal cuotaIva;

    // 抵扣比例 | Parte de la cuota que se propone deducir.
    @Column(name = "porcentaje_deducible", nullable = false, precision = 5, scale = 2)
    private BigDecimal porcentajeDeducible;

    // 可抵扣税额 | Importe deducible después de la confirmación.
    @Column(name = "cuota_deducible", nullable = false, precision = 12, scale = 2)
    private BigDecimal cuotaDeducible;

    // 已确认抵扣 | Indica si se ha confirmado el porcentaje, incluso cuando vale cero.
    @Column(name = "deduccion_confirmada", nullable = false)
    private boolean deduccionConfirmada;

    // 合计 | Suma de la base y la cuota de IVA.
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    // 说明 | Concepto opcional de la factura.
    @Column(length = 255)
    private String descripcion;

    // 供应商税号 | Identificador para distinguir a los proveedores con números coincidentes.
    @Column(name = "nif_proveedor", length = 20)
    private String nifProveedor;

    // 文档 | Referencia al original compartido por el lote.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "documento_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private DocumentoImportado_导入原件 documento;

    // 来源 | Fila de Excel o páginas y métodos de lectura del PDF.
    @Column(length = 2000)
    private String origen;

    // 给 JPA 留出无参构造方法 | JPA usa este constructor sin argumentos para recuperar las entidades.
    public Factura_发票() {
    }

    // 未提供抵扣比例时传入空值 | Delega la creación sin proponer un porcentaje deducible.
    public Factura_发票(Contribuyente_纳税人 contribuyente_纳税人, String tipo_类型,
                        String numero_票号, LocalDate fecha_日期,
                        String contraparte_交易方, BigDecimal baseImponible_计税基础,
                        BigDecimal tipoIva_增值税率, String descripcion_说明) {
        this(contribuyente_纳税人, tipo_类型, numero_票号, fecha_日期, contraparte_交易方,
                baseImponible_计税基础, tipoIva_增值税率, null, descripcion_说明);
    }

    // 用发票原始金额创建待计算对象 | Crea una factura con los datos previos al cálculo.
    public Factura_发票(Contribuyente_纳税人 contribuyente_纳税人, String tipo_类型,
                        String numero_票号, LocalDate fecha_日期,
                        String contraparte_交易方, BigDecimal baseImponible_计税基础, BigDecimal tipoIva_增值税率,
                        BigDecimal porcentajeDeducible_抵扣比例, String descripcion_说明) {
        this.contribuyente = contribuyente_纳税人;
        this.tipo = tipo_类型;
        this.numero = numero_票号;
        this.fecha = fecha_日期;
        this.contraparte = contraparte_交易方;
        this.baseImponible = baseImponible_计税基础;
        this.tipoIva = tipoIva_增值税率;
        this.porcentajeDeducible = porcentajeDeducible_抵扣比例;
        this.deduccionConfirmada = TIPO_RECIBIDA_收到类型.equalsIgnoreCase(tipo_类型)
                && porcentajeDeducible_抵扣比例 != null;
        this.descripcion = descripcion_说明;
    }

    // 保留属性访问方法的标准名称，便于框架按属性名取值 | Los métodos de acceso conservan los nombres de propiedad que usa el framework.
    public Long getId() {
        return id;
    }

    public void setId(Long id_编号) {
        this.id = id_编号;
    }

    public Contribuyente_纳税人 getContribuyente() {
        return contribuyente;
    }

    public void setContribuyente(Contribuyente_纳税人 contribuyente_纳税人) {
        this.contribuyente = contribuyente_纳税人;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo_类型) {
        this.tipo = tipo_类型;
    }

    public String getNumero() {
        return numero;
    }

    public void setNumero(String numero_票号) {
        this.numero = numero_票号;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha_日期) {
        this.fecha = fecha_日期;
    }

    public String getContraparte() {
        return contraparte;
    }

    public void setContraparte(String contraparte_交易方) {
        this.contraparte = contraparte_交易方;
    }

    public BigDecimal getBaseImponible() {
        return baseImponible;
    }

    public void setBaseImponible(BigDecimal baseImponible_计税基础) {
        this.baseImponible = baseImponible_计税基础;
    }

    public BigDecimal getTipoIva() {
        return tipoIva;
    }

    public void setTipoIva(BigDecimal tipoIva_增值税率) {
        this.tipoIva = tipoIva_增值税率;
    }

    public BigDecimal getCuotaIva() {
        return cuotaIva;
    }

    public void setCuotaIva(BigDecimal cuotaIva_增值税额) {
        this.cuotaIva = cuotaIva_增值税额;
    }

    public BigDecimal getPorcentajeDeducible() {
        return porcentajeDeducible;
    }

    public void setPorcentajeDeducible(BigDecimal porcentajeDeducible_抵扣比例) {
        this.porcentajeDeducible =
                porcentajeDeducible_抵扣比例;
    }

    public BigDecimal getCuotaDeducible() {
        return cuotaDeducible;
    }

    public void setCuotaDeducible(BigDecimal cuotaDeducible_可抵扣税额) {
        this.cuotaDeducible =
                cuotaDeducible_可抵扣税额;
    }

    public boolean isDeduccionConfirmada() {
        return deduccionConfirmada;
    }

    public void setDeduccionConfirmada(boolean deduccionConfirmada_已确认抵扣) {
        this.deduccionConfirmada =
                deduccionConfirmada_已确认抵扣;
    }

    // 是否为销票 | Comprueba si la factura fue emitida por el titular.
    public boolean esExpedida_是否为销票() {
        return TIPO_EXPEDIDA_开具类型.equalsIgnoreCase(tipo);
    }

    // 是否为收票 | Comprueba si la factura se recibió de un proveedor.
    public boolean esRecibida_是否为收票() {
        return TIPO_RECIBIDA_收到类型.equalsIgnoreCase(tipo);
    }

    // 检查税率 | Compara la tasa con los tipos admitidos sin depender de los decimales escritos.
    public boolean tieneIvaAdmitido_检查税率() {
        return tipoIva != null && TIPOS_IVA_可用税率.stream().anyMatch(tasa_税率 -> tipoIva.compareTo(
                BigDecimal.valueOf(tasa_税率)) == 0);
    }

    // 是否待确认 | Solo una factura recibida sin confirmar bloquea el cálculo.
    public boolean isDeduccionPendiente() {
        return esRecibida_是否为收票() && !deduccionConfirmada;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total_合计) {
        this.total = total_合计;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion_说明) {
        this.descripcion = descripcion_说明;
    }

    public String getNifProveedor() {
        return nifProveedor;
    }

    public void setNifProveedor(String nifProveedor_供应商税号) {
        this.nifProveedor = nifProveedor_供应商税号;
    }

    public DocumentoImportado_导入原件 getDocumento() {
        return documento;
    }

    public String getOrigen() {
        return origen;
    }

    // 关联原件 | Guarda la referencia al documento y la ubicación de los datos.
    public void vincularOriginal_关联原件(DocumentoImportado_导入原件 documento_文档, String origen_来源) {
        this.documento = documento_文档;
        this.origen = origen_来源;
    }

    // 统一供应商税号 | Normaliza el identificador de las facturas recibidas.
    public static String normalizarProveedor_统一供应商税号(String tipo_类型, String identificador_标识) {
        if (!TIPO_RECIBIDA_收到类型.equalsIgnoreCase(tipo_类型)
                || identificador_标识 == null || identificador_标识.isBlank()) {
            return null;
        }
        String normalizado_标准值 = identificador_标识.toUpperCase(Locale.ROOT).replaceAll("[\\s\\p{Zs}-]", "");
        if (!normalizado_标准值.matches("[A-Z0-9]{3,20}")) {
            throw new IllegalArgumentException("NIF/ID fiscal del proveedor: usa entre 3 y 20 letras o números.");
        }
        return NIF_CON_PREFIJO_ES_西班牙税号格式.matcher(normalizado_标准值).matches()
                ? normalizado_标准值.substring(2) : normalizado_标准值;
    }

    // 比较开票方 | Evita descartar un duplicado sin identificar a ambos emisores.
    public static boolean mismoEmisor_比较开票方(String primero_第一个, String segundo_第二个) {
        // 缺少任一方的税号时仍有重复的可能 | Sin identificación de una de las partes no se puede descartar el duplicado.
        return primero_第一个 == null || segundo_第二个 == null || primero_第一个.equals(segundo_第二个);
    }
}
