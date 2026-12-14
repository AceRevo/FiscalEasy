/*
 * 申报草稿 | Representa una declaración trimestral.
 *     1. 记录期间、税额和复核状态 | Conserva el periodo, las cuotas y el estado.
 *     2. 保留计算时的明细 JSON | Guarda el detalle JSON del momento del cálculo.
 */

package com.fiscaleasy.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

// 映射到申报表 | Esta clase representa la tabla "declaracion" en la base de datos.
@Entity(name = "Declaracion")
@Table(name = "declaracion")
public class Declaracion_申报草稿 {

    public static final String MODELO_303_表单编号 = "303";
    public static final String ESTADO_BORRADOR_草稿状态 = "BORRADOR";
    public static final String ESTADO_REVISADA_已复核状态 = "REVISADA";

    // 编号 | Clave primaria generada por la base de datos.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 纳税人 | Titular al que pertenece este registro.
    @ManyToOne
    @JoinColumn(name = "contribuyente_id", nullable = false)
    private Contribuyente_纳税人 contribuyente;

    // 年度 | Año al que corresponde la declaración.
    @Column(nullable = false)
    private Integer ejercicio;

    // 季度 | Trimestre del ejercicio, del uno al cuatro.
    @Column(nullable = false)
    private Integer trimestre;

    // 表单型号 | Modelo asociado al borrador interno.
    @Column(nullable = false, length = 10)
    private String modelo = MODELO_303_表单编号;

    // 销项税 | Suma del IVA de las ventas.
    @Column(name = "iva_devengado", nullable = false, precision = 12, scale = 2)
    private BigDecimal ivaDevengado;

    // 可抵扣额 | Suma de las cuotas que se pueden deducir.
    @Column(name = "iva_deducible", nullable = false, precision = 12, scale = 2)
    private BigDecimal ivaDeducible;

    // 结果 | Diferencia entre las cuotas devengadas y deducibles.
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal resultado;

    // 状态 | Indica si el borrador se ha revisado.
    @Column(nullable = false, length = 20)
    private String estado; // 草稿或已复核 | BORRADOR o REVISADA.

    // 创建日期 | Día en que se guardó el cálculo.
    @Column(name = "fecha_creacion", nullable = false)
    private LocalDate fechaCreacion;

    // 申报快照 | Copia JSON del detalle disponible al calcular.
    @Lob
    @Column(name = "preparacion", columnDefinition = "LONGTEXT")
    private String preparacion;

    // 给 JPA 留出无参构造方法 | JPA usa este constructor sin argumentos para recuperar las entidades.
    public Declaracion_申报草稿() {
    }

    // 保存本次计算的期间、汇总和状态 | Recoge el periodo, los totales y el estado del cálculo.
    public Declaracion_申报草稿(Contribuyente_纳税人 contribuyente_纳税人, Integer ejercicio_年度,
                                Integer trimestre_季度, String modelo_表单型号,
                                BigDecimal ivaDevengado_销项税, BigDecimal ivaDeducible_可抵扣额, BigDecimal resultado_结果,
                                String estado_状态, LocalDate fechaCreacion_创建日期) {
        this.contribuyente = contribuyente_纳税人;
        this.ejercicio = ejercicio_年度;
        this.trimestre = trimestre_季度;
        this.modelo = modelo_表单型号;
        this.ivaDevengado = ivaDevengado_销项税;
        this.ivaDeducible = ivaDeducible_可抵扣额;
        this.resultado = resultado_结果;
        this.estado = estado_状态;
        this.fechaCreacion = fechaCreacion_创建日期;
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

    public Integer getEjercicio() {
        return ejercicio;
    }

    public void setEjercicio(Integer ejercicio_年度) {
        this.ejercicio = ejercicio_年度;
    }

    public Integer getTrimestre() {
        return trimestre;
    }

    public void setTrimestre(Integer trimestre_季度) {
        this.trimestre = trimestre_季度;
    }

    public String getModelo() {
        return modelo;
    }

    public void setModelo(String modelo_表单型号) {
        this.modelo = modelo_表单型号;
    }

    public BigDecimal getIvaDevengado() {
        return ivaDevengado;
    }

    public void setIvaDevengado(BigDecimal ivaDevengado_销项税) {
        this.ivaDevengado = ivaDevengado_销项税;
    }

    public BigDecimal getIvaDeducible() {
        return ivaDeducible;
    }

    public void setIvaDeducible(BigDecimal ivaDeducible_可抵扣额) {
        this.ivaDeducible = ivaDeducible_可抵扣额;
    }

    public BigDecimal getResultado() {
        return resultado;
    }

    public void setResultado(BigDecimal resultado_结果) {
        this.resultado = resultado_结果;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado_状态) {
        this.estado = estado_状态;
    }

    public LocalDate getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(LocalDate fechaCreacion_创建日期) {
        this.fechaCreacion = fechaCreacion_创建日期;
    }

    public String getPreparacion() {
        return preparacion;
    }

    public void setPreparacion(String preparacion_申报快照) {
        this.preparacion = preparacion_申报快照;
    }
}
