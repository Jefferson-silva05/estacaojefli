package pcub3d.model;

/** Célula de energia (ciano): deve ser entregue ao Núcleo de Energia. */
public final class EnergyCell extends Collectible {
    public EnergyCell(int cellX, int cellY) {
        super(cellX, cellY);
    }

    @Override
    public CollectibleKind kind() {
        return CollectibleKind.ENERGY;
    }
}
