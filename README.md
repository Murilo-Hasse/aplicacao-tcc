# aplicacao-tcc

API Spring Boot do TCC: a mesma imagem roda com Platform Threads ou Virtual Threads, conforme a
variável `VIRTUAL_THREADS`. 

- **Cenário 1 (I/O):** `POST /pessoas`, `GET /pessoas/{id}`, `GET /pessoas?t=` e `GET /contagem-pessoas`,
  no contrato da [Rinha 2023 Q3](https://github.com/zanfranceschi/rinha-de-backend-2023-q3).
- **Validação:** `GET /infra` mostra a instância, o tipo de thread e o acesso ao banco.
- **Cenário 2 (PDF):** ainda não implementado.

Os testes (`./gradlew test`) precisam do Docker em execução, porque sobem um PostgreSQL.

## Rodar no notebook

```bash
docker build -t aplicacao-tcc:dev .
IMAGEM=aplicacao-tcc:dev infra/deploy.sh local platform   # ou virtual
infra/stack.sh parar
```

A stack atende em `http://127.0.0.1:9999`. `subir` sempre recria tudo: **os dados do banco são apagados**.

## Estrutura da infra

| Arquivo | Papel |
|---|---|
| `infra/limites.env` | CPU, memória, JVM, Tomcat e pool de conexões |
| `infra/docker-compose.yml` | Nginx, `app-1`, `app-2` e PostgreSQL |
| `infra/db/` | SQL que cria a tabela no banco vazio |
| `infra/stack.sh` | Sobe, testa, mede e derruba a stack; roda na máquina da aplicação |
| `infra/deploy.sh` | Leva a imagem e a infra até um alvo e chama o `stack.sh` |
| `infra/alvos/` | Um arquivo por máquina |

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
