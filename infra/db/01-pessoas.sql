-- Executado pelo PostgreSQL só com o banco vazio, o que acontece a cada "stack.sh subir".
CREATE EXTENSION pg_trgm;

CREATE TABLE pessoas (
    id         uuid PRIMARY KEY,
    apelido    varchar(32)  NOT NULL UNIQUE,
    nome       varchar(100) NOT NULL,
    nascimento date         NOT NULL,
    stack      text[],
    -- apelido, nome e stack em minúsculas, um por linha
    busca      text         NOT NULL
);

-- Sem este índice toda busca percorre a tabela inteira, e o banco satura antes da API.
CREATE INDEX pessoas_busca_idx ON pessoas USING gin (busca gin_trgm_ops);
