package pcub3d.tests;

import java.awt.Robot;
import java.awt.event.KeyEvent;

import pcub3d.app.Main;

/**
 * Teste de fumaça com janela real (requer ambiente gráfico): abre o jogo, avança a introdução,
 * anda, gira, interage e encerra com ESC. Termina com código 0 se o encerramento for limpo.
 */
public final class LiveSmokeTest {
    public static void main(String[] args) throws Exception {
        Robot robot = new Robot();
        Thread t = new Thread(() -> Main.main(new String[]{"maps/valid/biodomo.cub"}));
        t.start();
        Thread.sleep(2500);
        tap(robot, KeyEvent.VK_ENTER);
        hold(robot, KeyEvent.VK_W, 900);
        hold(robot, KeyEvent.VK_RIGHT, 500);
        hold(robot, KeyEvent.VK_A, 300);
        tap(robot, KeyEvent.VK_E);
        tap(robot, KeyEvent.VK_M);
        Thread.sleep(500);
        System.out.println("Janela operando; enviando ESC...");
        tap(robot, KeyEvent.VK_ESCAPE);
        Thread.sleep(3000);
        System.out.println("ERRO: a aplicação não encerrou com ESC");
        System.exit(1);
    }

    private static void tap(Robot r, int key) throws InterruptedException {
        r.keyPress(key);
        Thread.sleep(60);
        r.keyRelease(key);
        Thread.sleep(150);
    }

    private static void hold(Robot r, int key, int ms) throws InterruptedException {
        r.keyPress(key);
        Thread.sleep(ms);
        r.keyRelease(key);
        Thread.sleep(100);
    }
}
