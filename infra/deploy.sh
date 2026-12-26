#!/usr/bin/env bash
# Leva a imagem e a infra até um alvo e sobe a stack. Roda igual no notebook e no CI.
#
#   IMAGEM=aplicacao-tcc:dev infra/deploy.sh local platform
#
# O alvo é um arquivo alvos/<nome>.env. Se ele não existir (caso do CI), as mesmas variáveis
# devem vir do ambiente: SSH_APP, DIR_APP, BIND_IP e DB_SENHA. Sem SSH_APP, o deploy é local.
set -euo pipefail
cd "$(dirname "$0")"

alvo=${1:?uso: deploy.sh <alvo> platform|virtual}
modelo=${2:?uso: deploy.sh <alvo> platform|virtual}
: "${IMAGEM:?defina IMAGEM}"
if [[ -f alvos/$alvo.env ]]; then
  # shellcheck disable=SC1090
  source "alvos/$alvo.env"
elif [[ -z ${SSH_APP:-} ]]; then
  echo "ERRO: alvos/$alvo.env não existe e SSH_APP não foi definida" >&2
  exit 1
fi
: "${BIND_IP:?defina BIND_IP}" "${DB_SENHA:?defina DB_SENHA}"

# Imagem local tem prioridade; senão, baixa do registro.
docker image inspect "$IMAGEM" > /dev/null 2>&1 || docker pull "$IMAGEM"
dotenv() { printf "IMAGEM='%s'\nBIND_IP='%s'\nDB_SENHA='%s'\n" "$IMAGEM" "$BIND_IP" "$DB_SENHA"; }

if [[ -z ${SSH_APP:-} ]]; then
  (umask 077 && dotenv > .env)
  exec ./stack.sh subir "$modelo"
fi

: "${DIR_APP:?defina DIR_APP}"
remoto() { ssh -o BatchMode=yes -o ServerAliveInterval=15 "$SSH_APP" "$(printf '%q ' "$@")"; }

# A imagem vai pelo próprio SSH: a VPS não precisa de credencial do registro.
docker save "$IMAGEM" | gzip | remoto docker load
remoto mkdir -p "$DIR_APP"
tar -cz docker-compose.yml limites.env stack.sh nginx db | remoto tar -xz -C "$DIR_APP"
dotenv | remoto sh -c 'umask 077 && cat > "$1"' sh "$DIR_APP/.env"
remoto "$DIR_APP/stack.sh" subir "$modelo" < /dev/null
