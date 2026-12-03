package pcub3d.model;

/** Eclusa ('G'): pressuriza e abre deslizando para cima. */
public final class Airlock {
    private static final double OPEN_SECONDS = 1.6;

    private final int x;
    private final int y;
    private double progress;      // 0 = fechada, 1 = totalmente aberta
    private boolean opening;

    public Airlock(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public int x() { return x; }
    public int y() { return y; }
    public double progress() { return progress; }
    public boolean isOpening() { return opening && progress < 1.0; }
    public boolean isClosed() { return !opening; }

    /** Inicia a abertura (idempotente). */
    public void open() {
        opening = true;
    }

    public void update(double dt) {
        if (opening && progress < 1.0) {
            progress = Math.min(1.0, progress + dt / OPEN_SECONDS);
        }
    }

    /** O jogador só atravessa quando a abertura já é suficiente. */
    public boolean isBlocking() {
        return progress < 0.85;
    }
}
