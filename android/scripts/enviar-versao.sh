#!/usr/bin/env bash
# Copia uma versão vanilla do ~/.minecraft do PC para a pasta do app no aparelho.
# Uso: android/scripts/enviar-versao.sh [--listar] [versão] [pacote]
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)"
LISTAR=0
if [ "${1:-}" = "--listar" ]; then LISTAR=1; shift; fi
VERSAO="${1:-1.21.1}"
PACOTE="${2:-com.minelauncher.android.poc}"
MC="${MINECRAFT_DIR:-$HOME/.minecraft}"
DESTINO="/sdcard/Android/data/$PACOTE/files/.minecraft"

LISTA="$(mktemp)"
trap 'rm -f "$LISTA"' EXIT
python3 -I "$DIR/listar_arquivos.py" "$MC" "$VERSAO" > "$LISTA"

if [ "$LISTAR" = 1 ]; then cat "$LISTA"; exit 0; fi

if ! adb get-state >/dev/null 2>&1; then
  echo "erro: nenhum aparelho no adb" >&2; exit 1
fi

# Empacota no PC e extrai no aparelho: um push só é muito mais rápido que milhares.
PACOTE_TAR="$(mktemp --suffix=.tar)"
trap 'rm -f "$LISTA" "$PACOTE_TAR"' EXIT
tar -C "$MC" -cf "$PACOTE_TAR" -T "$LISTA"
echo "== enviando $(du -h "$PACOTE_TAR" | cut -f1) para $DESTINO"
adb shell mkdir -p "$DESTINO"
adb push "$PACOTE_TAR" /data/local/tmp/minelauncher-versao.tar >/dev/null
adb shell "cd '$DESTINO' && tar -xf /data/local/tmp/minelauncher-versao.tar && rm /data/local/tmp/minelauncher-versao.tar"

# O arquivo de log do jogo também é procurado na raiz do .minecraft.
LOGCFG="$(grep '^assets/log_configs/' "$LISTA" || true)"
if [ -n "$LOGCFG" ]; then
  adb shell cp "$DESTINO/$LOGCFG" "$DESTINO/$(basename "$LOGCFG")"
fi

echo "== conferindo"
adb shell ls "$DESTINO/versions/$VERSAO"
echo "== pronto"
