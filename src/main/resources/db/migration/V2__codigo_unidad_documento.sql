-- =====================================================================
-- KardexTock - V2: datos que pide un kardex formal
-- Producto: código, unidad de medida y tipo de existencia.
-- Movimiento: tipo de operación y documento que lo sustenta.
-- Los códigos son los de las tablas 5, 6, 10 y 12 de la SUNAT.
-- =====================================================================

ALTER TABLE productos ADD COLUMN codigo VARCHAR(30);
ALTER TABLE productos ADD COLUMN unidad_medida VARCHAR(5) DEFAULT 'NIU' NOT NULL;
ALTER TABLE productos ADD COLUMN tipo_existencia VARCHAR(2) DEFAULT '01' NOT NULL;

-- Los productos que ya existían reciben un código a partir de su id: P00001, P00002...
UPDATE productos
SET codigo = CONCAT('P', LPAD(CONCAT(id, ''), GREATEST(5, CHAR_LENGTH(CONCAT(id, ''))), '0'));

ALTER TABLE productos ADD CONSTRAINT uk_productos_codigo UNIQUE (codigo);

ALTER TABLE productos_aud ADD COLUMN codigo VARCHAR(30);
ALTER TABLE productos_aud ADD COLUMN unidad_medida VARCHAR(5);
ALTER TABLE productos_aud ADD COLUMN tipo_existencia VARCHAR(2);

ALTER TABLE movimientos ADD COLUMN tipo_operacion VARCHAR(2) DEFAULT '99' NOT NULL;
ALTER TABLE movimientos ADD COLUMN doc_tipo VARCHAR(2);
ALTER TABLE movimientos ADD COLUMN doc_serie VARCHAR(10);
ALTER TABLE movimientos ADD COLUMN doc_numero VARCHAR(20);
ALTER TABLE movimientos ADD COLUMN doc_fecha DATE;

UPDATE movimientos SET tipo_operacion = '16' WHERE tipo = 'ENTRADA' AND observacion = 'Stock inicial';
