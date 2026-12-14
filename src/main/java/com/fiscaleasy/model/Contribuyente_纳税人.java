/*
 * 纳税人 | Representa al titular de los registros.
 *     1. 保存税号、名称和经营信息 | Guarda el NIF, el nombre y la actividad.
 *     2. 关联该纳税人的发票和申报 | Relaciona sus facturas y declaraciones.
 */

package com.fiscaleasy.model;

import jakarta.persistence.*;

import java.util.List;

// 映射到纳税人表 | Esta clase representa la tabla "contribuyente" en la base de datos.
@Entity(name = "Contribuyente")
@Table(name = "contribuyente")
public class Contribuyente_纳税人 {

    public static final String REGIMEN_GENERAL_一般税制 = "Régimen general";

    // 编号 | Clave primaria generada por la base de datos.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 税号 | Identificador fiscal del titular.
    @Column(nullable = false, unique = true, length = 20)
    private String nif;

    // 名称 | Nombre que se muestra en pantalla.
    @Column(nullable = false, length = 120)
    private String nombre;

    // 经营活动 | Actividad económica del titular.
    @Column(nullable = false, length = 120)
    private String actividad;

    // 税制 | Régimen fiscal aplicado al titular.
    @Column(name = "regimen_fiscal", nullable = false, length = 60)
    private String regimenFiscal = REGIMEN_GENERAL_一般税制;

    // 邮箱 | Correo electrónico de contacto.
    @Column(length = 120)
    private String email;

    // 一个纳税人可以有多张发票 | Relación 1:N -> Un Contribuyente tiene muchas Facturas.
    @OneToMany(mappedBy = "contribuyente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Factura_发票> facturas;

    // 一个纳税人可以有多次申报 | Relación 1:N -> Un Contribuyente tiene muchas Declaraciones.
    @OneToMany(mappedBy = "contribuyente", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Declaracion_申报草稿> declaraciones;

    // 给 JPA 留出无参构造方法 | JPA usa este constructor sin argumentos para recuperar las entidades.
    public Contribuyente_纳税人() {
    }

    // 未指定税制时使用一般税制 | Aplica el régimen general si no se ha indicado otro.
    public Contribuyente_纳税人(String nif_税号, String nombre_名称, String actividad_经营活动, String email_邮箱) {
        this(nif_税号, nombre_名称, actividad_经营活动, REGIMEN_GENERAL_一般税制, email_邮箱);
    }

    // 用表单资料创建纳税人 | Construye la ficha con los datos del titular.
    public Contribuyente_纳税人(String nif_税号, String nombre_名称, String actividad_经营活动,
                                String regimenFiscal_税制, String email_邮箱) {
        this.nif = nif_税号;
        this.nombre = nombre_名称;
        this.actividad = actividad_经营活动;
        this.regimenFiscal = regimenFiscal_税制;
        this.email = email_邮箱;
    }

    // 保留属性访问方法的标准名称，便于框架按属性名取值 | Los métodos de acceso conservan los nombres de propiedad que usa el framework.
    public Long getId() {
        return id;
    }

    public void setId(Long id_编号) {
        this.id = id_编号;
    }

    public String getNif() {
        return nif;
    }

    public void setNif(String nif_税号) {
        this.nif = nif_税号;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre_名称) {
        this.nombre = nombre_名称;
    }

    public String getActividad() {
        return actividad;
    }

    public void setActividad(String actividad_经营活动) {
        this.actividad = actividad_经营活动;
    }

    public String getRegimenFiscal() {
        return regimenFiscal;
    }

    public void setRegimenFiscal(String regimenFiscal_税制) {
        this.regimenFiscal = regimenFiscal_税制;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email_邮箱) {
        this.email = email_邮箱;
    }

    public List<Factura_发票> getFacturas() {
        return facturas;
    }

    public void setFacturas(List<Factura_发票> facturas_发票列表) {
        this.facturas = facturas_发票列表;
    }

    public List<Declaracion_申报草稿> getDeclaraciones() {
        return declaraciones;
    }

    public void setDeclaraciones(List<Declaracion_申报草稿> declaraciones_申报列表) {
        this.declaraciones =
                declaraciones_申报列表;
    }
}
