-- 增加保存原件与指纹的表 | Añade una tabla para el original y su huella.
CREATE TABLE IF NOT EXISTS documento_importado (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    contribuyente_id BIGINT NOT NULL,
    nombre VARCHAR(200) NOT NULL,
    formato VARCHAR(4) NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    contenido LONGBLOB NOT NULL,
    FOREIGN KEY (contribuyente_id) REFERENCES contribuyente(id) ON DELETE CASCADE
);

-- 把发票关联到原件，保留没有来源的旧记录 | Enlaza las facturas con su origen y conserva las antiguas sin documento.
ALTER TABLE factura
    ADD COLUMN IF NOT EXISTS nif_proveedor VARCHAR(20),
    ADD COLUMN IF NOT EXISTS documento_id BIGINT,
    ADD COLUMN IF NOT EXISTS origen VARCHAR(2000),
    ADD FOREIGN KEY IF NOT EXISTS fk_factura_documento (documento_id)
        REFERENCES documento_importado(id) ON DELETE SET NULL;

-- 允许历史草稿没有计算快照 | Permite conservar los borradores antiguos sin detalle.
ALTER TABLE declaracion
    ADD COLUMN IF NOT EXISTS preparacion LONGTEXT;
