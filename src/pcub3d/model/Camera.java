package pcub3d.model;

/**
 * Estado do jogador/câmera: posição, direção e plano de projeção.
 * Todas as alterações passam por métodos públicos (encapsulamento).
 */
public final class Camera {
    /** Comprimento do plano de câmera (FOV ~ 77° para tela 8:5). */
    public static final double PLANE_LENGTH = 0.80;
    /** Raio de colisão do jogador. */
    public static final double RADIUS = 0.22;

    private double x;
    private double y;
    private double dirX;
    private double dirY;
    private double planeX;
    private double planeY;

    public Camera(double x, double y, char facing) {
        place(x, y, facing);
    }

    /** Reposiciona a câmera (usado ao reiniciar o jogador no módulo inicial). */
    public void place(double x, double y, char facing) {
        this.x = x;
        this.y = y;
        switch (facing) {
            case 'N' -> set(0, -1, PLANE_LENGTH, 0);
            case 'S' -> set(0, 1, -PLANE_LENGTH, 0);
            case 'E' -> set(1, 0, 0, PLANE_LENGTH);
            case 'W' -> set(-1, 0, 0, -PLANE_LENGTH);
            default -> throw new IllegalArgumentException("Orientação inicial inválida: " + facing);
        }
    }

    private void set(double dx, double dy, double px, double py) {
        dirX = dx; dirY = dy; planeX = px; planeY = py;
    }

    public double x() { return x; }
    public double y() { return y; }
    public double dirX() { return dirX; }
    public double dirY() { return dirY; }
    public double planeX() { return planeX; }
    public double planeY() { return planeY; }

    /** Gira a câmera; ângulo positivo = para a direita. */
    public void rotate(double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        double nd = dirX * c - dirY * s;
        dirY = dirX * s + dirY * c;
        dirX = nd;
        double np = planeX * c - planeY * s;
        planeY = planeX * s + planeY * c;
        planeX = np;
    }

    /**
     * Desloca a câmera com colisão (deslizando nas paredes).
     * @return false se o movimento foi totalmente bloqueado (batida).
     */
    public boolean move(double dx, double dy, Walkability w) {
        boolean movedX = false, movedY = false;
        if (dx != 0 && isFree(x + dx, y, w)) { x += dx; movedX = true; }
        if (dy != 0 && isFree(x, y + dy, w)) { y += dy; movedY = true; }
        return movedX || movedY || (dx == 0 && dy == 0);
    }

    private static boolean isFree(double px, double py, Walkability w) {
        for (int ix = 0; ix < 2; ix++) {
            for (int iy = 0; iy < 2; iy++) {
                double cx = px + (ix == 0 ? -RADIUS : RADIUS);
                double cy = py + (iy == 0 ? -RADIUS : RADIUS);
                if (w.isBlocked((int) Math.floor(cx), (int) Math.floor(cy))) {
                    return false;
                }
            }
        }
        return true;
    }
}
