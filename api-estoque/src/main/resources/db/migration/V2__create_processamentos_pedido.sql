-- Um registro para cada pedido já processado.
-- A chave primária impede dois registros do mesmo pedido.
CREATE TABLE processamentos_pedido (
    pedido_id      BIGINT       PRIMARY KEY,
    status         VARCHAR(30)  NOT NULL,
    motivo         VARCHAR(500),            -- nulo quando aprovado
    processado_em  TIMESTAMP    NOT NULL
);