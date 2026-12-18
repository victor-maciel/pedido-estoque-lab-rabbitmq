-- Motivo informado pelo Estoque quando o pedido é rejeitado
-- (ex.: "Estoque insuficiente para o produto: Mouse"). Nulo enquanto
-- PENDENTE ou quando APROVADO.
ALTER TABLE pedidos ADD COLUMN motivo VARCHAR(255);
