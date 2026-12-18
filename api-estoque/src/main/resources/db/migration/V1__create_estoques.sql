CREATE TABLE estoques (

                          id BIGSERIAL PRIMARY KEY,

                          produto VARCHAR(255) NOT NULL,

                          quantidade INTEGER NOT NULL,

                          data_atualizacao TIMESTAMP NOT NULL

);