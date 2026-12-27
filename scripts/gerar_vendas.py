#!/usr/bin/env python3
"""Gera infra/db/02-vendas.sql, a base de vendas do cenário 2 (relatório em PDF).

    pip install -r scripts/requirements.txt
    python3 scripts/gerar_vendas.py

A seed, as datas e a versão do Faker são fixas: rodar de novo produz o mesmo arquivo. Só é
preciso rodar se a base mudar, porque o SQL gerado fica no repositório.
"""
import random
from datetime import date, timedelta
from pathlib import Path

from faker import Faker

SEED = 42
INICIO, FIM = date(2025, 1, 1), date(2025, 12, 31)
N_CLIENTES = 3_000
N_PRODUTOS = 600
# Média diária: cerca de 11 mil vendas e 32 mil itens no ano. Não aumente sem medir: com 60, o
# PostgreSQL já saturava junto com a API depois que a JVM aquecia, e deve sobrar folga no banco.
VENDAS_POR_DIA = 30

# categoria: (tipos de produto, preço mínimo, preço máximo)
CATEGORIAS = {
    "Ferramentas": (["Furadeira", "Parafusadeira", "Serra", "Lixadeira", "Martelo"], 40, 900),
    "Elétrica": (["Disjuntor", "Tomada", "Cabo", "Luminária", "Interruptor"], 8, 250),
    "Hidráulica": (["Torneira", "Registro", "Tubo", "Conexão", "Sifão"], 5, 350),
    "Tintas": (["Tinta acrílica", "Esmalte", "Verniz", "Massa corrida"], 25, 480),
    "Pisos": (["Porcelanato", "Cerâmica", "Laminado", "Rejunte"], 20, 300),
    "Jardim": (["Mangueira", "Cortador de grama", "Vaso", "Regador"], 15, 700),
    "Segurança": (["Cadeado", "Fechadura", "Câmera", "Capacete"], 20, 600),
    "Iluminação": (["Lâmpada LED", "Refletor", "Spot", "Plafon"], 8, 220),
}
# Movimento relativo por dia da semana (segunda a domingo) e por mês (janeiro a dezembro).
PESO_DIA = [1.0, 1.0, 1.05, 1.1, 1.3, 1.2, 0.35]
PESO_MES = [0.85, 0.85, 0.95, 0.95, 1.0, 0.95, 1.0, 1.0, 1.0, 1.05, 1.25, 1.15]

ESTRUTURA = """\
-- Gerado por scripts/gerar_vendas.py. Não edite à mão.
CREATE TABLE clientes (
    id     integer PRIMARY KEY,
    nome   text NOT NULL,
    cidade text NOT NULL,
    uf     char(2) NOT NULL
);

CREATE TABLE produtos (
    id        integer PRIMARY KEY,
    nome      text NOT NULL,
    categoria text NOT NULL,
    preco     numeric(10,2) NOT NULL
);

CREATE TABLE vendas (
    id         integer PRIMARY KEY,
    cliente_id integer NOT NULL,
    data       date NOT NULL,
    total      numeric(12,2) NOT NULL
);

CREATE TABLE itens_venda (
    venda_id       integer NOT NULL,
    produto_id     integer NOT NULL,
    quantidade     integer NOT NULL,
    preco_unitario numeric(10,2) NOT NULL,
    PRIMARY KEY (venda_id, produto_id)
);
"""

FINAL = """
ALTER TABLE vendas ADD FOREIGN KEY (cliente_id) REFERENCES clientes;
ALTER TABLE itens_venda ADD FOREIGN KEY (venda_id) REFERENCES vendas;
ALTER TABLE itens_venda ADD FOREIGN KEY (produto_id) REFERENCES produtos;
CREATE INDEX vendas_data_idx ON vendas (data);

-- Estatísticas prontas desde o início: sem isto, o autovacuum poderia rodar durante a medição.
VACUUM ANALYZE clientes, produtos, vendas, itens_venda;
"""


def reais(centavos):
    return f"{centavos // 100}.{centavos % 100:02d}"


def gerar_clientes(fake):
    return [(i, fake.name(), fake.city(), fake.estado_sigla()) for i in range(1, N_CLIENTES + 1)]


def gerar_produtos(rnd, fake):
    marcas = [fake.unique.last_name() for _ in range(25)]
    produtos = []
    for i in range(1, N_PRODUTOS + 1):
        categoria = rnd.choice(list(CATEGORIAS))
        tipos, minimo, maximo = CATEGORIAS[categoria]
        nome = f"{rnd.choice(tipos)} {rnd.choice(marcas)} {rnd.randint(100, 999)}"
        produtos.append((i, nome, categoria, rnd.randint(minimo * 100, maximo * 100)))
    return produtos


def gerar_vendas(rnd, produtos):
    # Poucos clientes e produtos concentram boa parte do movimento, como em um negócio real.
    peso_cliente = [1 / (i + 20) for i in range(N_CLIENTES)]
    peso_produto = [1 / (i + 20) for i in range(N_PRODUTOS)]
    vendas, itens = [], []
    dia = INICIO
    while dia <= FIM:
        media = VENDAS_POR_DIA * PESO_DIA[dia.weekday()] * PESO_MES[dia.month - 1]
        for _ in range(round(media * rnd.uniform(0.85, 1.15))):
            venda_id = len(vendas) + 1
            quantos = rnd.choices([1, 2, 3, 4, 5, 6], [20, 25, 22, 15, 10, 8])[0]
            # Pelo id e não por set(): a ordem dos itens tem de ser sempre a mesma.
            escolhidos = {p[0]: p for p in rnd.choices(produtos, peso_produto, k=quantos)}
            total = 0
            for produto_id, _nome, _categoria, preco in escolhidos.values():
                quantidade = rnd.choices([1, 2, 3, 5, 10], [55, 20, 12, 8, 5])[0]
                total += quantidade * preco
                itens.append((venda_id, produto_id, quantidade, reais(preco)))
            cliente_id = rnd.choices(range(1, N_CLIENTES + 1), peso_cliente)[0]
            vendas.append((venda_id, cliente_id, dia.isoformat(), reais(total)))
        dia += timedelta(days=1)
    return vendas, itens


def copiar(arquivo, tabela, linhas):
    """Escreve um bloco COPY, bem mais rápido de carregar que milhares de INSERTs."""
    arquivo.write(f"\nCOPY {tabela} FROM stdin;\n")
    arquivo.writelines("\t".join(map(str, linha)) + "\n" for linha in linhas)
    arquivo.write("\\.\n")


def main():
    rnd = random.Random(SEED)
    fake = Faker("pt_BR")
    fake.seed_instance(SEED)

    clientes = gerar_clientes(fake)
    produtos = gerar_produtos(rnd, fake)
    vendas, itens = gerar_vendas(rnd, produtos)

    destino = Path(__file__).resolve().parent.parent / "infra/db/02-vendas.sql"
    with open(destino, "w", encoding="utf-8", newline="\n") as arquivo:
        arquivo.write(ESTRUTURA)
        copiar(arquivo, "clientes", clientes)
        copiar(arquivo, "produtos", [(i, nome, cat, reais(preco)) for i, nome, cat, preco in produtos])
        copiar(arquivo, "vendas", vendas)
        copiar(arquivo, "itens_venda", itens)
        arquivo.write(FINAL)
    print(f"{destino.name}: {len(clientes)} clientes, {len(produtos)} produtos, "
          f"{len(vendas)} vendas, {len(itens)} itens")


if __name__ == "__main__":
    main()
