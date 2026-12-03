@echo off
REM Compila e executa o jogo (Windows). Uso: run.bat (campanha completa) ou run.bat mapa.cub
cd /d "%~dp0"
if not exist bin mkdir bin
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d bin @sources.txt
del sources.txt
if "%~1"=="" (
  java -Dfile.encoding=UTF-8 -cp bin pcub3d.app.Main
) else (
  java -Dfile.encoding=UTF-8 -cp bin pcub3d.app.Main %1
)
