CREATE TABLE pedidos (

                         id BIGSERIAL PRIMARY KEY,

                         cliente VARCHAR(255) NOT NULL,

                         produto VARCHAR(255) NOT NULL,

                         quantidade INTEGER NOT NULL,

                         status VARCHAR(30) NOT NULL,

                         data_criacao TIMESTAMP NOT NULL

);