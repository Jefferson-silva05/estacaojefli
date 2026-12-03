@echo off
REM Compila e executa a massa de testes (Windows).
cd /d "%~dp0"
if not exist bin mkdir bin
dir /s /b src\*.java tests\*.java > sources.txt
javac -encoding UTF-8 -d bin @sources.txt
del sources.txt
java -Djava.awt.headless=true -Dfile.encoding=UTF-8 -cp bin pcub3d.tests.AllTests
