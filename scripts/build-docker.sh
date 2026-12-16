#!/usr/bin/env bash
set -euo pipefail

SETTINGS_FILE="${MAVEN_SETTINGS_FILE:-$HOME/.m2/settings.xml}"

if [[ ! -f "$SETTINGS_FILE" ]]; then
  echo "Erro: arquivo $SETTINGS_FILE não encontrado." >&2
  echo "Crie-o com as credenciais do servidor 'github' (read:packages) antes de buildar." >&2
  exit 1
fi

DOCKER_BUILDKIT=1 docker build \
  --secret id=maven_settings,src="$SETTINGS_FILE" \
  -t herrcht-server:dev \
  .