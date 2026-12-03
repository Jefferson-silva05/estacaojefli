#!/usr/bin/env bash
# Compila e executa a massa de testes (sem janela). Uso: ./test.sh
set -e
cd "$(dirname "$0")"
mkdir -p bin
javac -encoding UTF-8 -d bin $(find src tests -name '*.java')
java -Djava.awt.headless=true -Dfile.encoding=UTF-8 -cp bin pcub3d.tests.AllTests
