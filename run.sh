#!/usr/bin/env bash
# Compila e executa o jogo (Linux/macOS).
# Uso: ./run.sh              -> campanha completa (5 fases)
#      ./run.sh mapa.cub     -> joga somente aquele mapa
set -e
cd "$(dirname "$0")"
mkdir -p bin
javac -encoding UTF-8 -d bin $(find src -name '*.java')
java -Dfile.encoding=UTF-8 -cp bin pcub3d.app.Main "$@"
