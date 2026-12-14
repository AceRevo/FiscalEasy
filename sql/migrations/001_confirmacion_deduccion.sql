-- 为旧收票添加待确认标记，保留历史金额 | Añade la confirmación sin recalcular los importes anteriores.
ALTER TABLE factura
    ADD COLUMN IF NOT EXISTS deduccion_confirmada BOOLEAN NOT NULL DEFAULT FALSE
    AFTER cuota_deducible;
