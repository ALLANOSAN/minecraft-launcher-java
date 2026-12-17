#!/usr/bin/env bash
# Prepara o Amethyst no commit fixo e aplica nossos patches em ordem.
# Uso: android/scripts/preparar.sh   (pode rodar de qualquer pasta)
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
VENDOR="$RAIZ/vendor/amethyst"
COMMIT="$(tr -d '[:space:]' < "$RAIZ/AMETHYST_COMMIT")"
SDK="${ANDROID_HOME:-$HOME/android-sdk}"

if [ -d "$VENDOR/.git" ]; then
  echo "== vendor já existe, voltando ao commit base"
  git -C "$VENDOR" reset -q --hard poc-base
  git -C "$VENDOR" clean -qfdx -e local.properties
else
  echo "== clonando Amethyst ($COMMIT)"
  mkdir -p "$RAIZ/vendor"
  git clone -q https://github.com/AngelAuraMC/Amethyst-Android.git "$VENDOR"
  git -C "$VENDOR" checkout -q "$COMMIT"
  git -C "$VENDOR" submodule update -q --init --recursive
  git -C "$VENDOR" tag -f poc-base >/dev/null
fi

echo "sdk.dir=$SDK" > "$VENDOR/local.properties"

shopt -s nullglob
for p in "$RAIZ"/patches/*.patch; do
  echo "== aplicando $(basename "$p")"
  git -C "$VENDOR" apply --whitespace=nowarn "$p"
  git -C "$VENDOR" add -A
  git -C "$VENDOR" -c user.name=poc -c user.email=poc@local commit -qm "$(basename "$p")"
done

echo "== pronto: $VENDOR"
