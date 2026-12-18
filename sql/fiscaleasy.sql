-- 警告：仅限可丢弃的演示环境，第一条命令会删库。 | Atención. La primera instrucción borra la base. Solo para un entorno de prueba desechable.
DROP DATABASE IF EXISTS fiscaleasy;
CREATE DATABASE fiscaleasy CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE fiscaleasy;

-- ┌─ A02c · 纳税人和原件表 | Titulares y documentos ───────────────────────────┐
-- 纳税人是发票和申报记录的所属人 | Cada contribuyente es titular de sus facturas y declaraciones.
CREATE TABLE contribuyente (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nif VARCHAR(20) NOT NULL UNIQUE,
    nombre VARCHAR(120) NOT NULL,
    actividad VARCHAR(120) NOT NULL,
    regimen_fiscal VARCHAR(60) NOT NULL DEFAULT 'Régimen general',
    email VARCHAR(120)
);

-- 原件独立保存，同一批次的多张票可以共享 | Un solo original puede corresponder a varias facturas.
CREATE TABLE documento_importado (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    contribuyente_id BIGINT NOT NULL,
    nombre VARCHAR(200) NOT NULL,
    formato VARCHAR(4) NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    contenido LONGBLOB NOT NULL,
    FOREIGN KEY (contribuyente_id) REFERENCES contribuyente(id) ON DELETE CASCADE
);
-- └─ A02c · 结束 Fin ──────────────────────────────────────────────────────────┘

-- ┌─ A02d · 发票表与两条外键 | Facturas y sus claves externas ─────────────────┐
-- 分别记录票面税额、可抵扣额和确认状态 | Separa la cuota, la parte deducible y su confirmación.
CREATE TABLE factura (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    contribuyente_id BIGINT NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    numero VARCHAR(40) NOT NULL,
    fecha DATE NOT NULL,
    contraparte VARCHAR(120) NOT NULL,
    base_imponible DECIMAL(12,2) NOT NULL,
    tipo_iva DECIMAL(5,2) NOT NULL,
    cuota_iva DECIMAL(12,2) NOT NULL,
    porcentaje_deducible DECIMAL(5,2) NOT NULL DEFAULT 100.00,
    cuota_deducible DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    deduccion_confirmada BOOLEAN NOT NULL DEFAULT FALSE,
    total DECIMAL(12,2) NOT NULL,
    descripcion VARCHAR(255),
    nif_proveedor VARCHAR(20),
    documento_id BIGINT,
    origen VARCHAR(2000),
    FOREIGN KEY (contribuyente_id) REFERENCES contribuyente(id) ON DELETE CASCADE,
    CONSTRAINT fk_factura_documento FOREIGN KEY (documento_id) REFERENCES documento_importado(id) ON DELETE SET NULL
);
-- └─ A02d · 结束 Fin ──────────────────────────────────────────────────────────┘

-- ┌─ A02e · 草稿与计算快照 | Borrador y datos del cálculo ─────────────────────┐
-- 汇总金额与当时的计算明细一起保存 | Guarda los totales y el detalle del cálculo en el mismo borrador.
CREATE TABLE declaracion (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    contribuyente_id BIGINT NOT NULL,
    ejercicio INT NOT NULL,
    trimestre INT NOT NULL,
    modelo VARCHAR(10) NOT NULL DEFAULT '303',
    iva_devengado DECIMAL(12,2) NOT NULL,
    iva_deducible DECIMAL(12,2) NOT NULL,
    resultado DECIMAL(12,2) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    fecha_creacion DATE NOT NULL,
    preparacion LONGTEXT,
    FOREIGN KEY (contribuyente_id) REFERENCES contribuyente(id) ON DELETE CASCADE
);
-- └─ A02e · 结束 Fin ──────────────────────────────────────────────────────────┘

-- 以下均为演示用数据 | Datos de prueba iniciales.
INSERT INTO contribuyente (nif, nombre, actividad, regimen_fiscal, email) VALUES
('B12345674', 'Ferretería Horizonte S.L.', 'Comercio al por menor', 'Régimen general', 'contacto@horizonte.es'),
('12345678Z', 'Laura Gómez Ruiz', 'Diseño gráfico', 'Régimen general', 'laura@estudio.es');

INSERT INTO factura (contribuyente_id, tipo, numero, fecha, contraparte, base_imponible, tipo_iva, cuota_iva, porcentaje_deducible, cuota_deducible, total, descripcion) VALUES
(1, 'EXPEDIDA', 'F-2026-001', '2026-02-10', 'Construcciones Norte S.L.', 1000.00, 21.00, 210.00, 0.00, 0.00, 1210.00, 'Venta de herramientas T1'),
(1, 'RECIBIDA', 'PR-2026-015', '2026-02-15', 'Suministros Industriales S.A.', 400.00, 21.00, 84.00, 100.00, 84.00, 484.00, 'Compra de stock T1'),
(1, 'EXPEDIDA', 'F-2026-018', '2026-10-05', 'Reformas Centro S.L.', 2000.00, 21.00, 420.00, 0.00, 0.00, 2420.00, 'Material de obra T4'),
(1, 'EXPEDIDA', 'F-2026-019', '2026-11-12', 'Servicios Hogar S.L.', 500.00, 10.00, 50.00, 0.00, 0.00, 550.00, 'Instalación básica T4'),
(1, 'RECIBIDA', 'PR-2026-088', '2026-10-20', 'Almacenes Levante S.A.', 600.00, 21.00, 126.00, 100.00, 126.00, 726.00, 'Reposición ferretería T4'),
(1, 'RECIBIDA', 'PR-2026-092', '2026-11-18', 'Gasolinera Ruta S.A.', 100.00, 21.00, 21.00, 50.00, 10.50, 121.00, 'Combustible afecto al 50% T4'),
(2, 'EXPEDIDA', 'LG-2026-004', '2026-11-03', 'Editorial Sol S.L.', 800.00, 4.00, 32.00, 0.00, 0.00, 832.00, 'Maquetación de libro T4');

INSERT INTO declaracion (contribuyente_id, ejercicio, trimestre, modelo, iva_devengado, iva_deducible, resultado, estado, fecha_creacion) VALUES
(1, 2026, 4, '303', 470.00, 136.50, 333.50, 'BORRADOR', '2026-12-01');
