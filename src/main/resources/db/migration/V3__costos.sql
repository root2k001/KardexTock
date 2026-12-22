-- =====================================================================
-- KardexTock - V3: costos y promedio ponderado móvil
-- NULL significa "sin costo registrado": los movimientos anteriores a esta versión no lo
-- tienen, y no se deduce del precio de venta. El administrador ingresa el costo inicial.
-- =====================================================================

ALTER TABLE productos MODIFY COLUMN precio DECIMAL(12, 2) NOT NULL;
ALTER TABLE productos_aud MODIFY COLUMN precio DECIMAL(12, 2);

ALTER TABLE productos ADD COLUMN costo_promedio DECIMAL(18, 6);
ALTER TABLE productos ADD COLUMN valor_stock DECIMAL(18, 2);

ALTER TABLE movimientos ADD COLUMN costo_unitario DECIMAL(18, 6);
ALTER TABLE movimientos ADD COLUMN costo_total DECIMAL(18, 2);
-- Valor del stock del producto después del movimiento
ALTER TABLE movimientos ADD COLUMN saldo_valor DECIMAL(18, 2);
