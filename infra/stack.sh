#!/usr/bin/env bash
# Controla a stack na máquina em que ela roda. É a única interface usada pelos deploys e
# pelo projeto de carga, então o experimento é igual no notebook e em qualquer VPS.
#
#   ./stack.sh subir platform|virtual   recria tudo do zero (JVM fria, banco vazio) e testa
#   ./stack.sh smoke                    testa a stack que já está no ar
#   ./stack.sh recursos                 CSV com CPU, throttling e memória por container
#   ./stack.sh parar                    remove containers e dados
set -euo pipefail
cd "$(dirname "$0")"

compose() { docker compose --env-file limites.env --env-file .env "$@"; }
falhar() { echo "ERRO: $*" >&2; exit 1; }

subir() {
  case ${1:-} in
    platform) export VIRTUAL_THREADS=false ;;
    virtual) export VIRTUAL_THREADS=true ;;
    *) falhar "use: subir platform|virtual" ;;
  esac
  parar
  compose up -d --wait --wait-timeout 120 || { compose ps -a; compose logs --tail 15; falhar "a stack não subiu"; }
  smoke
}

# parar, smoke e recursos não dependem do modelo, mas o compose exige a variável.
parar() { VIRTUAL_THREADS=false IMAGEM=${IMAGEM:-nenhuma} compose down -v --remove-orphans; }
container() { docker ps -q --filter label=com.docker.compose.project=aplicacao-tcc --filter "label=com.docker.compose.service=$1"; }

smoke() {
  local id url esperado respostas n1 n2
  id=$(container app-1)
  [[ -n $id ]] || falhar "a stack não está no ar"
  esperado=$(docker inspect -f '{{range .Config.Env}}{{println .}}{{end}}' "$id" | sed -n 's/^VIRTUAL_THREADS=//p')
  url="http://$(docker port "$(container nginx)" 9999/tcp | head -1)/infra"

  # Balanceamento, modelo de threads e acesso ao banco, passando pelo Nginx.
  respostas=$(for _ in {1..20}; do curl -fsS --max-time 10 "$url" && echo; done) || falhar "requisição falhou em $url"
  n1=$(grep -c '"instancia":"app-1"' <<<"$respostas" || true)
  n2=$(grep -c '"instancia":"app-2"' <<<"$respostas" || true)
  [[ $n1 -eq 10 && $n2 -eq 10 ]] || falhar "round robin desigual: app-1=$n1 app-2=$n2"
  [[ $(grep -c "\"virtual\":$esperado,\"banco\":true" <<<"$respostas") -eq 20 ]] ||
    falhar "modelo de threads ou banco diferente do esperado (virtual=$esperado)"

  curl -fsS --max-time 10 "${url%/infra}/contagem-pessoas" > /dev/null || falhar "tabela pessoas inacessível"
  [[ $(curl -fsS --max-time 30 "${url%/infra}/relatorio-pdf?mes=2025-12" | head -c 4 | tr -d '\0') == %PDF ]] ||
    falhar "o relatório não devolveu um PDF"

  # Limites lidos dos containers em execução, não do arquivo de configuração.
  # shellcheck disable=SC1090
  source <(grep '^ORCAMENTO_' limites.env)
  docker inspect -f '{{.HostConfig.NanoCpus}} {{.HostConfig.Memory}} {{.State.OOMKilled}} {{.RestartCount}}' \
    "$(container nginx)" "$(container app-1)" "$(container app-2)" "$(container db)" |
    awk -v cpu="$ORCAMENTO_CPU" -v mem="$ORCAMENTO_MEM_MB" '
      $1 == 0 || $2 == 0 { print "ERRO: container sem limite"; ruim = 1 }
      $3 == "true" || $4 > 0 { print "ERRO: container reiniciou ou estourou a memória"; ruim = 1 }
      { c += $1 / 1e9; m += $2 / 1048576 }
      END {
        printf "limites: %.2f de %.2f CPU, %d de %d MB\n", c, cpu, m, mem
        if (c > cpu + 0.001 || m > mem) { print "ERRO: orçamento excedido"; ruim = 1 }
        exit ruim
      }' || falhar "limites de recursos inválidos"
  echo "smoke ok: virtual=$esperado, app-1=$n1, app-2=$n2"
}

# Lê os contadores do cgroup v2 em vez de amostrar com docker stats: são exatos e não gastam CPU
# durante a medição. A linha "host" traz o steal, isto é, CPU que o provedor deu a outra VM.
recursos() {
  local s
  echo "servico,cpu_usec,throttled_periodos,throttled_usec,mem_pico_bytes,steal_ticks"
  for s in nginx app-1 app-2 db; do
    docker exec "$(container "$s")" cat /sys/fs/cgroup/cpu.stat /sys/fs/cgroup/memory.peak |
      awk -v s="$s" '
        $1 == "usage_usec" { u = $2 }
        $1 == "nr_throttled" { n = $2 }
        $1 == "throttled_usec" { t = $2 }
        NF == 1 { m = $1 }
        END { printf "%s,%s,%s,%s,%s,\n", s, u, n, t, m }'
  done
  awk '/^cpu / { print "host,,,,," $9 }' /proc/stat
}

[[ -f .env ]] || falhar "infra/.env não existe; ele é criado pelo deploy.sh"
case ${1:-} in
  subir) subir "${2:-}" ;;
  smoke | recursos | parar) "$1" ;;
  *) sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//'; exit 2 ;;
esac
