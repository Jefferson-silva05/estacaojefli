package pcub3d.model;

/**
 * Objeto coletável do cenário (classe base). Subclasses definem o tipo de item;
 * o estado de "coletado" é encapsulado aqui.
 */
public abstract class Collectible {
    private final double x;
    private final double y;
    private final double phase;
    private boolean collected;

    protected Collectible(int cellX, int cellY) {
        this.x = cellX + 0.5;
        this.y = cellY + 0.5;
        this.phase = (cellX * 7 + cellY * 13) % 17;
    }

    public static Collectible create(Spawn s) {
        return switch (s.kind()) {
            case ENERGY -> new EnergyCell(s.x(), s.y());
            case OXYGEN -> new OxygenCanister(s.x(), s.y());
        };
    }

    public abstract CollectibleKind kind();

    public double x() { return x; }
    public double y() { return y; }
    public double phase() { return phase; }
    public boolean isCollected() { return collected; }
    public void collect() { collected = true; }
}
