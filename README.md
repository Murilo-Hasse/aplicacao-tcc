# aplicacao-tcc

API Spring Boot do TCC: a mesma imagem roda com Platform Threads ou Virtual Threads, conforme a
variável `VIRTUAL_THREADS`. 

- **Cenário 1 (I/O):** `POST /pessoas`, `GET /pessoas/{id}`, `GET /pessoas?t=` e `GET /contagem-pessoas`,
  no contrato da [Rinha 2023 Q3](https://github.com/zanfranceschi/rinha-de-backend-2023-q3).
- **Validação:** `GET /infra` mostra a instância, o tipo de thread e o acesso ao banco.
- **Cenário 2 (PDF):** `GET /relatorio-pdf?mes=2025-12` compara o mês com os dois anteriores: soma em SQL
  e monta o PDF em memória com OpenPDF e JFreeChart. A base cobre 2025; use de `2025-03` a `2025-12`.

Os testes (`./gradlew test`) precisam do Docker em execução, porque sobem um PostgreSQL.

## Rodar no notebook

```bash
docker compose up -d --build --wait                        # Platform Threads
VIRTUAL_THREADS=true docker compose up -d --build --wait   # Virtual Threads
docker compose down -v                                     # para tudo e apaga o banco
```

A stack atende em `http://127.0.0.1:9999`:

```bash
curl http://127.0.0.1:9999/infra
curl -i -H 'Content-Type: application/json' http://127.0.0.1:9999/pessoas \
  -d '{"apelido":"ana","nome":"Ana Barbosa","nascimento":"1985-09-23","stack":["Java"]}'
curl 'http://127.0.0.1:9999/pessoas?t=ana'
curl -o relatorio.pdf 'http://127.0.0.1:9999/relatorio-pdf?mes=2025-12'
```

Os dados sobrevivem a um novo `up`. Os scripts de `infra/db` só rodam com o banco vazio: se mudar
algum, use `down -v` antes.

Para medir, use `IMAGEM=aplicacao-tcc:dev infra/deploy.sh local platform`, que recria tudo do zero e roda
o smoke test. As duas formas usam os mesmos containers, então uma substitui a outra.

## Estrutura da infra

| Arquivo | Papel |
|---|---|
| `infra/limites.env` | CPU, memória, JVM, Tomcat e pool de conexões |
| `infra/docker-compose.yml` | Nginx, `app-1`, `app-2` e PostgreSQL |
| `infra/db/` | SQL que cria e carrega as tabelas no banco vazio |
| `infra/stack.sh` | Sobe, testa, mede e derruba a stack; roda na máquina da aplicação |
| `infra/deploy.sh` | Leva a imagem e a infra até um alvo e chama o `stack.sh` |
| `infra/alvos/` | Um arquivo por máquina |

## Base de vendas

`infra/db/02-vendas.sql` é gerado por `scripts/gerar_vendas.py` (Faker, seed fixa) e tem quatro tabelas:
`clientes`, `produtos`, `vendas` e `itens_venda`. Para mudar a base, edite o script e rode:

```bash
pip install -r scripts/requirements.txt
python3 scripts/gerar_vendas.py
```

O volume foi calibrado para o PostgreSQL não ser o gargalo: com a JVM quente, ele usa pouco mais da
metade do seu limite de CPU quando a API satura. Se aumentar o volume, meça de novo com `infra/stack.sh recursos`.

## Usar uma VPS

A VPS precisa de Linux com cgroup v2, Docker com Compose, `bash`, `curl`, um usuário no grupo `docker`
que entre por chave SSH e uma pasta `DIR_APP` em que ele possa escrever.

- **Pelo notebook:** copie `infra/alvos/vps.env.example` para `infra/alvos/<nome>.env` e rode `infra/deploy.sh <nome> platform`.
- **Pelo GitHub:** crie um *environment* por VPS e rode o workflow **Deploy**.
  Em repositório privado, *environments* exigem GitHub Pro (incluso no Student Developer Pack).

| Tipo | Nome | Exemplo |
|---|---|---|
| secret | `SSH_CHAVE` | chave privada ed25519 |
| secret | `DB_SENHA` | |
| variable | `SSH_KNOWN_HOSTS` | saída de `ssh-keyscan <ip>`, conferida |
| variable | `SSH_APP` | `ssh://tcc@203.0.113.10:22` |
| variable | `DIR_APP` | `/opt/aplicacao-tcc` |
| variable | `BIND_IP` | IP da VPS na rede privada |

Não faça deploy durante uma bateria de testes: ele recria a stack.
