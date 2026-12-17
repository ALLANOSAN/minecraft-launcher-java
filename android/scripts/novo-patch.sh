#!/usr/bin/env bash
# Transforma as mudanças atuais em vendor/amethyst num patch numerado.
# Uso: android/scripts/novo-patch.sh identidade-minelauncher-poc
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
VENDOR="$RAIZ/vendor/amethyst"
NOME="${1:?informe o nome do patch}"

# O build do Amethyst regrava jars e arquivos "version" rastreados em
# assets/components; isso não é mudança nossa e não pode entrar no patch.
git -C "$VENDOR" add -A -- . ':(exclude)app_pojavlauncher/src/main/assets/components'
if git -C "$VENDOR" diff --cached --quiet; then
  echo "nada mudou em $VENDOR" >&2
  exit 1
fi

NUM=$(printf '%04d' $(( $(ls "$RAIZ"/patches/*.patch 2>/dev/null | wc -l) + 1 )))
SAIDA="$RAIZ/patches/$NUM-$NOME.patch"
git -C "$VENDOR" diff --cached --binary > "$SAIDA"
git -C "$VENDOR" -c user.name=poc -c user.email=poc@local commit -qm "$NUM-$NOME.patch"
echo "gravado: $SAIDA"
