package pcub3d.model;

/** Núcleo de Energia da Estação JEFLI: recebe as células de energia e define o progresso da religação. */
public final class StationCore {
    private final int cellX;
    private final int cellY;
    private final int required;
    private int delivered;

    public StationCore(int cellX, int cellY, int required) {
        this.cellX = cellX;
        this.cellY = cellY;
        this.required = Math.max(1, required);
    }

    public double x() { return cellX + 0.5; }
    public double y() { return cellY + 0.5; }
    public int cellX() { return cellX; }
    public int cellY() { return cellY; }
    public int required() { return required; }
    public int delivered() { return delivered; }

    public void deliver(int amount) {
        if (amount > 0) {
            delivered = Math.min(required, delivered + amount);
        }
    }

    /** Fração de restauração, de 0.0 a 1.0. */
    public double fraction() {
        return (double) delivered / required;
    }

    public boolean isRestored() {
        return delivered >= required;
    }
}
