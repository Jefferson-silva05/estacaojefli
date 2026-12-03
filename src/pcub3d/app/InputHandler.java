package pcub3d.app;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import pcub3d.model.PlayerCommand;

/** Controlador de entrada: interpreta o teclado em comandos de movimento e eventos de ação. */
public final class InputHandler extends KeyAdapter {
    private final Set<Integer> down = new HashSet<>();
    private final Deque<Integer> presses = new ArrayDeque<>();

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        if (down.add(code)) {          // ignora auto-repeat do sistema operacional
            presses.add(code);
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        down.remove(e.getKeyCode());
    }

    /** Estado contínuo das teclas de movimento no quadro atual. */
    public PlayerCommand command() {
        double forward = axis(KeyEvent.VK_W, KeyEvent.VK_UP, KeyEvent.VK_S, KeyEvent.VK_DOWN);
        double strafe = (down.contains(KeyEvent.VK_D) ? 1 : 0) - (down.contains(KeyEvent.VK_A) ? 1 : 0);
        double turn = (down.contains(KeyEvent.VK_RIGHT) ? 1 : 0) - (down.contains(KeyEvent.VK_LEFT) ? 1 : 0);
        double len = Math.hypot(forward, strafe);
        if (len > 1) { forward /= len; strafe /= len; }
        return new PlayerCommand(forward, strafe, turn, down.contains(KeyEvent.VK_SHIFT));
    }

    private double axis(int plus1, int plus2, int minus1, int minus2) {
        double v = 0;
        if (down.contains(plus1) || down.contains(plus2)) v += 1;
        if (down.contains(minus1) || down.contains(minus2)) v -= 1;
        return v;
    }

    /** Próxima tecla pressionada (evento único), ou null. */
    public Integer pollPress() {
        return presses.poll();
    }

    public void clear() {
        down.clear();
        presses.clear();
    }
}
