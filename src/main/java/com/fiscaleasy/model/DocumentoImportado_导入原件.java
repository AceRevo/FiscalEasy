/*
 * 导入原件 | Conserva el documento de una importación.
 *     1. 保存文件名、格式和指纹 | Guarda el nombre, el formato y la huella.
 *     2. 复制字节数组以保护原件 | Copia los bytes para proteger el contenido.
 */

package com.fiscaleasy.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity(name = "DocumentoImportado")
@Table(name = "documento_importado")
public class DocumentoImportado_导入原件 {
    // 编号 | Clave primaria generada por la base de datos.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 纳税人 | Titular al que pertenece este registro.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contribuyente_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Contribuyente_纳税人 contribuyente;

    // 名称 | Nombre que se usa al descargar el archivo.
    @Column(nullable = false, length = 200)
    private String nombre;

    // 格式 | Tipo de documento importado.
    @Column(nullable = false, length = 4)
    private String formato;

    // 文件指纹 | Huella calculada sobre los bytes del original.
    @Column(nullable = false, length = 64)
    private String sha256;

    // 内容 | Bytes del archivo protegidos mediante copias.
    @Lob
    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] contenido;

    // 给 JPA 留出无参构造方法 | JPA usa este constructor sin argumentos para recuperar las entidades.
    protected DocumentoImportado_导入原件() {
    }

    // 单独保存原件副本 | Conserva una copia independiente del contenido recibido.
    public DocumentoImportado_导入原件(Contribuyente_纳税人 contribuyente_纳税人,
                                       String nombre_名称, String formato_格式, String sha256_文件指纹, byte[] contenido_内容) {
        this.contribuyente = contribuyente_纳税人;
        this.nombre = nombre_名称;
        this.formato = formato_格式;
        this.sha256 = sha256_文件指纹;
        this.contenido = contenido_内容.clone();
    }

    // 保留属性访问方法的标准名称，便于框架按属性名取值 | Los métodos de acceso conservan los nombres de propiedad que usa el framework.
    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getFormato() {
        return formato;
    }

    public String getSha256() {
        return sha256;
    }

    // 返回副本，防止调用者修改原件 | Devuelve una copia para proteger los bytes originales.
    public byte[] getContenido() {
        return contenido.clone();
    }
}
